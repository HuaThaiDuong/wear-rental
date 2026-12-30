package com.rentwear.payment.admin;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.domain.Specification;

import com.rentwear.config.TimeConfig;
import com.rentwear.payment.Payment;
import com.rentwear.rental.OrderCodes;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

/** Điều kiện lọc cho GET /api/admin/payments (contract Iter3 6.3). */
final class AdminPaymentSpecs {

    private AdminPaymentSpecs() {
    }

    /** value null: không lọc theo field này. */
    static Specification<Payment> is(String field, Object value) {
        return (root, query, cb) -> value == null ? null : cb.equal(root.get(field), value);
    }

    /** Tạo trong [from, to] theo ngày VN; null: không giới hạn đầu đó. */
    static Specification<Payment> createdFrom(LocalDate from) {
        return (root, query, cb) -> from == null ? null
                : cb.greaterThanOrEqualTo(root.get("createdAt"), from.atStartOfDay(TimeConfig.VIETNAM).toInstant());
    }

    static Specification<Payment> createdTo(LocalDate to) {
        return (root, query, cb) -> to == null ? null
                : cb.lessThan(root.get("createdAt"), to.plusDays(1).atStartOfDay(TimeConfig.VIETNAM).toInstant());
    }

    /** Mã đơn (RW000123, rw123, 123) hoặc tên khách chứa q, như StaffOrderSpecs. */
    static Specification<Payment> matches(String q) {
        Optional<Long> orderId = OrderCodes.parse(q);
        String pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> {
            Predicate name = cb.like(unaccentLower(cb, root.get("order").get("customerName")),
                    unaccentLower(cb, cb.literal(pattern)), '\\');
            return orderId.map(id -> cb.or(cb.equal(root.get("order").get("id"), id), name)).orElse(name);
        };
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }
}
