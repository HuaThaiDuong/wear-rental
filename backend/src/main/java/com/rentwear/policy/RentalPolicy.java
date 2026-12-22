package com.rentwear.policy;

import java.time.Instant;

import com.rentwear.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Chính sách thuê (bảng rental_policies, V10), mỗi dòng một con số. Setting List (Iter3) chỉ sửa value.
 * Field tên code, không đặt "key" (trùng KEY() của JPQL).
 */
@Entity
@Table(name = "rental_policies")
@Getter
public class RentalPolicy {
    @Id
    @Column(length = 50)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Setter
    @Column(nullable = false)
    private Long value;

    // VND, PERCENT, DAY, HOUR, MINUTE, COUNT (DB có CHECK)
    @Column(nullable = false, length = 10)
    private String unit;

    @Column(length = 500)
    private String description;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    // Giới hạn của value khi sửa (V21)
    @Column(name = "min_value")
    private Long minValue;

    @Column(name = "max_value")
    private Long maxValue;

    @Setter
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Setter
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;
}
