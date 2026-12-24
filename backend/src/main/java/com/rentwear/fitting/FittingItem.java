package com.rentwear.fitting;

import com.rentwear.product.Product;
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

/** Một sản phẩm khách muốn thử (bảng fitting_items, V24). DB có unique (lịch, sản phẩm). */
@Entity
@Table(name = "fitting_items")
@Getter
@Setter
public class FittingItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false)
    private FittingAppointment appointment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    // NULL: thử nhiều size
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private ProductSize size;
}
