package com.rentwear.inventory;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.rentwear.product.ProductItem;
import com.rentwear.rental.RentalOrderItem;

public interface InventoryItemRepository extends Repository<ProductItem, Long>, JpaSpecificationExecutor<ProductItem> {

    @Override
    @EntityGraph(attributePaths = "product")
    Page<ProductItem> findAll(Specification<ProductItem> spec, Pageable pageable);

    /** Các dòng đang giữ lịch từ hôm nay trở đi của nhiều bộ, gần nhất trước. */
    @Query("select r from RentalOrderItem r join fetch r.order "
            + "where r.productItem.id in :itemIds and r.active = true and r.endDate >= :today order by r.startDate")
    List<RentalOrderItem> findUpcoming(@Param("itemIds") Collection<Long> itemIds, @Param("today") LocalDate today);
}
