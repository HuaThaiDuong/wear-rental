package com.rentwear.account;

import java.util.Collection;

import org.springframework.data.jpa.domain.Specification;

import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserStatus;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;

/** Điều kiện lọc cho GET /api/admin/accounts (contract Iter3 6.1). */
final class AccountSpecs {

    private AccountSpecs() {
    }

    /** Email, tên hoặc SĐT chứa q, không dấu, không phân biệt hoa thường (như InventorySpecs). */
    static Specification<User> matches(String q) {
        String pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> {
            Expression<String> like = unaccentLower(cb, cb.literal(pattern));
            return cb.or(
                    cb.like(unaccentLower(cb, root.get("email")), like, '\\'),
                    cb.like(unaccentLower(cb, root.get("fullName")), like, '\\'),
                    cb.like(root.get("phone"), pattern, '\\'));
        };
    }

    static Specification<User> roleIn(Collection<Role> roles) {
        return (root, query, cb) -> root.get("role").in(roles);
    }

    static Specification<User> status(UserStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    /** ADMIN, STAFF, rồi CUSTOMER; trong từng nhóm mới tạo trước. Dùng với PageRequest không có Sort. */
    static Specification<User> staffFirst() {
        return (root, query, cb) -> {
            query.orderBy(
                    cb.asc(cb.selectCase()
                            .when(cb.equal(root.get("role"), Role.ADMIN), 0)
                            .when(cb.equal(root.get("role"), Role.STAFF), 1)
                            .otherwise(2)),
                    cb.desc(root.get("createdAt")), cb.desc(root.get("id")));
            return null;
        };
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }
}
