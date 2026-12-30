package com.rentwear.customer.dto;

/** Các chỉ số tính mức rủi ro (contract Iter3 3.11). */
public record CustomerFlags(int noShowCount, int lateReturnCount, int damageCount, boolean overdueNow) {
}
