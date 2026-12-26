package com.rentwear.audit;

import java.time.Instant;

import com.rentwear.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Một dòng nhật ký thao tác (bảng audit_logs, V24). Ghi qua AuditService, không sửa, không xóa từ giao diện. */
@Entity
@Table(name = "audit_logs")
@Getter
@Setter
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // NULL: chưa đăng nhập (vd đăng nhập sai)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    private User actor;

    // Chụp lại lúc thao tác
    @Column(name = "actor_email", length = 255)
    private String actorEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AuditAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = 20)
    private AuditTarget targetType;

    @Column(name = "target_id")
    private Long targetId;

    @Column(name = "target_label", length = 200)
    private String targetLabel;

    @Column(length = 1000)
    private String detail;

    @Column(length = 45)
    private String ip;

    // Service gán Instant.now(clock) khi thêm
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
