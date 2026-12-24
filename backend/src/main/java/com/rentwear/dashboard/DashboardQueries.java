package com.rentwear.dashboard;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Component;

import com.rentwear.config.TimeConfig;
import com.rentwear.dashboard.dto.CashFlowDay;
import com.rentwear.dashboard.dto.RevenueDto;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.RentalOrderStatus;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;

/** Số liệu Admin Dashboard bằng SQL tổng hợp (định nghĩa: contract Iter3 3.12). from, to là ngày VN, tính cả hai đầu. */
@Component
@RequiredArgsConstructor
class DashboardQueries {
    private final EntityManager em;

    record OrderCount(RentalOrderStatus status, OrderChannel channel, long total) {
    }

    record ProductCount(Long productId, String name, long itemsRented, long rentalRevenue) {
    }

    record Totals(long pickedUpOrders, double avgRentalDays, long noShowOrders, long newCustomers,
            long bookedItemDays, long usableItems) {
    }

    RevenueDto revenue(LocalDate from, LocalDate to) {
        Tuple t = one(between("""
                SELECT (SELECT coalesce(sum(rental_fee - discount_amount), 0) FROM rental_orders
                        WHERE picked_up_at >= :start AND picked_up_at < :end) AS rental,
                       (SELECT coalesce(sum(late_fee), 0) FROM rental_order_items
                        WHERE returned_at >= :start AND returned_at < :end) AS late,
                       (SELECT coalesce(sum(damage_fee), 0) FROM rental_order_items
                        WHERE returned_at >= :start AND returned_at < :end) AS damage,
                       (SELECT coalesce(sum(cancel_fee), 0) FROM rental_orders
                        WHERE cancelled_at >= :start AND cancelled_at < :end) AS cancel""", from, to));
        long rental = number(t, "rental");
        long late = number(t, "late");
        long damage = number(t, "damage");
        long cancel = number(t, "cancel");
        return new RevenueDto(rental, late, damage, cancel, rental + late + damage + cancel);
    }

    /** Đủ mọi ngày của khoảng, ngày không có giao dịch là 0. */
    List<CashFlowDay> cashFlow(LocalDate from, LocalDate to) {
        return rows(between("""
                SELECT d.day, coalesce(p.money_in, 0) AS money_in, coalesce(p.money_out, 0) AS money_out
                FROM (SELECT CAST(:from AS date) + n AS day
                      FROM generate_series(0, CAST(:to AS date) - CAST(:from AS date)) n) d
                LEFT JOIN (SELECT CAST(paid_at AT TIME ZONE 'Asia/Ho_Chi_Minh' AS date) AS day,
                                  sum(amount) FILTER (WHERE type = 'CHARGE') AS money_in,
                                  sum(amount) FILTER (WHERE type = 'REFUND') AS money_out
                           FROM payments WHERE status = 'PAID' AND paid_at >= :start AND paid_at < :end
                           GROUP BY 1) p ON p.day = d.day
                ORDER BY d.day""", from, to).setParameter("from", from).setParameter("to", to)).stream()
                .map(t -> new CashFlowDay(t.get("day", LocalDate.class), number(t, "money_in"),
                        number(t, "money_out")))
                .toList();
    }

    /** Đơn tạo trong khoảng. */
    List<OrderCount> orderCounts(LocalDate from, LocalDate to) {
        return rows(between("""
                SELECT status, channel, count(*) AS total FROM rental_orders
                WHERE created_at >= :start AND created_at < :end GROUP BY status, channel""", from, to)).stream()
                .map(t -> new OrderCount(RentalOrderStatus.valueOf(t.get("status", String.class)),
                        OrderChannel.valueOf(t.get("channel", String.class)), number(t, "total")))
                .toList();
    }

    /**
     * 5 sản phẩm có nhiều bộ được giao nhất trong khoảng; bằng nhau thì tiền thuê nhiều hơn trước. Giảm giá của đơn chia
     * cho từng dòng theo tỷ lệ tiền thuê (chia nguyên, có thể lệch vài đồng so với revenue).
     */
    List<ProductCount> topProducts(LocalDate from, LocalDate to) {
        return rows(between("""
                SELECT p.id, p.name, count(*) AS items,
                       sum(i.rental_fee - o.discount_amount * i.rental_fee / o.rental_fee) AS revenue
                FROM rental_order_items i JOIN rental_orders o ON o.id = i.order_id
                     JOIN products p ON p.id = i.product_id
                WHERE o.picked_up_at >= :start AND o.picked_up_at < :end
                GROUP BY p.id, p.name ORDER BY items DESC, revenue DESC, p.id LIMIT 5""", from, to)).stream()
                .map(t -> new ProductCount(number(t, "id"), t.get("name", String.class), number(t, "items"),
                        number(t, "revenue")))
                .toList();
    }

    Totals totals(LocalDate from, LocalDate to) {
        Tuple t = one(between("""
                SELECT o.picked_up, o.avg_days,
                       (SELECT count(DISTINCT order_id) FROM order_events
                        WHERE type = 'NO_SHOW' AND created_at >= :start AND created_at < :end) AS no_show,
                       (SELECT count(*) FROM users
                        WHERE role = 'CUSTOMER' AND created_at >= :start AND created_at < :end) AS new_customers,
                       (SELECT coalesce(sum(LEAST(i.end_date, CAST(:to AS date))
                                            - GREATEST(i.start_date, CAST(:from AS date)) + 1), 0)
                        FROM rental_order_items i JOIN rental_orders r ON r.id = i.order_id
                        WHERE r.status IN ('CONFIRMED', 'PICKED_UP', 'RETURNED', 'COMPLETED')
                          AND i.start_date <= :to AND i.end_date >= :from) AS booked,
                       (SELECT count(*) FROM product_items WHERE status <> 'RETIRED') AS usable
                FROM (SELECT count(*) AS picked_up, coalesce(avg(rental_days), 0) AS avg_days FROM rental_orders
                      WHERE picked_up_at >= :start AND picked_up_at < :end) o""", from, to)
                .setParameter("from", from).setParameter("to", to));
        return new Totals(number(t, "picked_up"), ((Number) t.get("avg_days")).doubleValue(), number(t, "no_show"),
                number(t, "new_customers"), number(t, "booked"), number(t, "usable"));
    }

    private Query between(String sql, LocalDate from, LocalDate to) {
        return em.createNativeQuery(sql, Tuple.class)
                .setParameter("start", from.atStartOfDay(TimeConfig.VIETNAM).toInstant())
                .setParameter("end", to.plusDays(1).atStartOfDay(TimeConfig.VIETNAM).toInstant());
    }

    private static Tuple one(Query query) {
        return (Tuple) query.getSingleResult();
    }

    @SuppressWarnings("unchecked")
    private static List<Tuple> rows(Query query) {
        return query.getResultList();
    }

    // sum() của Postgres trả BigDecimal, count() trả Long
    private static long number(Tuple t, String alias) {
        return ((Number) t.get(alias)).longValue();
    }
}
