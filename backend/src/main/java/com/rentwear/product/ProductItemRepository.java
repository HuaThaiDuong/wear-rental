package com.rentwear.product;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductItemRepository extends JpaRepository<ProductItem, Long> {
    List<ProductItem> findByProductIdInAndStatusNot(Collection<Long> productIds, ProductItemStatus status);

    List<ProductItem> findByProductId(Long productId);

    Optional<ProductItem> findByIdAndProductId(Long id, Long productId);

    long countByProductIdAndSize(Long productId, ProductSize size);

    boolean existsByCode(String code);
}
