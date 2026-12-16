package com.rentwear.rental.staff;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.domain.Specification;

import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderStatus;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

/** Điều kiện lọc cho GET /api/staff/orders (contract 9.1). */
final class StaffOrderSpecs {

    private StaffOrderSpecs() {
    }

    /**
     * Mã đơn (RW000123, rw123, 123) hoặc tên khách chứa q (không dấu, không phân biệt hoa thường)
     * hoặc số điện thoại chứa q (bỏ khoảng trắng, dấu chấm). Escape % _ như ProductSearchSpecs.
     */
    static Specification<RentalOrder> matches(String q) {
        Optional<Long> id = OrderCodes.parse(q);
        String digits = q.replaceAll("[\\s.]", "");
        boolean phone = digits.matches("\\d+");
        String pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> {
            List<Predicate> any = new ArrayList<>();
            id.ifPresent(v -> any.add(cb.equal(root.get("id"), v)));
            any.add(cb.like(unaccentLower(cb, root.get("customerName")), unaccentLower(cb, cb.literal(pattern)), '\\'));
            if (phone) {
                any.add(cb.like(root.get("customerPhone"), "%" + digits + "%"));
            }
            return cb.or(any.toArray(Predicate[]::new));
        };
    }

    static Specification<RentalOrder> statusIn(List<RentalOrderStatus> statuses) {
        return (root, query, cb) -> root.get("status").in(statuses);
    }

    /** Ngày nhận ≥ from. */
    static Specification<RentalOrder> startFrom(LocalDate from) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("startDate"), from);
    }

    /** Ngày nhận ≤ to. */
    static Specification<RentalOrder> startTo(LocalDate to) {
        return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("startDate"), to);
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }
}
