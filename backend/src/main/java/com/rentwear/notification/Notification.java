package com.rentwear.notification;

import java.time.Instant;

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

/**
 * Thông báo trên web (chuông), mỗi người nhận một dòng (bảng notifications, V24). DB có unique (user_id,
 * dedupe_key).
 */
@Entity
@Table(name = "notifications")
@Getter
@Setter
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationKind kind;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 500)
    private String body;

    // Đường dẫn trong web, vd /account/rentals/123
    @Column(length = 255)
    private String link;

    // Một sự kiện chỉ báo một lần cho mỗi người, vd ORDER_CONFIRMED:123
    @Column(name = "dedupe_key", nullable = false, length = 100)
    private String dedupeKey;

    // NULL: chưa đọc
    @Column(name = "read_at")
    private Instant readAt;

    // Service gán Instant.now(clock) khi thêm
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
