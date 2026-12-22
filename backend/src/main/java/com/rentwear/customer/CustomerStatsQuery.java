package com.rentwear.customer;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.rentwear.common.ApiException;
import com.rentwear.customer.dto.CustomerFlags;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;

/** Thống kê khách bằng một câu SQL gom theo user (contract Iter3 3.11). Chỉ tài khoản role CUSTOMER. */
@Component
@RequiredArgsConstructor
class CustomerStatsQuery {

    // %s: điều kiện chọn khách. Lọc khách trước (c) rồi mới gom đơn, nên xem một khách không quét mọi đơn
    private static final String STATS = """
            WITH c AS (
                SELECT u.id, u.created_at FROM users u WHERE u.role = 'CUSTOMER'%s
            ), o AS (
                SELECT user_id,
                       count(*) FILTER (WHERE status <> 'EXPIRED') AS order_count,
                       count(*) FILTER (WHERE status IN ('CONFIRMED', 'PICKED_UP')) AS active_count,
                       count(*) FILTER (WHERE status = 'COMPLETED') AS completed_count,
                       count(*) FILTER (WHERE status = 'CANCELLED') AS cancelled_count,
                       max(created_at) FILTER (WHERE status <> 'EXPIRED') AS last_order_at,
                       bool_or(status = 'PICKED_UP' AND end_date < :today) AS overdue_now
                FROM rental_orders WHERE user_id IN (SELECT id FROM c) GROUP BY user_id
            ), p AS (
                SELECT o.user_id, sum(CASE p.type WHEN 'CHARGE' THEN p.amount ELSE -p.amount END) AS total_spent
                FROM payments p JOIN rental_orders o ON o.id = p.order_id
                WHERE p.status = 'PAID' AND o.user_id IN (SELECT id FROM c) GROUP BY o.user_id
            ), i AS (
                SELECT o.user_id,
                       count(DISTINCT i.order_id) FILTER (WHERE i.late_days > 0) AS late_return_count,
                       count(*) FILTER (WHERE i.return_condition IN ('DAMAGED', 'LOST')) AS damage_count,
                       sum(i.late_fee) AS total_late_fee, sum(i.damage_fee) AS total_damage_fee
                FROM rental_order_items i JOIN rental_orders o ON o.id = i.order_id
                WHERE o.user_id IN (SELECT id FROM c) GROUP BY o.user_id
            ), e AS (
                SELECT o.user_id, count(DISTINCT e.order_id) AS no_show_count
                FROM order_events e JOIN rental_orders o ON o.id = e.order_id
                WHERE e.type = 'NO_SHOW' AND o.user_id IN (SELECT id FROM c) GROUP BY o.user_id
            ), s AS (
                SELECT c.id, c.created_at, o.last_order_at,
                       coalesce(o.order_count, 0) AS order_count, coalesce(o.active_count, 0) AS active_count,
                       coalesce(o.completed_count, 0) AS completed_count,
                       coalesce(o.cancelled_count, 0) AS cancelled_count,
                       coalesce(o.overdue_now, false) AS overdue_now, coalesce(p.total_spent, 0) AS total_spent,
                       coalesce(i.late_return_count, 0) AS late_return_count,
                       coalesce(i.damage_count, 0) AS damage_count,
                       coalesce(i.total_late_fee, 0) AS total_late_fee,
                       coalesce(i.total_damage_fee, 0) AS total_damage_fee,
                       coalesce(e.no_show_count, 0) AS no_show_count
                FROM c LEFT JOIN o ON o.user_id = c.id LEFT JOIN p ON p.user_id = c.id
                       LEFT JOIN i ON i.user_id = c.id LEFT JOIN e ON e.user_id = c.id
            )
            """;
    private static final String MATCHES = """
             AND (unaccent(lower(u.full_name)) LIKE unaccent(lower(:q)) ESCAPE '\\'
                  OR u.email LIKE lower(:q) ESCAPE '\\' OR u.phone LIKE :phone ESCAPE '\\')""";

    private final EntityManager em;

    record Stats(Long userId, long orderCount, long activeCount, long completedCount, long cancelledCount,
            long totalSpent, Instant lastOrderAt, long totalLateFee, long totalDamageFee, CustomerFlags flags) {
    }

    Optional<Stats> findOne(Long userId, LocalDate today) {
        return rows(tuples(STATS.formatted(" AND u.id = :id") + "SELECT * FROM s",
                Map.of("id", userId, "today", today))).stream().findFirst();
    }

    /** q: tên (không dấu), email hoặc SĐT chứa q. */
    Page<Stats> search(String q, List<CustomerRisk> risks, String sort, LocalDate today, PageRequest page) {
        String orderBy = switch (sort) {
            case "recent" -> "last_order_at DESC NULLS LAST";
            case "orders" -> "order_count DESC";
            case "spent" -> "total_spent DESC";
            case "newest" -> "created_at DESC";
            default -> throw ApiException.badRequest("sort phải là recent, orders, spent hoặc newest");
        };
        Map<String, Object> params = new HashMap<>(Map.of("today", today));
        String matches = "";
        if (q != null && !q.isBlank()) {
            String pattern = "%" + q.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            String digits = q.replaceAll("[\\s.]", "");
            matches = MATCHES;
            params.put("q", pattern);
            params.put("phone", digits.matches("\\d+") ? "%" + digits + "%" : pattern);
        }
        String where = "";
        if (risks != null && !risks.isEmpty()) {
            where = " WHERE " + CustomerRisk.SQL + " IN (:risks)";
            params.put("risks", risks.stream().map(Enum::name).toList());
        }
        String stats = STATS.formatted(matches);
        long total = number((Tuple) tuples(stats + "SELECT count(*) AS total FROM s" + where, params)
                .getSingleResult(), "total");
        List<Stats> items = rows(tuples(stats + "SELECT * FROM s" + where + " ORDER BY " + orderBy + ", id DESC",
                params).setFirstResult((int) page.getOffset()).setMaxResults(page.getPageSize()));
        return new PageImpl<>(items, page, total);
    }

    private Query tuples(String sql, Map<String, Object> params) {
        Query query = em.createNativeQuery(sql, Tuple.class);
        params.forEach(query::setParameter);
        return query;
    }

    @SuppressWarnings("unchecked")
    private static List<Stats> rows(Query query) {
        return ((List<Tuple>) query.getResultList()).stream()
                .map(t -> new Stats(number(t, "id"), number(t, "order_count"), number(t, "active_count"),
                        number(t, "completed_count"), number(t, "cancelled_count"), number(t, "total_spent"),
                        t.get("last_order_at", Instant.class), number(t, "total_late_fee"),
                        number(t, "total_damage_fee"),
                        new CustomerFlags((int) number(t, "no_show_count"), (int) number(t, "late_return_count"),
                                (int) number(t, "damage_count"), t.get("overdue_now", Boolean.class))))
                .toList();
    }

    // sum() của Postgres trả BigDecimal, count() trả Long
    private static long number(Tuple t, String alias) {
        return ((Number) t.get(alias)).longValue();
    }
}
