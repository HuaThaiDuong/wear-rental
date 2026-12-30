package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Date;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** Khách tự gia hạn, trả qua VNPay. Đơn thuê 2 ngày, 100.000/ngày, cọc 300.000, khách đang giữ đồ. */
class ExtensionIntegrationTest extends PostgresIntegrationTest {
    private Long product;
    private Long rentedItem;
    private Account customer;
    private LocalDate end;

    @BeforeEach
    void setUp() {
        product = product(100_000, 300_000);
        rentedItem = item(product);
        customer = customer();
        end = today().plusDays(2);
    }

    @Test
    void laterOrderOnSameItem_spareItemExists_laterOrderMoves() throws Exception {
        long order = placePaidOrder(customer, product, today().plusDays(1), end, 1);
        long later = placePaidOrder(customer(), product, end.plusDays(1), end.plusDays(2), 1);
        assertThat(itemOf(later)).isEqualTo(rentedItem);
        Long spare = item(product);
        startRental(order);

        assertThat(ipn(paidCallback(requestExtension(order, end.plusDays(1))))).isEqualTo("00");

        // Thêm 1 ngày: 500.000 + 100.000
        assertThat(order(order)).containsEntry("end_date", Date.valueOf(end.plusDays(1)))
                .containsEntry("rental_days", 3).containsEntry("total_amount", 600_000L);
        assertThat(itemOf(order)).isEqualTo(rentedItem);
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PAID 500000", "CHARGE EXTENSION PAID 100000");
        assertThat(itemOf(later)).isEqualTo(spare);
        assertThat(order(later)).containsEntry("status", "CONFIRMED")
                .containsEntry("start_date", Date.valueOf(end.plusDays(1)));
        assertThat(count("order_events WHERE order_id = ? AND type = 'ITEM_SWAPPED'", later)).isEqualTo(1);
    }

    @Test
    void laterOrderOnSameItem_noSpareItem_nothingChangesAndMoneyIsRefunded() throws Exception {
        long order = placePaidOrder(customer, product, today().plusDays(1), end, 1);
        startRental(order);
        // Lúc tạo yêu cầu đồ còn trống; khách khác đặt mất trước khi tiền về
        String link = requestExtension(order, end.plusDays(1));
        long later = placePaidOrder(customer(), product, end.plusDays(1), end.plusDays(2), 1);

        assertThat(ipn(paidCallback(link))).isEqualTo("00");

        assertThat(order(order)).containsEntry("status", "PICKED_UP").containsEntry("end_date", Date.valueOf(end))
                .containsEntry("rental_days", 2).containsEntry("total_amount", 500_000L);
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PAID 500000", "CHARGE EXTENSION PAID 100000",
                "REFUND OVERPAY_REFUND PENDING 100000");
        assertThat(extensionStatus(order)).isEqualTo("FAILED");
        assertThat(itemOf(later)).isEqualTo(rentedItem);
        assertThat(status(later)).isEqualTo("CONFIRMED");
    }

    @RepeatedTest(10)
    void sameIpnTwiceTogether_endDateMovesOnce() throws Exception {
        long order = placePaidOrder(customer, product, today().plusDays(1), end, 1);
        startRental(order);
        Map<String, String> callback = paidCallback(requestExtension(order, end.plusDays(3)));

        List<String> codes = together(() -> ipn(callback), () -> ipn(callback));

        assertThat(codes).containsExactlyInAnyOrder("00", "02");
        // Thêm 3 ngày: 500.000 + 300.000
        assertThat(order(order)).containsEntry("end_date", Date.valueOf(end.plusDays(3)))
                .containsEntry("rental_days", 5).containsEntry("total_amount", 800_000L);
        assertThat(payments(order)).containsExactly("CHARGE RENTAL PAID 500000", "CHARGE EXTENSION PAID 300000");
        assertThat(extensionStatus(order)).isEqualTo("APPLIED");
        assertThat(count("order_events WHERE order_id = ? AND type = 'EXTENDED'", order)).isEqualTo(1);
    }

    /** Sang ngày nhận, giao đồ cho khách. */
    private void startRental(long order) throws Exception {
        clock.travel(Duration.ofDays(1));
        pickUp(staff(), order);
    }

    /** Trả link VNPay của yêu cầu gia hạn. */
    private String requestExtension(long order, LocalDate newEnd) throws Exception {
        return post("/api/me/orders/" + order + "/extensions", customer, Map.of("newEndDate", newEnd)).expect(201)
                .body().path("payment").path("checkoutUrl").asString();
    }

    private Long itemOf(long order) {
        return jdbc.queryForObject("SELECT product_item_id FROM rental_order_items WHERE order_id = ?", Long.class,
                order);
    }

    private String extensionStatus(long order) {
        return jdbc.queryForObject("SELECT status FROM order_extensions WHERE order_id = ?", String.class, order);
    }
}
