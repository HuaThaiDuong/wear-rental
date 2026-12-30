package com.rentwear.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.config.TimeConfig;
import com.rentwear.notification.NotificationKind;
import com.rentwear.store.StoreRepository;
import com.rentwear.user.User;
import com.sun.net.httpserver.HttpServer;

/** Gửi thật qua HTTP tới một server giả thay Brevo. Câu SQL của hàng đợi chỉ chạy được trên Postgres, không kiểm ở đây. */
@ExtendWith(OutputCaptureExtension.class)
class EmailServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-24T03:00:00Z");
    private static final String KEY = "test-key";

    private final EmailOutboxRepository repository = mock();
    private final EmailOutbox email = new EmailOutbox();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final List<String> apiKeys = new CopyOnWriteArrayList<>();
    private final MutableClock clock = new MutableClock();
    private HttpServer server;
    private volatile int status = 201;
    private EmailService service;

    /** Đồng hồ chỉnh được giữa các lần gửi. */
    private static class MutableClock extends Clock {
        private Instant now = NOW;

        @Override
        public ZoneId getZone() {
            return TimeConfig.VIETNAM;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v3/smtp/email", exchange -> {
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            apiKeys.add(exchange.getRequestHeaders().getFirst("api-key"));
            byte[] body = "{\"message\":\"trả lời giả\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        service = service(mail(KEY));

        email.setId(9L);
        email.setKind(NotificationKind.ORDER_CONFIRMED);
        email.setDedupeKey("ORDER_CONFIRMED:123");
        email.setToEmail("khach@gmail.com");
        email.setToName("Nguyễn Minh Anh");
        email.setSubject("Đặt thuê thành công – RW000123");
        email.setHtmlBody("<p>Chào bạn</p>");
        email.setNextAttemptAt(NOW);
        given(repository.findNextDue(any())).willAnswer(inv -> Optional.of(email)
                .filter(e -> e.getStatus() == EmailStatus.PENDING
                        && !e.getNextAttemptAt().isAfter(inv.getArgument(0))));
        given(repository.findById(9L)).willReturn(Optional.of(email));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private MailProperties mail(String apiKey) {
        return new MailProperties(apiKey, "shop@rentwear.vn", "RentWear",
                "http://localhost:" + server.getAddress().getPort());
    }

    private EmailService service(MailProperties mail) {
        return new EmailService(repository, new BrevoClient(mail), mail,
                new TransactionTemplate(mock(PlatformTransactionManager.class)), clock);
    }

    @Test
    void sent_requestAsBrevoExpects() {
        service.sendDue();

        assertThat(apiKeys).containsExactly(KEY);
        assertThat(requests).singleElement().asString()
                .contains("\"sender\":{", "\"email\":\"shop@rentwear.vn\"", "\"name\":\"RentWear\"",
                        "\"to\":[{\"email\":\"khach@gmail.com\",\"name\":\"Nguyễn Minh Anh\"}]",
                        "\"subject\":\"Đặt thuê thành công – RW000123\"", "\"htmlContent\":\"<p>Chào bạn</p>\"");
        assertThat(email.getStatus()).isEqualTo(EmailStatus.SENT);
        assertThat(email.getAttempts()).isEqualTo(1);
        assertThat(email.getSentAt()).isEqualTo(NOW);
        assertThat(email.getLastError()).isNull();
    }

    /** Brevo trả 400 nếu tên người nhận dài hơn 70 ký tự. */
    @Test
    void longName_cutTo70() {
        email.setToName("A".repeat(100));
        service.sendDue();
        assertThat(requests.getFirst()).contains("\"" + "A".repeat(70) + "\"");
    }

    @Test
    void serverError_retriedAfter1_5_30_120Minutes_fifthFailureIsFinal() {
        status = 500;
        for (int minutes : new int[] {1, 5, 30, 120}) {
            service.sendDue();
            assertThat(email.getStatus()).isEqualTo(EmailStatus.PENDING);
            assertThat(email.getNextAttemptAt()).isEqualTo(clock.now.plus(Duration.ofMinutes(minutes)));
            assertThat(email.getLastError()).contains("500");
            // Chưa tới hạn thì không gửi lại
            int sent = requests.size();
            clock.now = email.getNextAttemptAt().minusSeconds(1);
            service.sendDue();
            assertThat(requests).hasSize(sent);
            clock.now = email.getNextAttemptAt();
        }

        service.sendDue();

        assertThat(email.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(email.getAttempts()).isEqualTo(5);
        clock.now = clock.now.plus(Duration.ofDays(1));
        service.sendDue();
        assertThat(requests).hasSize(5);
    }

    @Test
    void failsThenRecovers_sentErrorCleared() {
        status = 401;
        service.sendDue();
        assertThat(email.getStatus()).isEqualTo(EmailStatus.PENDING);

        status = 201;
        clock.now = email.getNextAttemptAt();
        service.sendDue();
        assertThat(email.getStatus()).isEqualTo(EmailStatus.SENT);
        assertThat(email.getAttempts()).isEqualTo(2);
        assertThat(email.getLastError()).isNull();
    }

    @Test
    void badRequest_failedAtOnce() {
        status = 400;
        service.sendDue();
        assertThat(email.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(email.getAttempts()).isEqualTo(1);
        assertThat(requests).hasSize(1);
    }

    @Test
    void networkError_retriedLater_neverThrows() {
        server.stop(0);
        assertThatCode(service::sendDue).doesNotThrowAnyException();
        assertThat(email.getStatus()).isEqualTo(EmailStatus.PENDING);
        assertThat(email.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(60));

        willThrow(new DataAccessResourceFailureException("db down")).given(repository).findNextDue(any());
        assertThatCode(service::sendDue).doesNotThrowAnyException();
    }

    /** App tắt giữa lần gửi thứ 5: không gửi lần thứ 6. */
    @Test
    void crashedDuringLastAttempt_markedFailed_notSent() {
        email.setAttempts(5);
        service.sendDue();
        assertThat(email.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(requests).isEmpty();
    }

    // ---------- Ghi hàng đợi ----------

    private Instant firstAttempt(String vnTime, boolean quiet) {
        clock.now = Instant.parse(vnTime + "+07:00");
        List<Instant> at = new ArrayList<>();
        given(repository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any())).willAnswer(inv -> {
            at.add(inv.getArgument(6));
            return 1;
        });
        service.enqueue(NotificationKind.ORDER_OVERDUE, "k", "khach@gmail.com", "A",
                new EmailTemplates.Email("s", "h"), quiet);
        return at.getFirst();
    }

    @ParameterizedTest
    @CsvSource({
            "2026-12-24T00:05:00, 2026-12-24T08:00:00",
            "2026-12-24T07:59:00, 2026-12-24T08:00:00",
            "2026-12-24T08:00:00, 2026-12-24T08:00:00",
            "2026-12-24T20:59:00, 2026-12-24T20:59:00",
            "2026-12-24T21:00:00, 2026-12-25T08:00:00",
            "2026-12-31T23:30:00, 2027-01-01T08:00:00"})
    void quietHours_jobEmailWaitsUntil8_othersSentNow(String now, String expected) {
        assertThat(firstAttempt(now, true)).isEqualTo(Instant.parse(expected + "+07:00"));
        assertThat(firstAttempt(now, false)).isEqualTo(Instant.parse(now + "+07:00"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"customer@rentwear.test", "a@b.EXAMPLE", "a@x.invalid", "a@localhost", "a@may.localhost", " "})
    void testDomains_neverQueued(String to) {
        service.enqueue(NotificationKind.ORDER_CONFIRMED, "k", to, "A", new EmailTemplates.Email("s", "h"), false);
        verifyNoInteractions(repository);
    }

    @Test
    void realDomainLookingLikeTest_queued() {
        service.enqueue(NotificationKind.ORDER_CONFIRMED, "k", "a@test.vn", "A", new EmailTemplates.Email("s", "h"), false);
        verify(repository).insertIfAbsent("ORDER_CONFIRMED", "k", "a@test.vn", "A", "s", "h", NOW, NOW);
    }

    @Test
    void noApiKey_nothingQueuedOrSent() {
        EmailService off = service(mail(" "));
        off.enqueue(NotificationKind.ORDER_CONFIRMED, "k", "a@gmail.com", "A", new EmailTemplates.Email("s", "h"), false);
        off.sendDue();
        assertThat(off.countDue()).isZero();
        verifyNoInteractions(repository);
        assertThat(requests).isEmpty();
    }

    @Test
    void countDue_cappedAtOneBatch() {
        given(repository.countDue(NOW)).willReturn(3L, 500L);
        assertThat(service.countDue()).isEqualTo(3);
        assertThat(service.countDue()).isEqualTo(EmailService.BATCH);
    }

    // ---------- Email mật khẩu ----------

    private PasswordMailer passwordMailer(String apiKey, String profile) {
        MailProperties mail = mail(apiKey);
        PasswordMailer[] self = new PasswordMailer[1];
        // Không có transaction: gửi ngay trong luồng của test
        ApplicationEventPublisher direct = e -> self[0].on((PasswordMailer.PasswordMail) e);
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        self[0] = new PasswordMailer(direct, new BrevoClient(mail), mail, new EmailTemplates("https://web.vn"),
                mock(StoreRepository.class), environment, clock, "https://web.vn");
        self[0].retryWait = Duration.ofMillis(1);
        return self[0];
    }

    private static User user(String email) {
        User u = new User();
        u.setEmail(email);
        u.setFullName("Minh Anh");
        return u;
    }

    @Test
    void passwordReset_sentDirectly_notQueued_linkNotLogged(CapturedOutput output) {
        passwordMailer(KEY, "dev").passwordReset(user("khach@gmail.com"), "SECRET123", NOW);

        assertThat(requests).singleElement().asString().contains("https://web.vn/reset-password?token=SECRET123");
        verifyNoInteractions(repository);
        assertThat(output.getAll()).doesNotContain("token=", "SECRET123");
    }

    @Test
    void passwordReset_threeAttempts_thenGivesUp_linkNotLogged(CapturedOutput output) {
        status = 500;
        passwordMailer(KEY, "prod").passwordReset(user("khach@gmail.com"), "SECRET123", NOW);
        assertThat(requests).hasSize(3);

        status = 400;
        passwordMailer(KEY, "prod").passwordReset(user("khach@gmail.com"), "SECRET123", NOW);
        assertThat(requests).hasSize(4);
        assertThat(output.getAll()).contains("PASSWORD_RESET").doesNotContain("token=", "SECRET123");
    }

    @Test
    void passwordReset_linkLoggedOnlyOnDevWithoutKey(CapturedOutput output) {
        passwordMailer("", "prod").passwordReset(user("a@rentwear.test"), "PROD1", NOW);
        passwordMailer(KEY, "dev").passwordReset(user("a@rentwear.test"), "DEV1", NOW);
        assertThat(output.getAll()).doesNotContain("token=", "PROD1", "DEV1");

        passwordMailer("", "dev").passwordReset(user("a@rentwear.test"), "DEV2", NOW);
        assertThat(output.getAll()).contains("https://web.vn/reset-password?token=DEV2");
        assertThat(requests).isEmpty();
    }

    @Test
    void passwordChanged_tellsCustomerToContactStore() {
        passwordMailer(KEY, "prod").passwordChanged(user("khach@gmail.com"));
        assertThat(requests).singleElement().asString()
                .contains("Nếu không phải bạn, liên hệ cửa hàng ngay", "10:00 ngày 24/12/2026")
                .doesNotContain("token=");
    }

    @Test
    void passwordMail_storeLookupFails_neverThrows() {
        StoreRepository stores = mock();
        willThrow(new DataAccessResourceFailureException("db down")).given(stores)
                .findAllByStatusOrderBySortOrderAsc(any());
        ApplicationEventPublisher publisher = mock();
        PasswordMailer mailer = new PasswordMailer(publisher, new BrevoClient(mail(KEY)), mail(KEY),
                new EmailTemplates("https://web.vn"), stores, new MockEnvironment(), clock, "https://web.vn");
        assertThatCode(() -> mailer.on(new PasswordMailer.PasswordMail("a@gmail.com", "A", "T", NOW)))
                .doesNotThrowAnyException();
        willThrow(new IllegalStateException("hỏng")).given(publisher).publishEvent(any(Object.class));
        assertThatCode(() -> mailer.passwordChanged(user("a@gmail.com"))).doesNotThrowAnyException();
    }
}
