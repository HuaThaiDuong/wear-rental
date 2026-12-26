package com.rentwear.mail;

import java.time.Instant;

import com.rentwear.notification.NotificationKind;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Hàng đợi email (bảng email_outbox, V24). Email mật khẩu không đi qua đây: nội dung có link bí mật. */
@Entity
@Table(name = "email_outbox")
@Getter
@Setter
public class EmailOutbox {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationKind kind;

    // Mỗi sự kiện một email
    @Column(name = "dedupe_key", nullable = false, length = 100, unique = true)
    private String dedupeKey;

    @Column(name = "to_email", nullable = false, length = 255)
    private String toEmail;

    @Column(name = "to_name", length = 100)
    private String toName;

    @Column(nullable = false, length = 200)
    private String subject;

    // Cột TEXT
    @Column(name = "html_body", nullable = false)
    private String htmlBody;

    // Khởi tạo sẵn: Hibernate chèn mọi cột, không dùng DEFAULT của DB
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EmailStatus status = EmailStatus.PENDING;

    @Column(nullable = false)
    private int attempts;

    // Tới giờ này mới gửi (lần đầu, thử lại, đợi hết giờ yên tĩnh)
    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    // Service gán Instant.now(clock) khi thêm
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "sent_at")
    private Instant sentAt;
}
