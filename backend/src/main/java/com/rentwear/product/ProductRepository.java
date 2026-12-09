package com.rentwear.product;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {
    List<Product> findByStatus(ProductStatus status, Pageable pageable);

    List<Product> findByStatusAndCategory_Slug(ProductStatus status, String slug, Pageable pageable);
}
