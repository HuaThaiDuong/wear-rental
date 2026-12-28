package com.rentwear.payment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @Modifying
    @Query("update Payment p set p.status = com.rentwear.payment.PaymentStatus.EXPIRED "
            + "where p.order.id in :orderIds and p.status = com.rentwear.payment.PaymentStatus.PENDING")
    int expirePendingByOrderIds(@Param("orderIds") List<Long> orderIds);

    /** Payment đang chờ của đơn: dùng lại link VNPay (8.1), hủy link khi đơn bị hủy (3.4). */
    List<Payment> findByOrderIdAndStatus(Long orderId, PaymentStatus status);

    /** Khoản tiền đang chờ của một yêu cầu gia hạn. */
    List<Payment> findByExtensionIdAndStatus(Long extensionId, PaymentStatus status);

    /** Yêu cầu gia hạn hết hạn thì chỉ khoản của nó hết hạn, các khoản khác của đơn giữ nguyên. */
    @Modifying
    @Query("update Payment p set p.status = com.rentwear.payment.PaymentStatus.EXPIRED "
            + "where p.extension.id in :extensionIds and p.status = com.rentwear.payment.PaymentStatus.PENDING")
    int expirePendingByExtensionIds(@Param("extensionIds") List<Long> extensionIds);

    /** Đơn còn khoản quyết toán nào đang chờ không (OrderSettlementService.tryComplete). */
    boolean existsByOrderIdAndStatusAndPurposeIn(Long orderId, PaymentStatus status,
            Collection<PaymentPurpose> purposes);

    /** IPN/return: vnp_TxnRef = provider_order_code (8.4). */
    Optional<Payment> findByProviderOrderCode(Long providerOrderCode);
}
