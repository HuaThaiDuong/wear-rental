package com.rentwear.voucher.admin;

import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toMap;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.user.UserRepository;
import com.rentwear.voucher.Voucher;
import com.rentwear.voucher.VoucherRedemption;
import com.rentwear.voucher.VoucherRedemptionRepository;
import com.rentwear.voucher.VoucherRedemptionRepository.Usage;
import com.rentwear.voucher.VoucherRepository;
import com.rentwear.voucher.VoucherType;
import com.rentwear.voucher.dto.VoucherRequest;
import com.rentwear.voucher.dto.VoucherRow;
import com.rentwear.voucher.dto.VoucherState;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;

/**
 * Admin quản lý mã giảm giá (contract Iter4 5.5). Không có @Transactional: expireOverdue() phải commit trước,
 * không thì đơn đã hết giờ vẫn tính là một lượt dùng.
 */
@Service
@RequiredArgsConstructor
public class AdminVoucherService {
    static final int MAX_LIMIT = 100;
    static final int MAX_Q = 100;
    private static final long MAX_MONEY = 10_000_000;
    private static final DateTimeFormatter VN_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final VoucherRepository repository;
    private final VoucherRedemptionRepository redemptionRepository;
    private final UserRepository userRepository;
    private final OrderExpiryService expiry;
    private final AuditService audit;
    private final TransactionTemplate tx;
    private final Clock clock;

