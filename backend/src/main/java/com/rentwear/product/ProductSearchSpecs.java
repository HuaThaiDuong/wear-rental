package com.rentwear.product;

import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.domain.Specification;

import com.rentwear.category.Category;
import com.rentwear.occasion.Occasion;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/** Điều kiện lọc cho GET /api/products/search (contract products 3.1). */
final class ProductSearchSpecs {

    private ProductSearchSpecs() {
    }

    static Specification<Product> active() {
        return (root, query, cb) -> cb.equal(root.get("status"), ProductStatus.ACTIVE);
    }

    static Specification<Product> category(Category category) {
        return (root, query, cb) -> cb.equal(root.get("category"), category);
    }

    // member of = EXISTS trên product_occasions, không join nên không nhân dòng
    static Specification<Product> occasion(Occasion occasion) {
        return (root, query, cb) -> cb.isMember(occasion, root.<Set<Occasion>>get("occasions"));
    }

    /** Có ít nhất một bộ (không tính RETIRED) đúng một trong các size; available thì bộ đó phải AVAILABLE. */
    static Specification<Product> hasItem(List<ProductSize> sizes, boolean available) {
        return (root, query, cb) -> {
            Subquery<Long> sq = query.subquery(Long.class);
            Root<ProductItem> i = sq.from(ProductItem.class);
            sq.select(i.get("id")).where(
                    cb.equal(i.get("product"), root),
                    sizes.isEmpty() ? cb.conjunction() : i.get("size").in(sizes),
                    available ? cb.equal(i.get("status"), ProductItemStatus.AVAILABLE)
                            : cb.notEqual(i.get("status"), ProductItemStatus.RETIRED));
            return cb.exists(sq);
        };
    }

    static Specification<Product> minPrice(long min) {
        return (root, query, cb) -> cb.ge(root.get("pricePerDay"), min);
    }

    static Specification<Product> maxPrice(long max) {
        return (root, query, cb) -> cb.le(root.get("pricePerDay"), max);
    }

    /** Tên chứa q, không dấu, không phân biệt hoa thường (unaccent của Postgres ở cả hai vế). */
    static Specification<Product> nameContains(String q) {
        String pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> cb.like(unaccentLower(cb, root.get("name")),
                unaccentLower(cb, cb.literal(pattern)), '\\');
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }
}
