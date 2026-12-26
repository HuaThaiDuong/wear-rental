package com.rentwear.inventory;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/** Điều kiện lọc cho GET /api/staff/items và /api/staff/items/products (contract iter2 10.2). */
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

    static Specification<ProductItem> productIn(Collection<Long> productIds) {
        return (root, query, cb) -> root.get("product").get("id").in(productIds);
    }

    /**
     * Sản phẩm có ít nhất một bộ khớp điều kiện, xếp theo tên rồi id. So tên không dấu: DB xếp theo mã ký tự nên
     * để nguyên thì "Áo", "Đầm" đứng sau "Vest". Dùng với PageRequest không có Sort (Sort sẽ ghi đè thứ tự này).
     */
    static Specification<Product> productHasItem(Specification<ProductItem> itemFilter) {
        return (root, query, cb) -> {
            query.orderBy(cb.asc(unaccentLower(cb, root.get("name"))), cb.asc(root.get("id")));
            Subquery<Long> sq = query.subquery(Long.class);
            Root<ProductItem> item = sq.from(ProductItem.class);
            Specification<ProductItem> ofProduct = (i, q, b) -> b.equal(i.get("product"), root);
            return cb.exists(sq.select(item.get("id")).where(ofProduct.and(itemFilter).toPredicate(item, query, cb)));
        };
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }
}
