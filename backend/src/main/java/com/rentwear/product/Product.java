package com.rentwear.product;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import com.rentwear.category.Category;
import com.rentwear.occasion.Occasion;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "products")
@Getter
@Setter
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 160, unique = true)
    private String slug;

    @Column(length = 2000)
    private String description;

    @Column(name = "price_per_day", nullable = false)
    private Long pricePerDay;

    @Column(name = "deposit_amount", nullable = false)
    private Long depositAmount;

    @Column(name = "rent_count", nullable = false)
    private Integer rentCount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProductStatus status;

    // Service gán Instant.now() khi thêm (createdAt, updatedAt) và khi sửa (updatedAt)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // LAZY (mặc định của ManyToMany)
    @ManyToMany
    @JoinTable(name = "product_occasions",
            joinColumns = @JoinColumn(name = "product_id"),
            inverseJoinColumns = @JoinColumn(name = "occasion_id"))
    private Set<Occasion> occasions = new HashSet<>();
}
