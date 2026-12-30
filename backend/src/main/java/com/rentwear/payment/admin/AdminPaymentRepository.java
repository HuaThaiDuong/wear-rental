package com.rentwear.payment.admin;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.rentwear.payment.Payment;

import jakarta.persistence.LockModeType;

/** Truy vấn riêng của Payment List; không sửa PaymentRepository (của Dương). */
interface AdminPaymentRepository extends Repository<Payment, Long>, JpaSpecificationExecutor<Payment> {

    @Override
    @EntityGraph(attributePaths = {"order", "createdBy", "processedBy"})
    Page<Payment> findAll(Specification<Payment> spec, Pageable pageable);

    // Chỉ lấy id: nạp Payment trước khi khóa đơn thì Hibernate giữ lại trạng thái cũ
    @Query("select p.order.id from Payment p where p.id = :id")
    Optional<Long> findOrderId(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findWithLockById(Long id);
}
