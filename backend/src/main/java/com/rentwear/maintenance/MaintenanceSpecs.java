package com.rentwear.maintenance;

import java.time.LocalDate;
import java.util.Collection;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/** Điều kiện lọc cho GET /api/staff/maintenance (contract Iter3 6.5). */
final class MaintenanceSpecs {

    private MaintenanceSpecs() {
    }

    static Specification<MaintenanceTicket> type(MaintenanceType type) {
        return (root, query, cb) -> cb.equal(root.get("type"), type);
    }

    static Specification<MaintenanceTicket> statusIn(Collection<MaintenanceStatus> statuses) {
        return (root, query, cb) -> root.get("status").in(statuses);
    }

    static Specification<MaintenanceTicket> overdue(LocalDate today) {
        return (root, query, cb) -> isOverdue(root, cb, today);
    }

    /** Mã tem hoặc tên sản phẩm chứa q (như InventorySpecs). */
    static Specification<MaintenanceTicket> matches(String q) {
        String pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> {
            Expression<String> like = unaccentLower(cb, cb.literal(pattern));
            return cb.or(
                    cb.like(unaccentLower(cb, root.get("productItem").get("code")), like, '\\'),
                    cb.like(unaccentLower(cb, root.get("productItem").get("product").get("name")), like, '\\'));
        };
    }

    /** Quá hạn trước, rồi hạn gần nhất (Postgres xếp null cuối), rồi tạo trước. Dùng với PageRequest không có Sort. */
    static Specification<MaintenanceTicket> mostUrgentFirst(LocalDate today) {
        return (root, query, cb) -> {
            query.orderBy(cb.asc(cb.selectCase().when(isOverdue(root, cb, today), 0).otherwise(1)),
                    cb.asc(root.get("dueDate")), cb.asc(root.get("createdAt")), cb.asc(root.get("id")));
            return null;
        };
    }

    private static Predicate isOverdue(Root<MaintenanceTicket> root, CriteriaBuilder cb, LocalDate today) {
        return cb.and(root.get("status").in(MaintenanceService.OPEN),
                cb.lessThanOrEqualTo(root.get("dueDate"), today));
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }
}
