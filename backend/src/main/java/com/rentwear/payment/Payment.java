package com.rentwear.payment;

import java.time.Instant;

import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.extension.OrderExtension;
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

/**
 * Tiền vào/ra của đơn (bảng payments, V15). Iter2: CHARGE khi đặt, REFUND (PENDING) khi hủy đơn đã trả.
 */
@Entity
@Table(name = "payments")
@Getter
@Setter
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private RentalOrder order;

    // Khởi tạo sẵn: Hibernate chèn mọi cột, không dùng DEFAULT của DB
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PaymentType type = PaymentType.CHARGE;

    // Không khởi tạo sẵn: mọi chỗ tạo Payment phải tự gán. DB có CHECK purpose hợp với type
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentPurpose purpose;

    // Yêu cầu gia hạn của khoản tiền; bắt buộc với khoản EXTENSION (DB có CHECK)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "extension_id")
    private OrderExtension extension;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod method;

    @Column(nullable = false)
    private Long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    // orderCode gửi PayOS
    @Column(name = "provider_order_code", unique = true)
    private Long providerOrderCode;

    @Column(name = "payment_link_id", length = 64)
    private String paymentLinkId;

    @Column(name = "checkout_url", length = 500)
    private String checkoutUrl;

    // Chuỗi VietQR PayOS trả về
    @Column(name = "qr_code", length = 1000)
    private String qrCode;

    @Column(name = "bank_bin", length = 10)
    private String bankBin;

    @Column(name = "account_number", length = 30)
    private String accountNumber;

    @Column(name = "account_name", length = 100)
    private String accountName;

    // Nội dung chuyển khoản
    @Column(length = 50)
    private String description;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    // Mã giao dịch ngân hàng
    @Column(length = 100)
    private String reference;

    @Column(length = 255)
    private String note;

    // Nhân viên ghi nhận (CASH, BANK_TRANSFER, REFUND); NULL với PayOS
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    // Người bấm "đã hoàn/đã thu" ở Payment List, hoặc nhân viên quyết toán ngay tại quầy
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processed_by")
    private User processedBy;

    // Service gán Instant.now(clock) khi thêm
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
