package com.rentwear.dashboard.dto;

/** Doanh thu (contract Iter3 3.12): không gồm tiền cọc, nên khác dòng tiền. */
public record RevenueDto(long rental, long lateFees, long damageFees, long cancelFees, long total) {
}
