package com.rentwear.job;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.mail.EmailService;
import com.rentwear.mail.MailProperties;
import com.rentwear.notification.AppNotifier;
import com.rentwear.notification.NotificationKind;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalPolicies;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;

/** Ba job của email, thông báo và dữ liệu cũ (contract Iter4 3.14). Gọi khi không có transaction nào đang mở. */
@Component
@RequiredArgsConstructor
public class NotificationJobs {
    // Câu xóa → giữ lại bao lâu
    private static final Map<String, Duration> PRUNE = Map.of(
            "DELETE FROM notifications WHERE created_at < :before", Duration.ofDays(90),
            "DELETE FROM email_outbox WHERE status IN ('SENT', 'FAILED') AND created_at < :before", Duration.ofDays(30),
            "DELETE FROM audit_logs WHERE created_at < :before", Duration.ofDays(180),
            "DELETE FROM login_throttles WHERE window_started_at < :before", Duration.ofDays(1));

    private final EntityManager em;
    private final AppNotifier notifier;
    private final EmailService emailService;
    private final MailProperties mail;
    private final RentalDates rentalDates;
    private final RentalPolicies policies;
    private final TransactionTemplate tx;
    private final Clock clock;

    /**
     * RETURN_REMINDER: đơn đang thuê, ngày trả từ hôm nay tới hôm nay + RETURN_REMINDER_DAYS, không phải giao trong hôm
     * nay, chưa nhắc cho ngày trả đó (khóa trùng như NotificationListener). Trả số đơn vừa nhắc.
     */
    @SuppressWarnings("unchecked")
    public int remindReturns() {
        LocalDate today = rentalDates.today();
        List<Tuple> due = em.createNativeQuery("""
                SELECT o.id AS id, o.user_id AS user_id, o.customer_email AS email
                FROM rental_orders o
                CROSS JOIN LATERAL (SELECT 'RETURN_REMINDER:' || o.id || ':' || to_char(o.end_date, 'YYYY-MM-DD') AS key) k
                WHERE o.status = 'PICKED_UP' AND o.end_date BETWEEN :today AND :lastDay AND o.picked_up_at < :startOfToday
                  AND NOT EXISTS (SELECT 1 FROM notifications n WHERE n.user_id = o.user_id AND n.dedupe_key = k.key)
                  AND NOT EXISTS (SELECT 1 FROM email_outbox e WHERE e.dedupe_key = k.key)
                ORDER BY o.id""", Tuple.class)
                .setParameter("today", today)
                .setParameter("lastDay", today.plusDays(policies.returnReminderDays()))
                .setParameter("startOfToday", today.atStartOfDay(clock.getZone()).toInstant())
                .getResultList();
        // Đơn không có ai để báo thì không để lại dấu vết nào, không loại ra là job phát lại mãi
        List<Long> ids = due.stream()
                .filter(t -> t.get("user_id") != null || mail.canSendTo(t.get("email", String.class)))
                .map(t -> t.get("id", Number.class).longValue()).toList();
        ids.forEach(id -> notifier.publish(NotificationKind.RETURN_REMINDER, id));
        return ids.size();
    }

    /** SEND_EMAILS: đưa email tới hạn sang luồng gửi rồi về ngay (job còn chạy trong API dashboard). */
    public int sendEmails() {
        int due = emailService.countDue();
        if (due > 0) {
            emailService.sendDueLater();
        }
        return due;
    }

    /** PRUNE_OLD_DATA: trả tổng số dòng đã xóa. */
    public int pruneOldData() {
        Instant now = Instant.now(clock);
        return tx.execute(s -> PRUNE.entrySet().stream()
                .mapToInt(e -> em.createNativeQuery(e.getKey()).setParameter("before", now.minus(e.getValue()))
                        .executeUpdate())
                .sum());
    }
}
