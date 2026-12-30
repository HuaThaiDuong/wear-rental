package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** Tiền VNPay về trùng, hoặc về sau khi đơn đã hết giờ giữ đồ. 1 bộ, 2 ngày: 2 × 100.000 + cọc 300.000 = 500.000. */
class VnPayIntegrationTest extends PostgresIntegrationTest {
    private static final Duration PAST_HOLD = Duration.ofMinutes(16); // CHECKOUT_HOLD_MINUTES = 15

    @RepeatedTest(10)
    void sameIpnTwiceTogether_confirmedOnce_noRefund() throws Exception {
        Long product = product(100_000, 300_000);
        item(product);
        Account customer = customer();
        LocalDate start = today().plusDays(5);
        long order = placeOrder(customer, product, start, start.plusDays(1), 1);
        Map<String, String> callback = paidCallback(paymentLink(customer, order));

        List<String> codes = together(() -> ipn(callback), () -> ipn(callback));

        assertThat(codes).containsExactlyInAnyOrder("00", "02"); // 02: đơn đã được xác nhận trước đó
        assertThat(status(order)).isEqualTo("CONFIRMED");
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PAID 500000");
        assertThat(count("order_events WHERE order_id = ? AND type = 'PAID'", order)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT rent_count FROM products WHERE id = ?", Integer.class, product))
                .isEqualTo(1);
    }

    @Test
    void paidAfterHoldExpired_itemTaken_cancelledWithFullRefundPending() throws Exception {
        Account late = customer();
        long order = expiredOrder(late);
        Map<String, String> callback = paidCallback(link);
        Account faster = customer();
        long taken = placeOrder(faster, product, start, start.plusDays(1), 1);
        assertThat(status(order)).isEqualTo("EXPIRED");

        assertThat(ipn(callback)).isEqualTo("00");

        assertThat(order(order)).containsEntry("status", "CANCELLED").containsEntry("cancelled_by", "SYSTEM")
                .containsEntry("refund_amount", 500_000L).containsEntry("cancel_fee", 0L);
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PAID 500000", "REFUND CANCEL_REFUND PENDING 500000");
        assertThat(status(taken)).isEqualTo("PENDING_PAYMENT");
        assertThat(activeOrders()).containsExactly(taken);
    }

    @Test
    void paidAfterHoldExpired_itemStillFree_confirmedAgain() throws Exception {
        Account late = customer();
        long order = expiredOrder(late);
        // Mở lại đơn: app tự chuyển đơn quá giờ sang EXPIRED và nhả lịch
        assertThat(get("/api/me/orders/" + order, late).expect(200).body().path("status").asString())
                .isEqualTo("EXPIRED");
        assertThat(activeOrders()).isEmpty();

        assertThat(ipn(paidCallback(link))).isEqualTo("00");

        assertThat(status(order)).isEqualTo("CONFIRMED");
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PAID 500000");
        assertThat(activeOrders()).containsExactly(order);
    }

    // ---------- Đơn đã có link thanh toán, vừa quá giờ giữ đồ ----------

    private Long product;
    private Long item;
    private LocalDate start;
    private String link;

    private long expiredOrder(Account customer) throws Exception {
        product = product(100_000, 300_000);
        item = item(product);
        start = today().plusDays(5);
        long order = placeOrder(customer, product, start, start.plusDays(1), 1);
        link = paymentLink(customer, order);
        clock.travel(PAST_HOLD);
        return order;
    }

    private List<Long> activeOrders() {
        return jdbc.queryForList("SELECT order_id FROM rental_order_items WHERE product_item_id = ? AND active",
                Long.class, item);
    }
}
