package com.rentwear.fitting;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.BatchSize;

import com.rentwear.rental.CancelledBy;
import com.rentwear.store.Store;
import com.rentwear.user.User;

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

/** Lịch thử đồ tại cửa hàng (bảng fitting_appointments, V24). Không giữ đồ. */
@Entity
@Table(name = "fitting_appointments")
@Getter
@Setter
public class FittingAppointment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false)
    private Store store;

    // Ngày VN
    @Column(name = "fit_date", nullable = false)
    private LocalDate fitDate;

    // 9 nghĩa là 9:00–10:00
    @Column(name = "slot_hour", nullable = false)
    private Integer slotHour;

    @Column(name = "customer_name", nullable = false, length = 100)
    private String customerName;

    @Column(name = "customer_phone", nullable = false, length = 20)
    private String customerPhone;

    @Column(length = 500)
    private String note;

    // Khởi tạo sẵn: Hibernate chèn mọi cột, không dùng DEFAULT của DB
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private FittingStatus status = FittingStatus.BOOKED;

    // Chỉ CUSTOMER hoặc STAFF (DB có CHECK)
    @Enumerated(EnumType.STRING)
    @Column(name = "cancelled_by", length = 10)
    private CancelledBy cancelledBy;

    @Column(name = "cancel_reason", length = 255)
    private String cancelReason;

    // Nhân viên bấm xong/không tới/hủy
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handled_by")
    private User handledBy;

    // Service gán Instant.now(clock) khi thêm (createdAt, updatedAt) và khi sửa (updatedAt)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "appointment", cascade = CascadeType.ALL)
    @BatchSize(size = 50)
    private List<FittingItem> items = new ArrayList<>();
}
