package com.rentwear.rental.ops.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.ReturnCondition;

/**
 * Kết quả tính một lần trả đồ (contract Iter3 5.3). feesSoFar = phí các lần trả trước + lần này.
 * settlement null khi lần này chưa trả hết bộ. maxDamageFee: lineId → phí hư hỏng tối đa của từng dòng DAMAGED.
 */
public record ReturnPreviewDto(
        LocalDate returnDate,
        List<Line> lines,
        boolean completesOrder,
        Fees feesSoFar,
        SettlementDto settlement,
        Map<Long, Long> maxDamageFee) {

    public record Line(Long lineId, String itemCode, ReturnCondition condition, int lateDays, long lateFee,
            long damageFee, ProductItemStatus itemStatusAfter) {
    }

    public record Fees(long lateFee, long damageFee) {
    }
}
