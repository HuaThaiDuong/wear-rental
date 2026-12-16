package com.rentwear.rental.cart;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    // Cả giỏ (tối đa 20 dòng), xếp như GET /api/me/cart
    @EntityGraph(attributePaths = "product")
    List<CartItem> findByUserIdOrderByStartDateAscEndDateAscIdAsc(Long userId);

    @EntityGraph(attributePaths = "product")
    Optional<CartItem> findByIdAndUserId(Long id, Long userId);

    // Checkout: id không phải của khách thì không trả về
    @EntityGraph(attributePaths = "product")
    List<CartItem> findByIdInAndUserIdOrderByIdAsc(Collection<Long> ids, Long userId);
}
