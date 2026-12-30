package com.rentwear.voucher.dto;

import java.time.LocalDate;

import com.rentwear.voucher.Voucher;

/** Trạng thái hiện ở trang admin (contract Iter4 5.5), xét theo thứ tự khai báo. */
public enum VoucherState {
    PAUSED,
    UPCOMING,
    EXPIRED,
    USED_UP,
    RUNNING;

    /** Thứ tự phải giống CASE trong AdminVoucherService.stateIs. */
    public static VoucherState of(Voucher v, long used, LocalDate today) {
        if (!v.isActive()) {
            return PAUSED;
        }
        if (v.getStartDate().isAfter(today)) {
            return UPCOMING;
        }
        if (v.getEndDate().isBefore(today)) {
            return EXPIRED;
        }
        return v.getUsageLimit() != null && v.getUsageLimit() <= used ? USED_UP : RUNNING;
    }
}
