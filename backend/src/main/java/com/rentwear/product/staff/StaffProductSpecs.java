package com.rentwear.product.staff;

import org.springframework.data.jpa.domain.Specification;

import com.rentwear.product.Product;
import com.rentwear.product.ProductStatus;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;

/** Điều kiện lọc cho GET /api/staff/products (contract 4.1). */
final class StaffProductSpecs {

    private StaffProductSpecs() {
    }

    /** Tên hoặc slug chứa q, không dấu, không phân biệt hoa thường. Bỏ dấu bằng unaccent của Postgres ở cả hai vế. */
    static Specification<Product> nameOrSlugContains(String q) {
        String pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> {
            Expression<String> like = unaccentLower(cb, cb.literal(pattern));
            return cb.or(
                    cb.like(unaccentLower(cb, root.get("name")), like, '\\'),
                    cb.like(unaccentLower(cb, root.get("slug")), like, '\\'));
        };
    }

    static Specification<Product> categoryId(Long categoryId) {
        return (root, query, cb) -> cb.equal(root.get("category").get("id"), categoryId);
    }

    static Specification<Product> status(ProductStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    static Specification<Product> slug(String slug) {
        return (root, query, cb) -> cb.equal(root.get("slug"), slug);
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }
}
