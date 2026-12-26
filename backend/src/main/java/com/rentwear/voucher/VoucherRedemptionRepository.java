package com.rentwear.voucher;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VoucherRedemptionRepository extends JpaRepository<VoucherRedemption, Long> {

    /** Lượt đang tính của một mã (released_at IS NULL). Mã chưa ai dùng thì không có dòng. */
    record Usage(Long voucherId, long used, long totalDiscount) {
    }

    @Query("select new com.rentwear.voucher.VoucherRedemptionRepository$Usage(r.voucher.id, count(r), "
            + "sum(r.discountAmount)) from VoucherRedemption r "
            + "where r.voucher.id in :voucherIds and r.releasedAt is null group by r.voucher.id")
    List<Usage> usages(@Param("voucherIds") Collection<Long> voucherIds);

    @Query("select new com.rentwear.voucher.VoucherRedemptionRepository$Usage(r.voucher.id, count(r), "
            + "sum(r.discountAmount)) from VoucherRedemption r "
            + "where r.voucher.id in :voucherIds and r.userId = :userId and r.releasedAt is null group by r.voucher.id")
    List<Usage> usagesOfUser(@Param("voucherIds") Collection<Long> voucherIds, @Param("userId") Long userId);

    /** Mã đã có đơn dùng, kể cả lượt đã trả lại. */
    boolean existsByVoucherId(Long voucherId);

    /** Trả lại lượt của các đơn chưa thu đồng nào mà hết hạn hoặc bị hủy. Đơn không dùng mã thì không có dòng nào. */
    @Modifying
    @Query("update VoucherRedemption r set r.releasedAt = :now where r.orderId in :orderIds and r.releasedAt is null")
    int releaseByOrderIds(@Param("orderIds") Collection<Long> orderIds, @Param("now") Instant now);

    /** Tiền về trễ, đơn EXPIRED được bật lại: lượt cũng bật lại, kể cả khi mã đã hết lượt. */
    @Modifying
    @Query("update VoucherRedemption r set r.releasedAt = null where r.orderId = :orderId")
    int restoreByOrderId(@Param("orderId") Long orderId);
}
