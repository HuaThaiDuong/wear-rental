package com.rentwear.rental;

import java.time.Instant;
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

    long countByUserIdAndStatus(Long userId, RentalOrderStatus status);

    /** Với status = CONFIRMED: số đơn trả khi nhận đồ chưa thu tiền của khách (RentalOrder.isAwaitingPickupPayment). */
    long countByUserIdAndStatusAndPayOnPickupTrueAndPaidAtIsNull(Long userId, RentalOrderStatus status);
}
