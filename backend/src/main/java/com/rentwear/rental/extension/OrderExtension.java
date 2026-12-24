package com.rentwear.rental.extension;

import java.time.Instant;
import java.time.LocalDate;

import com.rentwear.rental.RentalOrder;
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

/** Yêu cầu gia hạn (bảng order_extensions, V24). DB chỉ cho mỗi đơn một yêu cầu PENDING. */
@Entity
@Table(name = "order_extensions")
@Getter
@Setter
public class OrderExtension {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private RentalOrder order;

    @Column(name = "old_end_date", nullable = false)
    private LocalDate oldEndDate;

    @Column(name = "new_end_date", nullable = false)
    private LocalDate newEndDate;

    @Column(nullable = false)
    private Long fee;

    // Khởi tạo sẵn: Hibernate chèn mọi cột, không dùng DEFAULT của DB
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ExtensionStatus status = ExtensionStatus.PENDING;

    @Column(name = "fail_reason", length = 255)
    private String failReason;

    // Chỉ có khi chờ khách trả online
    @Column(name = "expires_at")
    private Instant expiresAt;

    // Nhân viên gia hạn tại quầy; NULL: khách
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    // Service gán Instant.now(clock) khi thêm
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "applied_at")
    private Instant appliedAt;
}
