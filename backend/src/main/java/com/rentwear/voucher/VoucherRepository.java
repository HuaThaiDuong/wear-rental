package com.rentwear.voucher;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface VoucherRepository extends JpaRepository<Voucher, Long>, JpaSpecificationExecutor<Voucher> {

    Optional<Voucher> findByCode(String code);

    boolean existsByCode(String code);

    // Checkout: phải là lần đọc voucher đầu tiên trong transaction, không thì Hibernate giữ dữ liệu cũ
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Voucher> findWithLockByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Voucher> findWithLockById(Long id);

    /** Mã gợi ý ở trang đặt thuê. */
    @Query("select v from Voucher v where v.publicVisible = true and v.active = true "
            + "and v.startDate <= :today and v.endDate >= :today")
    List<Voucher> findSuggested(@Param("today") LocalDate today);
}
