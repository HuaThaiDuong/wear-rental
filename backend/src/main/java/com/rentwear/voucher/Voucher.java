package com.rentwear.voucher;

import java.time.Instant;
import java.time.LocalDate;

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

/** Mã giảm giá (bảng vouchers, V24). Chỉ giảm tiền thuê, không giảm cọc. */
@Entity
@Table(name = "vouchers")
@Getter
@Setter
public class Voucher {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Chữ hoa và số, DB có CHECK ^[A-Z0-9]{3,20}$
    @Column(nullable = false, length = 20, unique = true)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private VoucherType type;

    // % (PERCENT) hoặc số tiền (FIXED)
    @Column(nullable = false)
    private Long value;

    // Chỉ PERCENT; NULL: không giới hạn
    @Column(name = "max_discount")
    private Long maxDiscount;

    // Khởi tạo sẵn: Hibernate chèn mọi cột, không dùng DEFAULT của DB
    @Column(name = "min_rental_fee", nullable = false)
    private Long minRentalFee = 0L;

    // NULL: không giới hạn
    @Column(name = "usage_limit")
    private Integer usageLimit;

    @Column(name = "per_user_limit", nullable = false)
    private Integer perUserLimit = 1;

    // Ngày VN, tính cả hai đầu
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    // Hiện gợi ý ở trang đặt thuê
    @Column(name = "is_public", nullable = false)
    private boolean publicVisible = true;

    @Column(nullable = false)
    private boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    // Service gán Instant.now(clock) khi thêm (createdAt, updatedAt) và khi sửa (updatedAt)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
