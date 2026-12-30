package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Một bộ đồ không bao giờ được giữ cho hai đơn trùng ngày, kể cả khi hai khách bấm đặt đúng cùng lúc. */
class DoubleBookingIntegrationTest extends PostgresIntegrationTest {

    @RepeatedTest(20)
    void lastItem_twoCustomersCheckOutTogether_oneOrder_loserGets409() throws Exception {
        List<Reply> replies = twoCustomersCheckOutTheLastItem();

        assertThat(replies).extracting(Reply::status).containsExactlyInAnyOrder(201, 409);
        assertThat(replies).filteredOn(r -> r.status() == 409).extracting(Reply::code)
                .containsExactly("ITEMS_UNAVAILABLE");
        assertThat(count("rental_order_items WHERE product_item_id = ? AND active", item)).isEqualTo(1);
        assertThat(count("rental_orders WHERE user_id IN (?, ?)", first.id(), second.id())).isEqualTo(1);
        // Khách không đặt được vẫn còn món trong giỏ
        assertThat(count("cart_items WHERE user_id IN (?, ?)", first.id(), second.id())).isEqualTo(1);
    }

    private Long item;
    private Account first;
    private Account second;

    private List<Reply> twoCustomersCheckOutTheLastItem() throws Exception {
        Long product = product(100_000, 200_000);
        item = item(product);
        LocalDate start = today().plusDays(5);
        LocalDate end = start.plusDays(2);
        first = customer();
        second = customer();
        long firstCart = addToCart(first, product, start, end, 1);
        long secondCart = addToCart(second, product, start, end, 1);
        return together(() -> checkout(first, firstCart, null), () -> checkout(second, secondCart, null));
    }

    @Test
    void overlappingRowsInsertedDirectly_blockedByExclusionConstraint() {
        Long item = item(product(100_000, 200_000));
        LocalDate start = today().plusDays(5);
        LocalDate end = start.plusDays(2);
        long order = insertOrder(customer().id(), "ONLINE", "CONFIRMED", clock.instant(), start, end, 300_000, 200_000);
        insertLine(order, item, start, end, 1, true);

        // Chung đúng một ngày cũng là trùng: khách này trả và khách kia nhận trong cùng ngày
        for (LocalDate[] range : new LocalDate[][] {{start, end}, {end, end.plusDays(3)},
                {start.minusDays(3), start}, {start.plusDays(1), start.plusDays(1)}}) {
            assertThatThrownBy(() -> insertLine(order, item, range[0], range[1], 1, true))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ex_rental_item_no_overlap");
        }

        assertThatCode(() -> {
            insertLine(order, item, end.plusDays(1), end.plusDays(2), 1, true);
            insertLine(order, item, start, end, 1, false);
        }).as("ngày liền sau và dòng đã nhả lịch thì được").doesNotThrowAnyException();
    }
}
