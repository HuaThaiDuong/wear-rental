package com.rentwear.occasion.admin;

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
import com.rentwear.common.ApiException;
import com.rentwear.common.Slugs;
import com.rentwear.occasion.Occasion;
import com.rentwear.occasion.OccasionRepository;
import com.rentwear.occasion.admin.dto.AdminOccasionDto;
import com.rentwear.occasion.admin.dto.OccasionRequest;
import com.rentwear.product.ProductRepository;

import lombok.RequiredArgsConstructor;

/** API quản trị dịp sử dụng (contract mục 5). */
@Service
@RequiredArgsConstructor
public class AdminOccasionService {
    static final int MAX_SLUG = 80; // occasions.slug VARCHAR(80)

    private final OccasionRepository occasionRepository;
    private final ProductRepository productRepository;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<AdminOccasionDto> list() {
        Map<Long, Long> counts = occasionRepository.countProductsByOccasion().stream()
                .collect(Collectors.toMap(r -> (Long) r[0], r -> (Long) r[1]));
        return occasionRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(o -> AdminOccasionDto.of(o, counts.getOrDefault(o.getId(), 0L)))
                .toList();
    }

    @Transactional
    public AdminOccasionDto create(OccasionRequest req) {
        Occasion o = new Occasion();
        o.setSlug(req.slug() == null ? uniqueSlug(Slugs.slugify(req.name())) : freeSlug(req.slug()));
        apply(o, req);
        o.setCreatedAt(Instant.now());
        o = occasionRepository.save(o);
        log(AuditAction.OCCASION_CREATED, o, null);
        return AdminOccasionDto.of(o, 0);
    }

    @Transactional
    public AdminOccasionDto update(Long id, OccasionRequest req) {
        Occasion o = find(id);
        Map<String, Object> before = describe(o);
        if (req.slug() != null && !req.slug().equals(o.getSlug())) {
            o.setSlug(freeSlug(req.slug())); // khác slug cũ nên dịp nào khớp cũng là dịp khác
        }
        apply(o, req);
        String changes = AuditChanges.between(before, describe(o));
        if (!changes.isEmpty()) {
            log(AuditAction.OCCASION_UPDATED, o, changes);
        }
        return AdminOccasionDto.of(o, countProducts(id));
    }

    @Transactional
    public void delete(Long id) {
        Occasion o = find(id);
        long n = countProducts(id);
        if (n > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "OCCASION_IN_USE", "Dịp này đang gắn với " + n + " sản phẩm");
        }
        occasionRepository.delete(o);
        log(AuditAction.OCCASION_DELETED, o, null);
    }

    private void log(AuditAction action, Occasion o, String detail) {
        audit.log(action, AuditTarget.OCCASION, o.getId(), o.getName(), detail);
    }

    private static Map<String, Object> describe(Occasion o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("Tên", o.getName());
        m.put("Slug", o.getSlug());
        m.put("Thứ tự", o.getSortOrder());
        m.put("Mô tả", o.getDescription());
        return m;
    }

    private Occasion find(Long id) {
        return occasionRepository.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy dịp sử dụng"));
    }

    // Tính cả sản phẩm HIDDEN. Khóa chính (product_id, occasion_id) nên mỗi sản phẩm khớp tối đa một lần
    private long countProducts(Long id) {
        return productRepository.count((root, query, cb) -> cb.equal(root.join("occasions").get("id"), id));
    }

    private static void apply(Occasion o, OccasionRequest req) {
        o.setName(req.name());
        o.setDescription(req.description());
        o.setSortOrder(req.sortOrder());
    }

    private String freeSlug(String slug) {
        if (occasionRepository.existsBySlug(slug)) {
            throw new ApiException(HttpStatus.CONFLICT, "SLUG_EXISTS", "Slug này đã được dùng");
        }
        return slug;
    }

    /** base, base-2, base-3... cắt bớt base để cả chuỗi không quá MAX_SLUG. */
    private String uniqueSlug(String base) {
        String slug = base;
        for (int n = 2; occasionRepository.existsBySlug(slug); n++) {
            String suffix = "-" + n;
            slug = base.substring(0, Math.min(base.length(), MAX_SLUG - suffix.length())).replaceAll("-$", "")
                    + suffix;
        }
        return slug;
    }
}
