package com.rentwear.mail;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailOutboxRepository extends JpaRepository<EmailOutbox, Long> {

    /** Thêm email chờ gửi; sự kiện đã có email rồi thì bỏ qua. Trả số dòng đã thêm (0 hoặc 1). */
    @Modifying
    @Query(value = """
            INSERT INTO email_outbox (kind, dedupe_key, to_email, to_name, subject, html_body, next_attempt_at, created_at)
            VALUES (:kind, :dedupeKey, :toEmail, :toName, :subject, :html, :nextAttemptAt, :now)
            ON CONFLICT DO NOTHING""", nativeQuery = true)
    int insertIfAbsent(@Param("kind") String kind, @Param("dedupeKey") String dedupeKey,
            @Param("toEmail") String toEmail, @Param("toName") String toName, @Param("subject") String subject,
            @Param("html") String html, @Param("nextAttemptAt") Instant nextAttemptAt, @Param("now") Instant now);

    /** Khóa và lấy một email tới hạn. Email máy chủ khác đang nhận thì bỏ qua (hai bản app chạy chồng lúc deploy). */
    @Query(value = """
            SELECT * FROM email_outbox WHERE status = 'PENDING' AND next_attempt_at <= :now
            ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    Optional<EmailOutbox> findNextDue(@Param("now") Instant now);

    @Query("select count(e) from EmailOutbox e where e.status = com.rentwear.mail.EmailStatus.PENDING "
            + "and e.nextAttemptAt <= :now")
    long countDue(@Param("now") Instant now);
}
