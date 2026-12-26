package com.rentwear.voucher.dto;

import java.time.Instant;
import java.time.LocalDate;

import com.rentwear.voucher.Voucher;
import com.rentwear.voucher.VoucherType;

/** Một mã ở trang admin (contract Iter4 5.5). usedCount, totalDiscount không tính lượt đã trả lại. */
public record VoucherRow(Long id, String code, String name, VoucherType type, long value, Long maxDiscount,
        long minRentalFee, Integer usageLimit, int perUserLimit, LocalDate startDate, LocalDate endDate,
        boolean isPublic, boolean active, VoucherState state, long usedCount, long totalDiscount, Instant createdAt) {

    public static VoucherRow of(Voucher v, long used, long totalDiscount, LocalDate today) {
        return new VoucherRow(v.getId(), v.getCode(), v.getName(), v.getType(), v.getValue(), v.getMaxDiscount(),
                v.getMinRentalFee(), v.getUsageLimit(), v.getPerUserLimit(), v.getStartDate(), v.getEndDate(),
                v.isPublicVisible(), v.isActive(), VoucherState.of(v, used, today), used, totalDiscount,
                v.getCreatedAt());
    }
}
