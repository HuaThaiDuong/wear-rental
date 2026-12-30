package com.rentwear.wishlist;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rentwear.product.Product;

public interface WishlistRepository extends JpaRepository<WishlistItem, Long> {

    /** Sản phẩm đang bán, thêm gần đây trước. */
    @Query("select w.product from WishlistItem w where w.userId = :userId "
            + "and w.product.status = com.rentwear.product.ProductStatus.ACTIVE order by w.createdAt desc, w.id desc")
    Page<Product> findActiveProducts(@Param("userId") Long userId, Pageable pageable);

    @Query("select w.product.id from WishlistItem w where w.userId = :userId "
            + "and w.product.status = com.rentwear.product.ProductStatus.ACTIVE order by w.createdAt desc, w.id desc")
    List<Long> findActiveProductIds(@Param("userId") Long userId);

    /** Đã có rồi thì bỏ qua: bấm đúp không lỗi. */
    @Modifying
    @Query(value = """
            INSERT INTO wishlist_items (user_id, product_id, created_at) VALUES (:userId, :productId, :now)
            ON CONFLICT DO NOTHING""", nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId, @Param("productId") Long productId, @Param("now") Instant now);

    @Modifying
    @Query("delete from WishlistItem w where w.userId = :userId and w.product.id = :productId")
    int remove(@Param("userId") Long userId, @Param("productId") Long productId);
}
