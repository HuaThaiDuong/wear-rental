package com.rentwear.occasion;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Dịp sử dụng (bảng occasions, V10): Đám cưới, Chụp ảnh & kỷ yếu... */
@Entity
@Table(name = "occasions")
@Getter
@Setter
public class Occasion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, length = 80, unique = true)
    private String slug;

    private String description;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    // Service gán Instant.now() trước khi lưu (DB DEFAULT không chạy vì Hibernate ghi cả cột)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
