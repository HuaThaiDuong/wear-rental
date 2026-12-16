package com.rentwear.inventory;

import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;

/** Điều kiện lọc cho GET /api/staff/items (contract iter2 10.2). */
final class InventorySpecs {

    private InventorySpecs() {
    }

    /** Mã tem hoặc tên sản phẩm chứa q, không dấu, không phân biệt hoa thường (như ProductSearchSpecs). */
    static Specification<ProductItem> codeOrNameContains(String q) {
        String pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> {
            Expression<String> like = unaccentLower(cb, cb.literal(pattern));
            return cb.or(
                    cb.like(unaccentLower(cb, root.get("code")), like, '\\'),
                    cb.like(unaccentLower(cb, root.get("product").get("name")), like, '\\'));
        };
    }

    static Specification<ProductItem> statusIn(List<ProductItemStatus> statuses) {
        return (root, query, cb) -> root.get("status").in(statuses);
    }

    static Specification<ProductItem> size(ProductSize size) {
        return (root, query, cb) -> cb.equal(root.get("size"), size);
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }
}
