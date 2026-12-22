package com.rentwear.rental;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RentalOrderItemRepository extends JpaRepository<RentalOrderItem, Long> {

    // Nhả lịch các bộ đồ của đơn (hết hạn, hủy)
    @Modifying
    @Query("update RentalOrderItem i set i.active = false where i.order.id in :orderIds")
    int deactivateByOrderIds(@Param("orderIds") List<Long> orderIds);

    /** Lịch giữ kế tiếp của bộ đồ từ ngày from (NextBookingService). */
    Optional<RentalOrderItem> findFirstByProductItemIdAndActiveTrueAndStartDateGreaterThanEqualOrderByStartDateAsc(
            Long itemId, LocalDate from);
}
