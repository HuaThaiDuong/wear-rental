package com.rentwear.product;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

public interface ProductItemRepository extends JpaRepository<ProductItem, Long> {
    List<ProductItem> findByProductIdInAndStatusNot(Collection<Long> productIds, ProductItemStatus status);

    List<ProductItem> findByProductId(Long productId);

    Optional<ProductItem> findByIdAndProductId(Long id, Long productId);

    long countByProductIdAndSize(Long productId, ProductSize size);

    boolean existsByCode(String code);

    // Khóa bộ đồ để đổi trạng thái. Thứ tự khóa toàn hệ thống: đơn trước (id tăng dần), bộ đồ sau
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProductItem> findWithLockById(Long id);
}
