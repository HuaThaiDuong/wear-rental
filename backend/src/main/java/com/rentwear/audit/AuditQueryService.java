package com.rentwear.audit;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.audit.dto.AuditLogRow;
import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.config.TimeConfig;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import lombok.RequiredArgsConstructor;

/** Đọc nhật ký thao tác (contract Iter4 6.6). */
@Service
@RequiredArgsConstructor
public class AuditQueryService {
    static final int MAX_LIMIT = 100;
    static final int MAX_Q = 100;

    private final AuditLogRepository repository;

    /** Mọi điều kiện đều có thể null. from, to: ngày VN, tính cả hai đầu. */
    @Transactional(readOnly = true)
    public PageResponse<AuditLogRow> list(List<AuditAction> actions, String q, LocalDate from, LocalDate to,
            int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.badRequest("Khoảng ngày không hợp lệ");
        }
        if (q != null && q.trim().length() > MAX_Q) {
            throw ApiException.badRequest("Từ khóa tối đa " + MAX_Q + " ký tự");
        }
        Specification<AuditLog> spec = Specification.unrestricted();
        if (actions != null && !actions.isEmpty()) {
            spec = spec.and((root, query, cb) -> root.get("action").in(actions));
        }
        if (from != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"),
                    from.atStartOfDay(TimeConfig.VIETNAM).toInstant()));
        }
        if (to != null) {
            spec = spec.and((root, query, cb) -> cb.lessThan(root.get("createdAt"),
                    to.plusDays(1).atStartOfDay(TimeConfig.VIETNAM).toInstant()));
        }
        if (q != null && !q.isBlank()) {
            spec = spec.and(matches(q.trim()));
        }
        return PageResponse.of(repository.findAll(spec, PageRequest.of(page - 1, limit,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))).map(AuditLogRow::from));
    }

    /** Email người làm hoặc tên đối tượng chứa q, không dấu, không phân biệt hoa thường (như AccountSpecs). */
    private static Specification<AuditLog> matches(String q) {
        String pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> {
            Expression<String> like = unaccentLower(cb, cb.literal(pattern));
            return cb.or(cb.like(unaccentLower(cb, root.get("actorEmail")), like, '\\'),
                    cb.like(unaccentLower(cb, root.get("targetLabel")), like, '\\'));
        };
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }
}
