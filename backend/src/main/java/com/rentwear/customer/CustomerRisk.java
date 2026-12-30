package com.rentwear.customer;

import com.rentwear.customer.dto.CustomerFlags;

/** Mức rủi ro của khách (contract Iter3 3.11). */
public enum CustomerRisk {
    LOW,
    MEDIUM,
    HIGH;

    // Cùng luật với of(), để lọc và phân trang ngay trong SQL. Sửa một bên phải sửa bên kia
    // (ListQueriesIntegrationTest.customers_everyFilterAndSort so hai bên)
    static final String SQL = """
            CASE WHEN no_show_count >= 2 OR damage_count >= 2 OR overdue_now THEN 'HIGH'
                 WHEN no_show_count >= 1 OR damage_count >= 1 OR late_return_count >= 1 THEN 'MEDIUM'
                 ELSE 'LOW' END""";

    public static CustomerRisk of(CustomerFlags f) {
        if (f.noShowCount() >= 2 || f.damageCount() >= 2 || f.overdueNow()) {
            return HIGH;
        }
        return f.noShowCount() >= 1 || f.damageCount() >= 1 || f.lateReturnCount() >= 1 ? MEDIUM : LOW;
    }
}
