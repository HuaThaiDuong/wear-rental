package com.rentwear.occasion;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OccasionRepository extends JpaRepository<Occasion, Long> {

    List<Occasion> findAllByOrderBySortOrderAscIdAsc();

    Optional<Occasion> findBySlug(String slug);

    boolean existsBySlug(String slug);

    // [occasionId, số sản phẩm] cho mọi dịp đang gắn với sản phẩm, một truy vấn cho cả danh sách admin
    @Query("select o.id, count(p) from Product p join p.occasions o group by o.id")
    List<Object[]> countProductsByOccasion();
}
