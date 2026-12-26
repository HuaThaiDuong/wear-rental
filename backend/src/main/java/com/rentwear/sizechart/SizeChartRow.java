package com.rentwear.sizechart;

import com.rentwear.category.Category;
import com.rentwear.product.ProductSize;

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

/** Một dòng bảng size của danh mục (bảng size_chart_rows, V24). DB có unique (danh mục, size). */
@Entity
@Table(name = "size_chart_rows")
@Getter
@Setter
public class SizeChartRow {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ProductSize size;

    // Số đo là chữ dạng "84–87" hoặc "84"; NULL: danh mục không dùng số đo này
    @Column(name = "height_cm", length = 20)
    private String heightCm;

    @Column(name = "weight_kg", length = 20)
    private String weightKg;

    @Column(name = "bust_cm", length = 20)
    private String bustCm;

    @Column(name = "waist_cm", length = 20)
    private String waistCm;

    @Column(name = "hip_cm", length = 20)
    private String hipCm;
}
