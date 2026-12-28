package com.rentwear.rental;

import java.time.LocalDate;
import java.util.Collection;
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

    /**
     * Id các đơn (tăng dần) đang giữ bộ đồ từ ngày from trở đi. Chỉ lấy id, không nạp entity: đơn phải được nạp lần đầu
     * bằng findWithLockById, nếu không Hibernate giữ lại trạng thái đọc trước khi khóa.
     */
    @Query("select i.order.id from RentalOrderItem i where i.productItem.id = :itemId and i.active = true "
            + "and i.startDate >= :from and i.order.status in :statuses order by i.order.id")
    List<Long> findUpcomingOrderIds(@Param("itemId") Long itemId, @Param("from") LocalDate from,
            @Param("statuses") Collection<RentalOrderStatus> statuses);

    /** Các dòng đang giữ bộ đồ của những đơn đã khóa, ngày nhận gần nhất trước. */
    @Query("select i from RentalOrderItem i where i.productItem.id = :itemId and i.active = true "
            + "and i.startDate >= :from and i.order.id in :orderIds and i.order.status in :statuses order by i.startDate")
    List<RentalOrderItem> findUpcomingLines(@Param("itemId") Long itemId, @Param("from") LocalDate from,
            @Param("orderIds") Collection<Long> orderIds, @Param("statuses") Collection<RentalOrderStatus> statuses);

    // Hai câu dưới cho gia hạn (Iter4 9.4): dòng của đơn khác đang giữ bộ chưa trả của orderId trong những ngày thêm.

    /** Id dòng vướng, theo đơn rồi theo dòng. */
    @Query(value = """
            SELECT r2.id FROM rental_order_items r1
            JOIN rental_order_items r2 ON r2.product_item_id = r1.product_item_id AND r2.active
                 AND r2.order_id <> r1.order_id AND r2.start_date <= :newEnd AND r2.end_date > r1.end_date
            WHERE r1.order_id = :orderId AND r1.active AND r1.returned_at IS NULL
            ORDER BY r2.order_id, r2.id""", nativeQuery = true)
    List<Long> findExtensionBlockingLineIds(@Param("orderId") Long orderId, @Param("newEnd") LocalDate newEnd);

    /** Id đơn vướng, tăng dần, không nạp entity (khóa bằng findWithLockById, xem findUpcomingOrderIds). */
    @Query(value = """
            SELECT DISTINCT r2.order_id FROM rental_order_items r1
            JOIN rental_order_items r2 ON r2.product_item_id = r1.product_item_id AND r2.active
                 AND r2.order_id <> r1.order_id AND r2.start_date <= :newEnd AND r2.end_date > r1.end_date
            WHERE r1.order_id = :orderId AND r1.active AND r1.returned_at IS NULL
            ORDER BY r2.order_id""", nativeQuery = true)
    List<Long> findExtensionBlockingOrderIds(@Param("orderId") Long orderId, @Param("newEnd") LocalDate newEnd);

    List<RentalOrderItem> findByIdInOrderByOrderIdAscIdAsc(Collection<Long> ids);

    /** Lịch giữ kế tiếp của bộ đồ từ ngày from (NextBookingService). */
    Optional<RentalOrderItem> findFirstByProductItemIdAndActiveTrueAndStartDateGreaterThanEqualOrderByStartDateAsc(
            Long itemId, LocalDate from);
}
