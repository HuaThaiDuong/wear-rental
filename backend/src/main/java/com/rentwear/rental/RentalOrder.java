package com.rentwear.rental;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.BatchSize;

import com.rentwear.store.Store;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Đơn thuê (bảng rental_orders, V15). Một đơn = một khoảng ngày nhận–trả tại một cửa hàng.
 * Mã đơn hiển thị tính từ id: OrderCodes.format(id).
 */
@Entity
@Table(name = "rental_orders")
@Getter
@Setter
public class RentalOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // NULL: đơn tại quầy / đơn mẫu
    @Column(name = "user_id")
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false)
    private Store store;

    // Khởi tạo sẵn: Hibernate chèn mọi cột, không dùng DEFAULT của DB
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private OrderChannel channel = OrderChannel.ONLINE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RentalOrderStatus status;

    // Thông tin khách chụp lại lúc đặt
    @Column(name = "customer_name", nullable = false, length = 100)
    private String customerName;

    @Column(name = "customer_phone", nullable = false, length = 20)
    private String customerPhone;

    @Column(name = "customer_email", length = 255)
    private String customerEmail;

    @Column(length = 500)
    private String note;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    // DB có CHECK rental_days = end_date - start_date + 1
    @Column(name = "rental_days", nullable = false)
    private Integer rentalDays;

    @Column(name = "rental_fee", nullable = false)
    private Long rentalFee;

    @Column(name = "deposit_amount", nullable = false)
    private Long depositAmount;

    // DB có CHECK total_amount = rental_fee + deposit_amount
    @Column(name = "total_amount", nullable = false)
    private Long totalAmount;

    @Column(name = "hold_expires_at")
    private Instant holdExpiresAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    // Khách chọn trả khi nhận đồ (V19). Vẫn true sau khi đã thu tiền; còn nợ hay không: isAwaitingPickupPayment()
    @Column(name = "pay_on_pickup", nullable = false)
    private boolean payOnPickup;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancelled_by", length = 10)
    private CancelledBy cancelledBy;

    @Column(name = "cancel_reason", length = 255)
    private String cancelReason;

    @Column(name = "cancel_fee")
    private Long cancelFee;

    @Column(name = "refund_amount")
    private Long refundAmount;

    // Service gán Instant.now(clock) khi thêm (createdAt, updatedAt) và khi sửa (updatedAt)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // Các bộ đồ của đơn. BatchSize: danh sách đơn nạp items theo lô, không mỗi đơn một câu SQL
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    @BatchSize(size = 50)
    private List<RentalOrderItem> items = new ArrayList<>();

    /** Đơn trả khi nhận đồ (COD) đã giữ chỗ nhưng chưa thu tiền. */
    public boolean isAwaitingPickupPayment() {
        return status == RentalOrderStatus.CONFIRMED && payOnPickup && paidAt == null;
    }
}
