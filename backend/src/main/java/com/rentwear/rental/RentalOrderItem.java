package com.rentwear.rental;

import java.time.Instant;
import java.time.LocalDate;

import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductSize;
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
 * Một bộ đồ trong đơn (bảng rental_order_items, V15). Thuê 2 bộ = 2 dòng.
 * active = true: đang giữ lịch bộ đồ trong [startDate, endDate]. EXCLUDE ex_rental_item_no_overlap
 * ở DB chặn hai dòng active trùng ngày của cùng một bộ (daterange không map trong JPA).
 */
@Entity
@Table(name = "rental_order_items")
@Getter
@Setter
public class RentalOrderItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private RentalOrder order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_item_id", nullable = false)
    private ProductItem productItem;

    // Tên sản phẩm lúc đặt
    @Column(name = "product_name", nullable = false, length = 150)
    private String productName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ProductSize size;

    @Column(length = 30)
    private String color;

    @Column(name = "price_per_day", nullable = false)
    private Long pricePerDay;

    @Column(name = "deposit_amount", nullable = false)
    private Long depositAmount;

    // pricePerDay * số ngày thuê
    @Column(name = "rental_fee", nullable = false)
    private Long rentalFee;

    // Bằng ngày của đơn
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    // Khởi tạo sẵn: Hibernate chèn mọi cột, không dùng DEFAULT của DB
    @Column(nullable = false)
    private Boolean active = true;

    // Trả đồ & kiểm tra (V21); NULL: chưa trả
    @Column(name = "returned_at")
    private Instant returnedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_condition", length = 10)
    private ReturnCondition returnCondition;

    @Column(name = "late_days")
    private Integer lateDays;

    @Column(name = "late_fee")
    private Long lateFee;

    @Column(name = "damage_fee")
    private Long damageFee;

    @Column(name = "inspection_note", length = 500)
    private String inspectionNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inspected_by")
    private User inspectedBy;
}
