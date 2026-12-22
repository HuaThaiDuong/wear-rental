package com.rentwear.rental;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface RentalOrderRepository extends JpaRepository<RentalOrder, Long>, JpaSpecificationExecutor<RentalOrder> {

    // Đổi trạng thái đơn (xác nhận, hủy) luôn khóa đơn trước
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RentalOrder> findWithLockById(Long id);

    // Khóa luôn các đơn tìm được tới hết transaction. Đơn đang bị khóa (webhook/nhân viên đang xác nhận)
    // thì bỏ qua (SKIP LOCKED): không chờ, và không chuyển sang EXPIRED một đơn vừa được thanh toán.
    // Native vì JPQL không có SKIP LOCKED; enum truyền bằng name() (native query bind enum thành số).
    @Query(value = """
            SELECT id FROM rental_orders
            WHERE status = :#{#status.name()} AND hold_expires_at < :now
            FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<Long> findIdsByStatusAndHoldExpiresAtBefore(@Param("status") RentalOrderStatus status,
            @Param("now") Instant now);

    @Modifying
    @Query("update RentalOrder o set o.status = com.rentwear.rental.RentalOrderStatus.EXPIRED, o.updatedAt = :now "
            + "where o.id in :ids")
    int expireByIds(@Param("ids") List<Long> ids, @Param("now") Instant now);

    // Ba câu dưới cho job (Iter3 3.7), mỗi lần một lô: khóa như trên, chỉ lấy id > afterId để đơn đã xét ở lô trước
    // mà không đổi thì không bị lấy lại mãi.

    /** Đơn đang thuê đã quá ngày trả, chưa đánh dấu quá hạn. */
    @Query(value = """
            SELECT id FROM rental_orders
            WHERE status = 'PICKED_UP' AND end_date < :today AND overdue_since IS NULL AND id > :afterId
            ORDER BY id LIMIT :limit
            FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<Long> findNewlyOverdueIds(@Param("today") LocalDate today, @Param("afterId") long afterId,
            @Param("limit") int limit);

    /** Đơn trả khi nhận đồ chưa thu tiền: ngày nhận trước startBefore, hoặc đã quá ngày trả. */
    @Query(value = """
            SELECT id FROM rental_orders
            WHERE status = 'CONFIRMED' AND pay_on_pickup AND paid_at IS NULL
              AND (start_date < :startBefore OR end_date < :today) AND id > :afterId
            ORDER BY id LIMIT :limit
            FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<Long> findUnpaidNoShowIds(@Param("startBefore") LocalDate startBefore, @Param("today") LocalDate today,
            @Param("afterId") long afterId, @Param("limit") int limit);

    /** Đơn đã thu tiền, quá ngày trả mà chưa nhận đồ. */
    @Query(value = """
            SELECT id FROM rental_orders
            WHERE status = 'CONFIRMED' AND paid_at IS NOT NULL AND end_date < :today AND id > :afterId
            ORDER BY id LIMIT :limit
            FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<Long> findPaidNoShowIds(@Param("today") LocalDate today, @Param("afterId") long afterId,
            @Param("limit") int limit);

    long countByUserIdAndStatus(Long userId, RentalOrderStatus status);

    /** Với status = CONFIRMED: số đơn trả khi nhận đồ chưa thu tiền của khách (RentalOrder.isAwaitingPickupPayment). */
    long countByUserIdAndStatusAndPayOnPickupTrueAndPaidAtIsNull(Long userId, RentalOrderStatus status);
}
