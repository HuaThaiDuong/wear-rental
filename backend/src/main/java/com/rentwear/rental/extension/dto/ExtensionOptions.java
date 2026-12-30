package com.rentwear.rental.extension.dto;

import java.time.LocalDate;

/**
 * Đơn gia hạn được tới đâu (contract Iter4 5.6). allowed = false: reason là lý do, maxEndDate và limitReason null.
 * allowed = true: chọn được mọi ngày từ currentEndDate + 1 tới maxEndDate, limitReason là vì sao không đi xa hơn.
 */
public record ExtensionOptions(
        boolean allowed,
        String reason,
        LocalDate currentEndDate,
        LocalDate maxEndDate,
        long feePerDay,
        String limitReason) {
}
