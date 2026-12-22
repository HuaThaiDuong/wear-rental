package com.rentwear.maintenance;

import java.time.Instant;
import java.time.LocalDate;

import com.rentwear.product.ProductItem;
import com.rentwear.rental.RentalOrderItem;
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

/** Phiếu giặt/sửa một bộ đồ (bảng maintenance_tickets, V21). */
@Entity
@Table(name = "maintenance_tickets")
@Getter
@Setter
public class MaintenanceTicket {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_item_id", nullable = false)
    private ProductItem productItem;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MaintenanceType type;

    // Khởi tạo sẵn: Hibernate chèn mọi cột, không dùng DEFAULT của DB
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private MaintenanceStatus status = MaintenanceStatus.OPEN;

    // Dòng đơn sinh ra phiếu lúc trả đồ; NULL: phiếu tạo tay
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_order_item_id")
    private RentalOrderItem sourceOrderItem;

    @Column(length = 500)
    private String note;

    private Long cost;

    // Phải xong trước lịch giữ kế tiếp
    @Column(name = "due_date")
    private LocalDate dueDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "completed_by")
    private User completedBy;

    // Service gán Instant.now(clock) khi thêm (createdAt, updatedAt) và khi sửa (updatedAt)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
