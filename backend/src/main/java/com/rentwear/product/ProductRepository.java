package com.rentwear.product;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {
    List<Product> findByStatus(ProductStatus status, Pageable pageable);

    List<Product> findByStatusAndCategory_Slug(ProductStatus status, String slug, Pageable pageable);
}
