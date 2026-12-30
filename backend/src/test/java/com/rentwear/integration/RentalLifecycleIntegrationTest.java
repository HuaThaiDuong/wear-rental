package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Cả vòng đời một đơn qua API: đặt → trả VNPay → giao → trả trễ 2–3 ngày, có đồ hư → quyết toán. Số tiền tính tay theo
 * chính sách trong migration: phí trễ 50% giá ngày mỗi ngày, làm tròn xuống nghìn.
 */
class RentalLifecycleIntegrationTest extends PostgresIntegrationTest {

    @Test
    void lateReturnWithDamage_feesBelowDeposit_refundsTheRest() throws Exception {
        // 2 bộ × 3 ngày × 150.000 = 900.000 tiền thuê; cọc 2 × 500.000 = 1.000.000; khách trả trước 1.900.000
        Long product = product(150_000, 500_000);
        Long goodItem = item(product);
        Long damagedItem = item(product);
        Account customer = customer();
        Account staff = staff();
        LocalDate start = today().plusDays(1);
        LocalDate end = start.plusDays(2);
        long order = placePaidOrder(customer, product, start, end, 2);
        assertThat(status(order)).isEqualTo("CONFIRMED");
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PAID 1900000");

        clock.travel(Duration.ofDays(1));
        pickUp(staff, order);
        assertThat(status(order)).isEqualTo("PICKED_UP");
        assertThat(itemStatuses(goodItem, damagedItem)).containsExactly("RENTED", "RENTED");

        // Trễ 2 ngày: 150.000 × 50% × 2 = 150.000 mỗi bộ, 2 bộ = 300.000. Một bộ hư: 320.000
        clock.travel(Duration.ofDays(4));
        post("/api/staff/orders/" + order + "/return", staff, Map.of("items", List.of(
                Map.of("lineId", line(order, goodItem), "condition", "GOOD"),
                Map.of("lineId", line(order, damagedItem), "condition", "DAMAGED", "damageFee", 320_000))))
                .expect(200);

        // Hoàn cọc: 1.000.000 − 300.000 − 320.000 = 380.000
        assertThat(order(order)).containsEntry("status", "RETURNED").containsEntry("late_fee", 300_000L)
                .containsEntry("damage_fee", 320_000L).containsEntry("deposit_refund", 380_000L)
                .containsEntry("extra_charge", 0L);
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PAID 1900000",
                "REFUND DEPOSIT_REFUND PENDING 380000");
        assertThat(itemStatuses(goodItem, damagedItem)).containsExactly("CLEANING", "REPAIR");
        assertThat(count("rental_order_items WHERE order_id = ? AND active", order)).isZero();

        // Admin chuyển khoản hoàn cọc xong thì đơn hoàn tất
        Long refund = jdbc.queryForObject("SELECT id FROM payments WHERE order_id = ? AND type = 'REFUND'",
                Long.class, order);
        post("/api/admin/payments/" + refund + "/process", admin(), Map.of("method", "BANK_TRANSFER")).expect(200);
        assertThat(status(order)).isEqualTo("COMPLETED");
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PAID 1900000", "REFUND DEPOSIT_REFUND PAID 380000");
    }

    @Test
    void lateReturnWithDamage_feesAboveDeposit_chargesTheDifference() throws Exception {
        // 1 bộ × 2 ngày × 333.000 = 666.000 tiền thuê; cọc 600.000; khách trả trước 1.266.000
        Long product = product(333_000, 600_000);
        Long item = item(product);
        Account staff = staff();
        LocalDate start = today().plusDays(1);
        long order = placePaidOrder(customer(), product, start, start.plusDays(1), 1);
        clock.travel(Duration.ofDays(1));
        pickUp(staff, order);

        // Trễ 3 ngày: 333.000 × 50% × 3 = 499.500, làm tròn xuống 499.000. Hư 500.000. Tổng phí 999.000
        clock.travel(Duration.ofDays(4));
        post("/api/staff/orders/" + order + "/return", staff, Map.of(
                "items", List.of(Map.of("lineId", line(order, item), "condition", "DAMAGED", "damageFee", 500_000)),
                "settleNow", Map.of("method", "CASH"))).expect(200);

        // Thu thêm: 999.000 − 600.000 = 399.000, thu tiền mặt ngay nên đơn hoàn tất luôn
        assertThat(order(order)).containsEntry("status", "COMPLETED").containsEntry("late_fee", 499_000L)
                .containsEntry("damage_fee", 500_000L).containsEntry("deposit_refund", 0L)
                .containsEntry("extra_charge", 399_000L);
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PAID 1266000", "CHARGE EXTRA_FEE PAID 399000");
    }

    private Long line(long order, Long item) {
        return jdbc.queryForObject("SELECT id FROM rental_order_items WHERE order_id = ? AND product_item_id = ?",
                Long.class, order, item);
    }

    private List<String> itemStatuses(Long... items) {
        return List.of(items).stream().map(id -> jdbc.queryForObject("SELECT status FROM product_items WHERE id = ?",
                String.class, id)).toList();
    }
}
