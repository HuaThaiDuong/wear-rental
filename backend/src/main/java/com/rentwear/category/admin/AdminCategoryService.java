package com.rentwear.category.admin;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditChanges;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.category.Category;
import com.rentwear.category.CategoryRepository;
import com.rentwear.category.admin.dto.AdminCategoryDto;
import com.rentwear.category.admin.dto.CategoryRequest;
import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.common.Slugs;
import com.rentwear.product.ProductRepository;

import lombok.RequiredArgsConstructor;

/** API quản trị danh mục (contract mục 5). GET /api/categories public đọc cùng bảng nên thấy thay đổi ngay. */
@Service
@RequiredArgsConstructor
public class AdminCategoryService {
    static final int MAX_SLUG = 80; // categories.slug VARCHAR(80)

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final MediaUrls mediaUrls;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<AdminCategoryDto> list() {
        Map<Long, Long> counts = categoryRepository.countProductsByCategory().stream()
                .collect(Collectors.toMap(r -> (Long) r[0], r -> (Long) r[1]));
        return categoryRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(c -> AdminCategoryDto.of(c, counts.getOrDefault(c.getId(), 0L), mediaUrls))
                .toList();
    }

    @Transactional
    public AdminCategoryDto create(CategoryRequest req) {
        Category c = new Category();
        c.setSlug(req.slug() == null ? uniqueSlug(Slugs.slugify(req.name())) : freeSlug(req.slug()));
        apply(c, req);
        c.setCreatedAt(Instant.now());
        c = categoryRepository.save(c);
        log(AuditAction.CATEGORY_CREATED, c, null);
        return AdminCategoryDto.of(c, 0, mediaUrls);
    }

    @Transactional
    public AdminCategoryDto update(Long id, CategoryRequest req) {
        Category c = find(id);
        Map<String, Object> before = describe(c);
        if (req.slug() != null && !req.slug().equals(c.getSlug())) {
            c.setSlug(freeSlug(req.slug())); // khác slug cũ nên danh mục nào khớp cũng là danh mục khác
        }
        apply(c, req);
        String changes = AuditChanges.between(before, describe(c));
        if (!changes.isEmpty()) {
            log(AuditAction.CATEGORY_UPDATED, c, changes);
        }
        return AdminCategoryDto.of(c, countProducts(id), mediaUrls);
    }

    @Transactional
    public void delete(Long id) {
        Category c = find(id);
        long n = countProducts(id);
        if (n > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CATEGORY_IN_USE",
                    "Danh mục còn " + n + " sản phẩm, hãy chuyển sản phẩm sang danh mục khác trước");
        }
        categoryRepository.delete(c);
        log(AuditAction.CATEGORY_DELETED, c, null);
    }

    private void log(AuditAction action, Category c, String detail) {
        audit.log(action, AuditTarget.CATEGORY, c.getId(), c.getName(), detail);
    }

    private static Map<String, Object> describe(Category c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("Tên", c.getName());
        m.put("Slug", c.getSlug());
        m.put("Thứ tự", c.getSortOrder());
        m.put("Icon", c.getIconUrl());
        m.put("Mô tả", c.getDescription());
        return m;
    }

    private Category find(Long id) {
        return categoryRepository.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục"));
    }

    // Tính cả sản phẩm HIDDEN
    private long countProducts(Long id) {
        return productRepository.count((root, query, cb) -> cb.equal(root.get("category").get("id"), id));
    }

    private void apply(Category c, CategoryRequest req) {
        c.setName(req.name());
        c.setDescription(req.description());
        c.setIconUrl(mediaUrls.toStored(req.iconUrl()));
        c.setSortOrder(req.sortOrder());
    }

    private String freeSlug(String slug) {
        if (categoryRepository.existsBySlug(slug)) {
            throw new ApiException(HttpStatus.CONFLICT, "SLUG_EXISTS", "Slug này đã được dùng");
        }
        return slug;
    }

    /** base, base-2, base-3... cắt bớt base để cả chuỗi không quá MAX_SLUG. */
    private String uniqueSlug(String base) {
        String slug = base;
        for (int n = 2; categoryRepository.existsBySlug(slug); n++) {
            String suffix = "-" + n;
            slug = base.substring(0, Math.min(base.length(), MAX_SLUG - suffix.length())).replaceAll("-$", "")
                    + suffix;
        }
        return slug;
    }
}
