package com.rentwear.review;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rentwear.product.ProductSize;

public interface ReviewRepository extends JpaRepository<Review, Long>, JpaSpecificationExecutor<Review> {

    interface StarCount {
        int getRating();

        long getTotal();
    }

    interface OrderSize {
        Long getOrderId();

        ProductSize getSize();
    }

    @Query("select p.id from Product p where p.slug = :slug and p.status = com.rentwear.product.ProductStatus.ACTIVE")
    Optional<Long> findActiveProductId(@Param("slug") String slug);

    @EntityGraph(attributePaths = "user")
    Page<Review> findByProductIdAndHiddenFalseOrderByCreatedAtDescIdDesc(Long productId, Pageable pageable);

    /** Số đánh giá không bị ẩn theo từng mức sao. */
    @Query("select r.rating as rating, count(r) as total from Review r "
            + "where r.product.id = :productId and r.hidden = false group by r.rating")
    List<StarCount> countStars(@Param("productId") Long productId);

    /** Các size của sản phẩm trong từng đơn. */
    @Query("select distinct i.order.id as orderId, i.size as size from RentalOrderItem i "
            + "where i.product.id = :productId and i.order.id in :orderIds")
    List<OrderSize> findSizes(@Param("productId") Long productId, @Param("orderIds") Collection<Long> orderIds);

    List<Review> findByOrderId(Long orderId);

    boolean existsByOrderIdAndProductId(Long orderId, Long productId);

    @Override
    @EntityGraph(attributePaths = {"product", "user", "hiddenBy"})
    Page<Review> findAll(Specification<Review> spec, Pageable pageable);
}
