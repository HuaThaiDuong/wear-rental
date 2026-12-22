package com.rentwear.timeline;

import static java.util.stream.Collectors.groupingBy;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.config.TimeConfig;
import com.rentwear.inventory.InventoryItemRepository;
import com.rentwear.maintenance.MaintenanceTicket;
import com.rentwear.maintenance.dto.MaintenanceRow;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.ops.ReturnFees;
import com.rentwear.timeline.dto.TimelineDto;
import com.rentwear.timeline.dto.TimelineItem;
import com.rentwear.timeline.dto.TimelineSegment;
import com.rentwear.timeline.dto.TimelineSegment.Kind;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import lombok.RequiredArgsConstructor;

/** Lịch tồn kho: bộ đồ × ngày (contract Iter3 6.6). Không có @Transactional: xem StaffOrderService. */
@Service
@RequiredArgsConstructor
public class TimelineService {
    static final int MAX_LIMIT = 100;
    static final int MAX_Q = 100;

    private final InventoryItemRepository inventoryItemRepository;
    private final EntityManager em;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;
    private final Clock clock;

    public TimelineDto get(LocalDate fromOrNull, int days, String q, Long productId, ProductSize size,
            List<ProductItemStatus> statuses, int page, int limit) {
        if (days < 7 || days > 31) {
            throw ApiException.badRequest("Xem từ 7 đến 31 ngày");
        }
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        if (q != null && q.trim().length() > MAX_Q) {
            throw ApiException.badRequest("Từ khóa tối đa " + MAX_Q + " ký tự");
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate from = fromOrNull == null ? today : fromOrNull;
        LocalDate to = from.plusDays(days - 1);
        Specification<ProductItem> filter = filter(q, productId, size, statuses);
        expiry.expireOverdue();
        return tx.execute(s -> {
            Page<ProductItem> items = inventoryItemRepository.findAll(filter, PageRequest.of(page - 1, limit));
            List<Long> ids = items.map(ProductItem::getId).getContent();
            Map<Long, List<RentalOrderItem>> bookings = bookings(ids, from, to, today).stream()
                    .collect(groupingBy(r -> r.getProductItem().getId()));
            Map<Long, List<MaintenanceTicket>> tickets = openTickets(ids).stream()
                    .collect(groupingBy(t -> t.getProductItem().getId()));
            return new TimelineDto(from, to, today, items.map(i -> new TimelineItem(i.getId(), i.getCode(),
                    i.getProduct().getId(), i.getProduct().getName(), i.getSize(), i.getColor(), i.getStatus(),
                    segments(bookings.getOrDefault(i.getId(), List.of()), tickets.getOrDefault(i.getId(), List.of()),
                            from, to, today))).getContent(),
                    page, limit, items.getTotalElements(), items.getTotalPages());
        });
    }

    static List<TimelineSegment> segments(List<RentalOrderItem> bookings, List<MaintenanceTicket> tickets,
            LocalDate from, LocalDate to, LocalDate today) {
        return Stream.concat(bookings.stream().map(r -> order(r, from, to, today)),
                tickets.stream().map(t -> maintenance(t, from, to, today)))
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(TimelineSegment::start).thenComparing(TimelineSegment::end))
                .toList();
    }

    /** Khách chưa trả mà đã quá hạn thì bộ vẫn đang ở chỗ khách: kéo tới hôm nay. */
    private static TimelineSegment order(RentalOrderItem r, LocalDate from, LocalDate to, LocalDate today) {
        RentalOrder o = r.getOrder();
        boolean overdue = ReturnFees.lateDays(o, today) > 0;
        LocalDate start = r.getStartDate();
        LocalDate end = overdue ? today : r.getEndDate();
        return outside(start, end, from, to) ? null
                : new TimelineSegment(Kind.ORDER, o.getId(), OrderCodes.format(o.getId()), o.getStatus(),
                        o.getCustomerName(), null, null, null, max(start, from), min(end, to), overdue,
                        start.isBefore(from), end.isAfter(to));
    }

    /** Từ ngày tạo tới hôm nay, hoặc tới sát ngày hạn nếu hạn còn xa hơn. */
    private static TimelineSegment maintenance(MaintenanceTicket t, LocalDate from, LocalDate to, LocalDate today) {
        LocalDate start = LocalDate.ofInstant(t.getCreatedAt(), TimeConfig.VIETNAM);
        LocalDate end = t.getDueDate() == null ? today : max(today, t.getDueDate().minusDays(1));
        return outside(start, end, from, to) ? null
                : new TimelineSegment(Kind.MAINTENANCE, null, null, null, null, t.getId(), t.getType(),
                        t.getStatus(), max(start, from), min(end, to), MaintenanceRow.isOverdue(t, today),
                        start.isBefore(from), end.isAfter(to));
    }

    private static boolean outside(LocalDate start, LocalDate end, LocalDate from, LocalDate to) {
        return start.isAfter(to) || end.isBefore(from);
    }

    private static LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    private List<RentalOrderItem> bookings(List<Long> itemIds, LocalDate from, LocalDate to, LocalDate today) {
        // Đơn quá hạn có thể chạm khoảng xem nhờ được kéo tới hôm nay
        return em.createQuery("select r from RentalOrderItem r join fetch r.order o where r.productItem.id in :ids "
                + "and r.active = true and r.startDate <= :to and (r.endDate >= :from "
                + "or (:showsToday = true and o.status = com.rentwear.rental.RentalOrderStatus.PICKED_UP))",
                RentalOrderItem.class)
                .setParameter("ids", itemIds).setParameter("from", from).setParameter("to", to)
                .setParameter("showsToday", !today.isBefore(from))
                .getResultList();
    }

    private List<MaintenanceTicket> openTickets(List<Long> itemIds) {
        return em.createQuery("select t from MaintenanceTicket t where t.productItem.id in :ids and t.status in "
                + "(com.rentwear.maintenance.MaintenanceStatus.OPEN, com.rentwear.maintenance.MaintenanceStatus.IN_PROGRESS)",
                MaintenanceTicket.class).setParameter("ids", itemIds).getResultList();
    }

    /** Xếp theo tên sản phẩm không dấu rồi mã tem (như InventorySpecs.productHasItem). */
    private static Specification<ProductItem> filter(String q, Long productId, ProductSize size,
            List<ProductItemStatus> statuses) {
        List<Specification<ProductItem>> specs = new ArrayList<>();
        specs.add((root, query, cb) -> {
            query.orderBy(cb.asc(unaccentLower(cb, root.get("product").get("name"))),
                    cb.asc(root.get("product").get("id")), cb.asc(root.get("code")));
            return null;
        });
        if (q != null && !q.isBlank()) {
            String pattern = "%" + q.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            specs.add((root, query, cb) -> cb.or(
                    cb.like(unaccentLower(cb, root.get("code")), unaccentLower(cb, cb.literal(pattern)), '\\'),
                    cb.like(unaccentLower(cb, root.get("product").get("name")),
                            unaccentLower(cb, cb.literal(pattern)), '\\')));
        }
        if (productId != null) {
            specs.add((root, query, cb) -> cb.equal(root.get("product").get("id"), productId));
        }
        if (size != null) {
            specs.add((root, query, cb) -> cb.equal(root.get("size"), size));
        }
        if (statuses != null && !statuses.isEmpty()) {
            specs.add((root, query, cb) -> root.get("status").in(statuses));
        }
        return Specification.allOf(specs);
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }
}
