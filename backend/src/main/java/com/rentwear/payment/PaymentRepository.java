package com.rentwear.payment;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @Modifying
    @Query("update Payment p set p.status = com.rentwear.payment.PaymentStatus.EXPIRED "
            + "where p.order.id in :orderIds and p.status = com.rentwear.payment.PaymentStatus.PENDING")
    int expirePendingByOrderIds(@Param("orderIds") List<Long> orderIds);
}