    public PageResponse<VoucherRow> list(String q, VoucherState state, int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        String text = q == null ? "" : q.trim();
        if (text.length() > MAX_Q) {
            throw ApiException.badRequest("Từ khóa tối đa " + MAX_Q + " ký tự");
        }
        LocalDate today = LocalDate.now(clock);
        List<Specification<Voucher>> specs = new ArrayList<>();
        if (!text.isEmpty()) {
            specs.add(matches(text));
        }
        if (state != null) {
            specs.add(stateIs(state, today));
        }
        expiry.expireOverdue();
        return tx.execute(s -> {
            Page<Voucher> vouchers = repository.findAll(Specification.allOf(specs), PageRequest.of(page - 1, limit,
                    Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
            Map<Long, Usage> usages = redemptionRepository.usages(vouchers.map(Voucher::getId).getContent()).stream()
                    .collect(toMap(Usage::voucherId, Function.identity()));
            return PageResponse.of(vouchers.map(v -> row(v, usages.get(v.getId()), today)));
        });
    }

    /** Mã hoặc tên chứa q, không dấu, không phân biệt hoa thường (như AccountSpecs). */
    private static Specification<Voucher> matches(String q) {
        String pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> {
            Expression<String> like = unaccentLower(cb, cb.literal(pattern));
            return cb.or(cb.like(unaccentLower(cb, root.get("code")), like, '\\'),
                    cb.like(unaccentLower(cb, root.get("name")), like, '\\'));
        };
    }

    /** Lọc trong SQL để phân trang đúng. Thứ tự CASE phải giống VoucherState.of. */
    // Đừng gộp thành một câu @Query: bộ đọc HQL ngốn hơn 100MB lúc khởi động với câu này, container 512MB hết RAM
    private static Specification<Voucher> stateIs(VoucherState state, LocalDate today) {
        return (root, query, cb) -> {
            Subquery<Long> used = query.subquery(Long.class);
            Root<VoucherRedemption> r = used.from(VoucherRedemption.class);
            used.select(cb.count(r)).where(cb.equal(r.get("voucher"), root), cb.isNull(r.get("releasedAt")));
            return cb.equal(cb.<String>selectCase()
                    .when(cb.isFalse(root.get("active")), VoucherState.PAUSED.name())
                    .when(cb.greaterThan(root.<LocalDate>get("startDate"), today), VoucherState.UPCOMING.name())
                    .when(cb.lessThan(root.<LocalDate>get("endDate"), today), VoucherState.EXPIRED.name())
                    .when(cb.le(root.<Integer>get("usageLimit"), used), VoucherState.USED_UP.name())
                    .otherwise(VoucherState.RUNNING.name()), state.name());
        };
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }

    public VoucherRow create(Long adminId, VoucherRequest req) {
        if (req.code() == null || !req.code().matches("[A-Z0-9]{3,20}")) {
            throw invalid("Mã gồm 3–20 chữ cái không dấu và số");
        }
        validate(req);
        return tx.execute(s -> {
            if (repository.existsByCode(req.code())) {
                throw codeExists();
            }
            Voucher v = new Voucher();
            v.setCode(req.code());
            apply(v, req);
            v.setCreatedBy(userRepository.getReferenceById(adminId));
            v.setCreatedAt(Instant.now(clock));
            v.setUpdatedAt(v.getCreatedAt());
            try {
                repository.saveAndFlush(v);
            } catch (DataIntegrityViolationException e) {
                // Hai request cùng tạo một mã: request sau dính UNIQUE (code)
                throw codeExists();
            }
            audit.log(AuditAction.VOUCHER_CREATED, AuditTarget.VOUCHER, v.getId(), v.getCode(),
                    describe(v).entrySet().stream().map(e -> e.getKey() + ": " + e.getValue()).collect(joining("; ")));
            return row(v, null, LocalDate.now(clock));
        });
    }

    /** Thay mọi field trừ code. Đơn đã đặt không đổi (đơn chụp lại mã và số giảm). */
    public VoucherRow update(Long id, VoucherRequest req) {
        validate(req);
        expiry.expireOverdue();
        return tx.execute(s -> {
            // Khóa rồi mới đếm: không có đơn nào dùng thêm lượt giữa lúc đếm và lúc lưu giới hạn mới
            Voucher v = lock(id);
            Usage usage = usage(id);
            if (req.usageLimit() != null && usage != null && req.usageLimit() < usage.used()) {
                throw invalid("Mã đã dùng " + usage.used() + " lượt, giới hạn không được nhỏ hơn");
            }
            Map<String, String> before = describe(v);
            apply(v, req);
            String changes = describe(v).entrySet().stream()
                    .filter(e -> !e.getValue().equals(before.get(e.getKey())))
                    .map(e -> e.getKey() + ": " + before.get(e.getKey()) + " → " + e.getValue())
                    .collect(joining("; "));
            if (!changes.isEmpty()) {
                v.setUpdatedAt(Instant.now(clock));
                audit.log(AuditAction.VOUCHER_UPDATED, AuditTarget.VOUCHER, id, v.getCode(), changes);
            }
            return row(v, usage, LocalDate.now(clock));
        });
    }

    public VoucherRow setActive(Long id, boolean active) {
        expiry.expireOverdue();
        return tx.execute(s -> {
            Voucher v = lock(id);
            if (v.isActive() != active) {
                v.setActive(active);
                v.setUpdatedAt(Instant.now(clock));
                audit.log(AuditAction.VOUCHER_TOGGLED, AuditTarget.VOUCHER, id, v.getCode(),
                        onOff(!active) + " → " + onOff(active));
            }
            return row(v, usage(id), LocalDate.now(clock));
        });
    }

    public void delete(Long id) {
        tx.executeWithoutResult(s -> {
            // Khóa trước: đơn đang đặt bằng mã này xong rồi mới xét, đơn đặt sau thì không còn thấy mã
            Voucher v = lock(id);
            if (redemptionRepository.existsByVoucherId(id)) {
                throw new ApiException(HttpStatus.CONFLICT, "VOUCHER_USED", "Mã đã có đơn dùng, chỉ tắt được");
            }
            repository.delete(v);
            audit.log(AuditAction.VOUCHER_DELETED, AuditTarget.VOUCHER, id, v.getCode(), v.getName());
        });
    }

    private Voucher lock(Long id) {
        return repository.findWithLockById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy mã giảm giá"));
    }

    /** null khi chưa có lượt nào đang tính. */
    private Usage usage(Long id) {
        return redemptionRepository.usages(List.of(id)).stream().findFirst().orElse(null);
    }

    private static VoucherRow row(Voucher v, Usage u, LocalDate today) {
        return VoucherRow.of(v, u == null ? 0 : u.used(), u == null ? 0 : u.totalDiscount(), today);
    }

    /** Các ràng buộc giữa nhiều field (contract Iter4 7); từng field riêng đã kiểm ở VoucherRequest. */
    private static void validate(VoucherRequest req) {
        if (VoucherType.valueOf(req.type()) == VoucherType.PERCENT) {
            if (req.value() < 1 || req.value() > 100) {
                throw invalid("Phần trăm từ 1 đến 100");
            }
            if (req.maxDiscount() != null && !isMoney(req.maxDiscount())) {
                throw invalid("Giảm tối đa không hợp lệ");
            }
        } else {
            if (!isMoney(req.value())) {
                throw invalid("Số tiền giảm từ 1.000đ đến 10.000.000đ, làm tròn nghìn");
            }
            if (req.maxDiscount() != null) {
                throw invalid("Giảm tối đa không hợp lệ");
            }
        }
        if (req.startDate().isAfter(req.endDate())) {
            throw invalid("Khoảng ngày không hợp lệ");
        }
    }

    private static boolean isMoney(long amount) {
        return amount >= 1000 && amount <= MAX_MONEY && amount % 1000 == 0;
    }

    private static void apply(Voucher v, VoucherRequest req) {
        v.setName(req.name());
        v.setType(VoucherType.valueOf(req.type()));
        v.setValue(req.value());
        v.setMaxDiscount(req.maxDiscount());
        v.setMinRentalFee(req.minRentalFee());
        v.setUsageLimit(req.usageLimit());
        v.setPerUserLimit(req.perUserLimit());
        v.setStartDate(req.startDate());
        v.setEndDate(req.endDate());
        v.setPublicVisible(req.isPublic());
        v.setActive(req.active());
    }

    /** Tên field → giá trị dễ đọc, cho nhật ký. */
    private static Map<String, String> describe(Voucher v) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("Tên", v.getName());
        m.put("Mức giảm", v.getType() == VoucherType.PERCENT ? v.getValue() + "%" : OrderEventService.vnd(v.getValue()));
        m.put("Giảm tối đa", v.getMaxDiscount() == null ? "không giới hạn" : OrderEventService.vnd(v.getMaxDiscount()));
        m.put("Tiền thuê tối thiểu", OrderEventService.vnd(v.getMinRentalFee()));
        m.put("Số lượt", v.getUsageLimit() == null ? "không giới hạn" : v.getUsageLimit().toString());
        m.put("Lượt mỗi khách", v.getPerUserLimit().toString());
        m.put("Từ ngày", v.getStartDate().format(VN_DATE));
        m.put("Đến ngày", v.getEndDate().format(VN_DATE));
        m.put("Hiển thị", v.isPublicVisible() ? "công khai" : "riêng");
        m.put("Trạng thái", onOff(v.isActive()));
        return m;
    }

    private static String onOff(boolean active) {
        return active ? "đang bật" : "đã tắt";
    }

    private static ApiException codeExists() {
        return new ApiException(HttpStatus.CONFLICT, "VOUCHER_EXISTS", "Mã này đã có, hãy chọn mã khác");
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }
}
