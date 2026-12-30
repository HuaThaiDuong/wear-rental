package com.rentwear.rental.extension;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderExtensionRepository extends JpaRepository<OrderExtension, Long> {

    /** Mọi lần gia hạn của đơn, cũ trước. */
    List<OrderExtension> findByOrderIdOrderByCreatedAtAscIdAsc(Long orderId);

    List<OrderExtension> findByOrderIdAndStatus(Long orderId, ExtensionStatus status);

    /**
     * Yêu cầu quá giờ trả tiền, khóa luôn đơn của chúng. Đơn đang bị khóa (VNPay đang báo tiền về) thì bỏ qua, như
     * RentalOrderRepository.findIdsByStatusAndHoldExpiresAtBefore.
     */
    @Query(value = """
            SELECT e.id FROM order_extensions e JOIN rental_orders o ON o.id = e.order_id
            WHERE e.status = 'PENDING' AND e.expires_at < :now
            FOR UPDATE OF o SKIP LOCKED""", nativeQuery = true)
    List<Long> findOverdueIds(@Param("now") Instant now);

    // Xét lại PENDING: yêu cầu có thể vừa được áp dụng giữa lúc đọc và lúc khóa được đơn
    @Modifying
    @Query("update OrderExtension e set e.status = com.rentwear.rental.extension.ExtensionStatus.EXPIRED "
            + "where e.id in :ids and e.status = com.rentwear.rental.extension.ExtensionStatus.PENDING")
    int expireByIds(@Param("ids") Collection<Long> ids);
}
