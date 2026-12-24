package com.rentwear.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Báo một sự kiện cần gửi email/thông báo (contract Iter4 10.2). Gọi ở bất kỳ đâu, trong hoặc ngoài transaction.
 * Phần nghe phải dùng @TransactionalEventListener(phase = AFTER_COMMIT, fallbackExecution = true): Spring giữ sự kiện
 * tới khi commit, transaction bị hủy thì bỏ. Nghe bằng @EventListener thường là gửi cả khi đơn bị rollback.
 */
@Service
@RequiredArgsConstructor
public class AppNotifier {
    private static final Logger log = LoggerFactory.getLogger(AppNotifier.class);

    private final ApplicationEventPublisher publisher;

    /** Không bao giờ ném lỗi: thông báo hỏng không được làm hỏng đơn. */
    public void publish(NotificationKind kind, Long refId) {
        try {
            publisher.publishEvent(new NotificationEvent(kind, refId));
        } catch (RuntimeException e) {
            log.error("Không phát được sự kiện {} {}", kind, refId, e);
        }
    }
}
