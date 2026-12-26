package com.rentwear.mail;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.HttpClientErrorException;

import com.rentwear.config.AsyncConfig;
import com.rentwear.store.Store;
import com.rentwear.store.StoreRepository;
import com.rentwear.store.StoreStatus;
import com.rentwear.user.User;

/**
 * Hai email mật khẩu (contract Iter4 3.2). Không qua email_outbox và không ghi log nội dung: có link bí mật.
 * Gọi trong transaction; gửi thẳng sau khi commit, ở luồng notifyExecutor, tối đa 3 lần.
 */
@Component
public class PasswordMailer {
    private static final int MAX_ATTEMPTS = 3;
    private static final Logger log = LoggerFactory.getLogger(PasswordMailer.class);

    /** Test đặt ngắn lại. */
    Duration retryWait = Duration.ofSeconds(5);

    private final ApplicationEventPublisher publisher;
    private final BrevoClient brevo;
    private final MailProperties mail;
    private final EmailTemplates templates;
    private final StoreRepository storeRepository;
    private final Environment environment;
    private final Clock clock;
    private final String frontendUrl;

    public PasswordMailer(ApplicationEventPublisher publisher, BrevoClient brevo, MailProperties mail,
            EmailTemplates templates, StoreRepository storeRepository, Environment environment, Clock clock,
            @Value("${app.frontend-url}") String frontendUrl) {
        this.publisher = publisher;
        this.brevo = brevo;
        this.mail = mail;
        this.templates = templates;
        this.storeRepository = storeRepository;
        this.environment = environment;
        this.clock = clock;
        this.frontendUrl = frontendUrl;
    }

    /** token null: email PASSWORD_CHANGED, at là lúc đổi. Có token: email PASSWORD_RESET, at là lúc hết hạn. */
    record PasswordMail(String toEmail, String toName, String token, Instant at) {
        /** Không để token lọt ra log qua toString mặc định của record. */
        @Override
        public String toString() {
            return "PasswordMail[" + toEmail + ", " + (token == null ? "PASSWORD_CHANGED" : "PASSWORD_RESET") + "]";
        }
    }

    /** PASSWORD_RESET: gửi link đặt lại mật khẩu. */
    public void passwordReset(User user, String token, Instant expiresAt) {
        publish(new PasswordMail(user.getEmail(), user.getFullName(), token, expiresAt));
    }

    /** PASSWORD_CHANGED: báo mật khẩu vừa đổi (tự đổi, hoặc đặt lại qua link). */
    public void passwordChanged(User user) {
        publish(new PasswordMail(user.getEmail(), user.getFullName(), null, Instant.now(clock)));
    }

    private void publish(PasswordMail m) {
        try {
            publisher.publishEvent(m);
        } catch (RuntimeException e) {
            log.error("Không phát được {}", m, e);
        }
    }

    @Async(AsyncConfig.NOTIFY_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(PasswordMail m) {
        try {
            String link = m.token() == null ? null : frontendUrl + "/reset-password?token=" + m.token();
            if (!mail.canSendTo(m.toEmail())) {
                skipped(m, link);
                return;
            }
            Store store = storeRepository.findAllByStatusOrderBySortOrderAsc(StoreStatus.ACTIVE).stream().findFirst()
                    .orElse(null);
            send(m, link == null ? templates.passwordChanged(m.toName(), m.at(), store)
                    : templates.passwordReset(m.toName(), link, m.at(), store));
        } catch (RuntimeException e) {
            log.error("Không gửi được {}: {}", m, safeMessage(m, e));
        }
    }

    private void skipped(PasswordMail m, String link) {
        if (link != null && !mail.isConfigured() && environment.acceptsProfiles(Profiles.of("dev"))) {
            // Chỉ máy dev chưa có khóa email: không có cách nào khác để thử đặt lại mật khẩu
            log.info("[DEV] Link đặt lại mật khẩu cho {} (hết hạn {}): {}", m.toEmail(), templates.time(m.at()), link);
        } else {
            log.info("Không gửi {}: {}", m, mail.isConfigured() ? "tên miền thử nghiệm" : "chưa cấu hình app.mail");
        }
    }

    private void send(PasswordMail m, EmailTemplates.Email email) {
        for (int attempt = 1; ; attempt++) {
            try {
                brevo.send(m.toEmail(), m.toName(), email.subject(), email.html());
                return;
            } catch (RuntimeException e) {
                log.warn("Gửi {} lần {} không được: {}", m, attempt, safeMessage(m, e));
                if (attempt == MAX_ATTEMPTS || e instanceof HttpClientErrorException.BadRequest) {
                    return;
                }
            }
            try {
                Thread.sleep(retryWait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** Thông báo lỗi có thể kèm nội dung máy chủ trả về: che token. */
    private static String safeMessage(PasswordMail m, RuntimeException e) {
        String message = e.toString();
        return m.token() == null ? message : message.replace(m.token(), "***");
    }
}
