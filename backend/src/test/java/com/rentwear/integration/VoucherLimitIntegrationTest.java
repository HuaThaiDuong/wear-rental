package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.RepeatedTest;

class VoucherLimitIntegrationTest extends PostgresIntegrationTest {

    @RepeatedTest(10)
    void lastUse_twoCustomersTogether_onlyOneGetsTheDiscount() throws Exception {
        String code = "LUOTCUOI" + next();
        Long voucher = jdbc.queryForObject("INSERT INTO vouchers (code, name, type, value, usage_limit, start_date, "
                + "end_date) VALUES (?, 'Giảm 50.000đ', 'FIXED', 50000, 1, ?, ?) RETURNING id", Long.class, code,
                today().minusDays(1), today().plusDays(30));
        // Hai bộ khác nhau: chỉ tranh nhau mã, không tranh đồ
        Long product = product(100_000, 300_000);
        item(product);
        item(product);
        LocalDate start = today().plusDays(5);
        Account first = customer();
        Account second = customer();
        long firstCart = addToCart(first, product, start, start.plusDays(1), 1);
        long secondCart = addToCart(second, product, start.plusDays(10), start.plusDays(11), 1);

        List<Reply> replies = together(() -> checkout(first, firstCart, code),
                () -> checkout(second, secondCart, code));

        assertThat(replies).extracting(Reply::status).containsExactlyInAnyOrder(201, 409);
        assertThat(replies).filteredOn(r -> r.status() == 409).extracting(Reply::code)
                .containsExactly("VOUCHER_NOT_APPLICABLE");
        // 2 × 100.000 − 50.000 + cọc 300.000
        assertThat(replies).filteredOn(r -> r.status() == 201)
                .extracting(r -> r.body().path("totalAmount").asLong()).containsExactly(450_000L);
        assertThat(count("voucher_redemptions WHERE voucher_id = ?", voucher)).isEqualTo(1);
        assertThat(count("rental_orders WHERE voucher_code = ?", code)).isEqualTo(1);
    }
}
