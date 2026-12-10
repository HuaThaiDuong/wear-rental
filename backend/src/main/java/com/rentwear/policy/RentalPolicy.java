package com.rentwear.policy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

/**
 * Chính sách thuê (bảng rental_policies, V10), mỗi dòng một con số. Iter1 chỉ đọc.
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

    @Column(nullable = false)
    private Long value;

    // VND, PERCENT, DAY, HOUR, MINUTE (DB có CHECK)
    @Column(nullable = false, length = 10)
    private String unit;

    @Column(length = 500)
    private String description;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;
}
