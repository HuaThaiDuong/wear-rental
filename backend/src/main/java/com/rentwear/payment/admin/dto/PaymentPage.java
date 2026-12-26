package com.rentwear.payment.admin.dto;

import java.util.List;

import com.rentwear.common.PageResponse;

/** PageResponse thêm summary. */
public record PaymentPage(List<PaymentListRow> items, int page, int limit, long totalItems, int totalPages,
        PaymentSummary summary) {

    public static PaymentPage of(PageResponse<PaymentListRow> p, PaymentSummary summary) {
        return new PaymentPage(p.items(), p.page(), p.limit(), p.totalItems(), p.totalPages(), summary);
    }
}
