package com.rentwear.mail;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;

import com.rentwear.config.AsyncConfig;
import com.rentwear.notification.NotificationKind;
import com.rentwear.rental.event.OrderEventService;

import lombok.RequiredArgsConstructor;

/**
 * Hàng đợi email (contract Iter4 3.2, 10.4): ghi hàng đợi trong transaction của người gọi, gửi ở luồng notifyExecutor.
 * Gửi lỗi thì chờ 1 phút, 5 phút, 30 phút, 2 giờ rồi thử lại (job SEND_EMAILS), tổng 5 lần.
 */
@Service
@RequiredArgsConstructor
public class EmailService {
    /** Số email tối đa mỗi lượt gửi, để một đợt Brevo chậm không giữ luồng thông báo quá lâu. */
    static final int BATCH = 20;
    private static final int MAX_ATTEMPTS = 5;
    // Sau lần gửi thứ 1, 2, 3, 4
    private static final List<Duration> RETRY_AFTER = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(30), Duration.ofHours(2));
    // Giờ yên tĩnh theo giờ VN: từ 21h tới trước 8h
    private static final LocalTime QUIET_FROM = LocalTime.of(21, 0);
    private static final LocalTime QUIET_TO = LocalTime.of(8, 0);
    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final EmailOutboxRepository repository;
    private final BrevoClient brevo;
    private final MailProperties mail;
    private final TransactionTemplate tx;
    private final Clock clock;

    /**
     * Thêm email vào hàng đợi, gọi trong transaction. Chưa cấu hình khóa hoặc địa chỉ không gửi được thì bỏ qua: không
     * để dồn lại rồi gửi hàng loạt thư cũ khi có khóa. quiet: email do job tạo, sinh trong giờ yên tĩnh thì đợi tới 8h.
     */
    public void enqueue(NotificationKind kind, String dedupeKey, String toEmail, String toName,
            EmailTemplates.Email email, boolean quiet) {
        if (!mail.canSendTo(toEmail)) {
            return;
        }
        repository.insertIfAbsent(kind.name(), dedupeKey, toEmail.trim(), toName, email.subject(), email.html(),
                quiet ? afterQuietHours() : Instant.now(clock), Instant.now(clock));
    }

    /** Số email tới hạn mà một lượt gửi sẽ nhận. */
    public int countDue() {
        return mail.isConfigured() ? (int) Math.min(BATCH, repository.countDue(Instant.now(clock))) : 0;
    }

    /** Như sendDue nhưng chạy ở luồng gửi, trả về ngay (job SEND_EMAILS). */
    @Async(AsyncConfig.NOTIFY_EXECUTOR)
    public void sendDueLater() {
        sendDue();
    }

    /** Gửi các email tới hạn, tối đa BATCH. Gọi khi không có transaction nào đang mở. Không bao giờ ném lỗi. */
    public void sendDue() {
        if (!mail.isConfigured()) {
            return;
        }
        try {
            for (int i = 0; i < BATCH && sendNext(); i++) {
                // sendNext làm hết việc
            }
        } catch (RuntimeException e) {
            log.error("Lượt gửi email bị lỗi", e);
        }
    }

    /** Nhận một email (commit), gửi, rồi ghi kết quả (transaction khác). Trả false khi không còn email tới hạn. */
    private boolean sendNext() {
        EmailOutbox email = tx.execute(s -> repository.findNextDue(Instant.now(clock)).map(this::claim).orElse(null));
        if (email == null) {
            return false;
        }
        if (email.getStatus() != EmailStatus.PENDING) {
            return true;
        }
        try {
            brevo.send(email.getToEmail(), email.getToName(), email.getSubject(), email.getHtmlBody());
        } catch (RuntimeException e) {
            boolean failed = e instanceof HttpClientErrorException.BadRequest || email.getAttempts() >= MAX_ATTEMPTS;
            log.warn("Gửi email {} lần {} không được{}: {}", email.getDedupeKey(), email.getAttempts(),
                    failed ? ", bỏ" : "", e.getMessage());
            finish(email.getId(), failed ? EmailStatus.FAILED : EmailStatus.PENDING, e);
            return true;
        }
        finish(email.getId(), EmailStatus.SENT, null);
        return true;
    }

    /** Tăng số lần và đẩy hạn trước khi gọi mạng: app tắt giữa chừng thì email vẫn được thử lại, không gửi dồn. */
    private EmailOutbox claim(EmailOutbox e) {
        if (e.getAttempts() >= MAX_ATTEMPTS) {
            // App tắt giữa lần gửi cuối
            e.setStatus(EmailStatus.FAILED);
            return e;
        }
        e.setAttempts(e.getAttempts() + 1);
        e.setNextAttemptAt(Instant.now(clock)
                .plus(RETRY_AFTER.get(Math.min(e.getAttempts(), RETRY_AFTER.size()) - 1)));
        return e;
    }

    private void finish(Long id, EmailStatus status, RuntimeException error) {
        tx.executeWithoutResult(s -> repository.findById(id).ifPresent(e -> {
            e.setStatus(status);
            e.setLastError(error == null ? null : OrderEventService.cut(String.valueOf(error.getMessage())));
            if (status == EmailStatus.SENT) {
                e.setSentAt(Instant.now(clock));
            }
        }));
    }

    /** Bây giờ, hoặc 8h sáng gần nhất nếu đang trong giờ yên tĩnh. */
    private Instant afterQuietHours() {
        ZonedDateTime now = ZonedDateTime.now(clock);
        if (!now.toLocalTime().isBefore(QUIET_FROM)) {
            return now.plusDays(1).with(QUIET_TO).toInstant();
        }
        return now.toLocalTime().isBefore(QUIET_TO) ? now.with(QUIET_TO).toInstant() : now.toInstant();
    }
}
