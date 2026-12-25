package com.rentwear.review;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toMap;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.review.ReviewRepository.OrderSize;
import com.rentwear.review.ReviewRepository.StarCount;
import com.rentwear.review.dto.AdminReviewRow;
import com.rentwear.review.dto.CreateReviewRequest;
import com.rentwear.review.dto.OrderReviewLine;
import com.rentwear.review.dto.ReviewDto;
import com.rentwear.review.dto.ReviewPage;
import com.rentwear.review.dto.ReviewSummary;
import com.rentwear.review.dto.ReviewVisibilityRequest;
import com.rentwear.user.UserRepository;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;

/** Đánh giá sản phẩm (contract Iter4 3.10, 6.3). */
@Service
@RequiredArgsConstructor
public class ReviewService {
    static final int MAX_LIMIT = 50;
    static final int MAX_ADMIN_LIMIT = 100;
    static final int MAX_Q = 100;
    private static final int MIN_REASON = 3;
    private static final int MAX_REASON = 255;

    private final ReviewRepository repository;
    private final RentalOrderRepository orderRepository;
    private final UserRepository userRepository;
    private final OrderMapper orderMapper;
    private final AuditService audit;
    private final Clock clock;

    // ---------- Công khai ----------

    @Transactional(readOnly = true)
    public ReviewPage ofProduct(String slug, int page, int limit) {
        requirePage(page, limit, MAX_LIMIT);
        Long productId = repository.findActiveProductId(slug)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));
        Page<Review> found = repository.findByProductIdAndHiddenFalseOrderByCreatedAtDescIdDesc(productId,
                PageRequest.of(page - 1, limit));
        Map<Long, String> sizes = repository
                .findSizes(productId, found.map(r -> r.getOrder().getId()).getContent()).stream()
                .sorted((a, b) -> a.getSize().compareTo(b.getSize()))
                .collect(groupingBy(OrderSize::getOrderId, mapping(s -> s.getSize().name(), joining(", "))));
        return ReviewPage.of(PageResponse.of(found.map(r -> new ReviewDto(r.getId(), r.getRating(), r.getContent(),
                ReviewNames.mask(r.getUser().getFullName()), sizes.get(r.getOrder().getId()), r.getCreatedAt()))),
                summary(repository.countStars(productId)));
    }

    static ReviewSummary summary(List<StarCount> counts) {
        Map<Integer, Long> stars = new LinkedHashMap<>();
        for (int star = 5; star >= 1; star--) {
            stars.put(star, 0L);
        }
        counts.forEach(c -> stars.put(c.getRating(), c.getTotal()));
        long count = stars.values().stream().mapToLong(Long::longValue).sum();
        long sum = stars.entrySet().stream().mapToLong(e -> e.getKey() * e.getValue()).sum();
        return new ReviewSummary(count == 0 ? null : Math.round(10.0 * sum / count) / 10.0, count, stars);
    }

    // ---------- Khách ----------

    /** Mỗi sản phẩm của đơn một dòng. */
    @Transactional(readOnly = true)
    public List<OrderReviewLine> ofOrder(Long userId, Long orderId) {
        RentalOrder order = findMine(userId, orderId);
        Map<Long, Review> written = repository.findByOrderId(orderId).stream()
                .collect(toMap(r -> r.getProduct().getId(), r -> r));
        Collection<RentalOrderItem> products = orderMapper.sortedItems(order).stream()
                .collect(toMap(i -> i.getProduct().getId(), i -> i, (a, b) -> a, LinkedHashMap::new)).values();
        return lines(order, products, written);
    }

    @Transactional
    public OrderReviewLine create(Long userId, Long orderId, CreateReviewRequest req) {
        RentalOrder order = findMine(userId, orderId);
        RentalOrderItem item = order.getItems().stream()
                .filter(i -> i.getProduct().getId().equals(req.productId())).findFirst()
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm trong đơn"));
        if (!isReturned(order)) {
            throw new ApiException(HttpStatus.CONFLICT, "REVIEW_NOT_ALLOWED", "Chỉ đánh giá được sau khi trả đồ");
        }
        if (repository.existsByOrderIdAndProductId(orderId, req.productId())) {
            throw alreadyReviewed();
        }
        Review r = new Review();
        r.setProduct(item.getProduct());
        r.setOrder(order);
        r.setUser(userRepository.getReferenceById(userId));
        r.setRating(req.rating());
        r.setContent(req.content());
        r.setCreatedAt(Instant.now(clock));
        try {
            repository.saveAndFlush(r);
        } catch (DataIntegrityViolationException e) {
            // Bấm đúp: request sau qua được bước kiểm ở trên nhưng dính unique
            if (String.valueOf(NestedExceptionUtils.getMostSpecificCause(e).getMessage())
                    .contains("uq_reviews_order_product")) {
                throw alreadyReviewed();
            }
            throw e;
        }
        return lines(order, List.of(item), Map.of(req.productId(), r)).getFirst();
    }

    private List<OrderReviewLine> lines(RentalOrder order, Collection<RentalOrderItem> products,
            Map<Long, Review> written) {
        Map<Long, String> thumbnails = orderMapper.thumbnails(
                products.stream().map(i -> i.getProduct().getId()).toList());
        return products.stream().map(i -> {
            Long productId = i.getProduct().getId();
            Review review = written.get(productId);
            return new OrderReviewLine(productId, i.getProduct().getSlug(), i.getProductName(),
                    thumbnails.get(productId), isReturned(order) && review == null,
                    OrderReviewLine.Written.from(review));
        }).toList();
    }

    private static boolean isReturned(RentalOrder order) {
        return order.getStatus() == RentalOrderStatus.RETURNED || order.getStatus() == RentalOrderStatus.COMPLETED;
    }

    private RentalOrder findMine(Long userId, Long orderId) {
        return orderRepository.findById(orderId).filter(o -> userId.equals(o.getUserId()))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn thuê"));
    }

    // ---------- Admin ----------

    @Transactional(readOnly = true)
    public PageResponse<AdminReviewRow> list(String q, Integer rating, Boolean hidden, int page, int limit) {
        requirePage(page, limit, MAX_ADMIN_LIMIT);
        List<Specification<Review>> specs = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            if (q.trim().length() > MAX_Q) {
                throw ApiException.badRequest("Từ khóa tối đa " + MAX_Q + " ký tự");
            }
            specs.add(matches(q.trim()));
        }
        if (rating != null) {
            specs.add((root, query, cb) -> cb.equal(root.get("rating"), rating));
        }
        if (hidden != null) {
            specs.add((root, query, cb) -> cb.equal(root.get("hidden"), hidden));
        }
        return PageResponse.of(repository.findAll(Specification.allOf(specs), PageRequest.of(page - 1, limit,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))).map(AdminReviewRow::from));
    }

    /** Tên sản phẩm, tên khách, nội dung chứa q (không dấu), hoặc đúng mã đơn (như StaffOrderSpecs). */
    private static Specification<Review> matches(String q) {
        Optional<Long> orderId = OrderCodes.parse(q);
        String pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> {
            Expression<String> like = unaccentLower(cb, cb.literal(pattern));
            List<Predicate> any = new ArrayList<>(List.of(
                    cb.like(unaccentLower(cb, root.get("product").get("name")), like, '\\'),
                    cb.like(unaccentLower(cb, root.get("user").get("fullName")), like, '\\'),
                    cb.like(unaccentLower(cb, root.get("content")), like, '\\')));
            orderId.ifPresent(id -> any.add(cb.equal(root.get("order").get("id"), id)));
            return cb.or(any.toArray(Predicate[]::new));
        };
    }

    @Transactional
    public AdminReviewRow setVisibility(Long id, Long adminId, ReviewVisibilityRequest req) {
        boolean hide = req.hidden();
        String reason = hide ? req.reason() : null;
        if (hide && (reason == null || reason.length() < MIN_REASON || reason.length() > MAX_REASON)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Vui lòng ghi lý do ẩn (3–255 ký tự)");
        }
        Review r = repository.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy đánh giá"));
        if (r.isHidden() != hide || !Objects.equals(r.getHiddenReason(), reason)) {
            r.setHidden(hide);
            r.setHiddenReason(reason);
            r.setHiddenBy(hide ? userRepository.getReferenceById(adminId) : null);
            audit.log(hide ? AuditAction.REVIEW_HIDDEN : AuditAction.REVIEW_SHOWN, AuditTarget.REVIEW, id,
                    r.getProduct().getName() + " (" + OrderCodes.format(r.getOrder().getId()) + ")",
                    hide ? "Lý do: " + reason : null);
        }
        return AdminReviewRow.from(r);
    }

    private static void requirePage(int page, int limit, int maxLimit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > maxLimit) {
            throw ApiException.badRequest("limit phải từ 1 đến " + maxLimit);
        }
    }

    private static ApiException alreadyReviewed() {
        return new ApiException(HttpStatus.CONFLICT, "REVIEW_EXISTS",
                "Bạn đã đánh giá sản phẩm này trong đơn này");
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }
}
