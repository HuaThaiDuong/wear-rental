package com.rentwear.rental.order;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentRepository;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductSize;
import com.rentwear.product.ProductStatus;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.cart.CartItem;
import com.rentwear.rental.cart.CartItemRepository;
import com.rentwear.rental.cart.CartService;
import com.rentwear.rental.order.dto.CancellationDto;
import com.rentwear.rental.order.dto.CheckoutRequest;
import com.rentwear.rental.order.dto.OrderDto;
import com.rentwear.rental.order.dto.OrderSummaryDto;
import com.rentwear.rental.order.dto.ReorderResult;
import com.rentwear.store.Store;
import com.rentwear.store.StoreRepository;
import com.rentwear.store.StoreStatus;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;

/**
 * Đặt thuê, đơn của tôi, hủy, đặt lại (contract 7). Mọi API gọi expireOverdue() trước
 * (bean riêng, REQUIRES_NEW: commit ngay, trước khi đọc lịch hoặc khóa đơn).
 */
@Service
@RequiredArgsConstructor
public class OrderService {
    static final int MAX_PENDING = 3;
    static final int MAX_LIMIT = 50;
    private static final String OVERLAP_CONSTRAINT = "ex_rental_item_no_overlap";
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");

    private final RentalOrderRepository orderRepository;
    private final CartItemRepository cartItemRepository;
    private final StoreRepository storeRepository;
    private final PaymentRepository paymentRepository;
    private final AvailabilityService availability;
    private final RentalDates rentalDates;
    private final RentalPolicies policies;
    private final OrderExpiryService expiry;
    private final CancellationPolicy cancellationPolicy;
    private final OrderMapper mapper;
    private final CartService cartService;
    private final Clock clock;

    // Danh sách đơn lọc nhiều trạng thái: RentalOrderRepository nằm ngoài phạm vi D3 nên viết JPQL ở đây
    @PersistenceContext
    private EntityManager em;

    /** Checkout đúng 9 bước contract 7.1, một transaction. */
    @Transactional
    public OrderDto checkout(Long userId, String email, CheckoutRequest req) {
        // 1
        expiry.expireOverdue();
        // 2
        long pending = orderRepository.countByUserIdAndStatus(userId, RentalOrderStatus.PENDING_PAYMENT);
        if (pending >= MAX_PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "TOO_MANY_PENDING",
                    "Bạn đang có " + pending + " đơn chờ thanh toán, hãy thanh toán hoặc hủy bớt");
        }
        // 3
        List<CartItem> lines = cartItemRepository.findByIdInAndUserIdOrderByIdAsc(req.cartItemIds(), userId);
        if (lines.size() != req.cartItemIds().size()) {
            throw ApiException.notFound("Không tìm thấy món trong giỏ");
        }
        // 4
        LocalDate start = lines.get(0).getStartDate();
        LocalDate end = lines.get(0).getEndDate();
        if (lines.stream().anyMatch(l -> !l.getStartDate().equals(start) || !l.getEndDate().equals(end))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DATES_MISMATCH",
                    "Các món trong một đơn phải cùng ngày nhận và ngày trả");
        }
        // 5
        int days = rentalDates.validate(start, end);
        for (CartItem l : lines) {
            if (l.getProduct().getStatus() != ProductStatus.ACTIVE) {
                throw new ApiException(HttpStatus.CONFLICT, "PRODUCT_UNAVAILABLE",
                        l.getProduct().getName() + " tạm ngừng cho thuê");
            }
        }
        // 6 + 7: chọn bộ trống, chụp giá hiện tại
        Instant now = Instant.now(clock);
        RentalOrder order = new RentalOrder();
        for (CartItem l : lines) {
            Product p = l.getProduct();
            List<ProductItem> picked = availability.pickFreeItems(p.getId(), l.getSize(), l.getColor(), start, end,
                    l.getQuantity());
            if (picked.size() < l.getQuantity()) {
                throw new ApiException(HttpStatus.CONFLICT, "ITEMS_UNAVAILABLE",
                        p.getName() + " (" + l.getSize() + (l.getColor() == null ? "" : ", " + l.getColor())
                                + ") chỉ còn " + picked.size() + " bộ trống từ " + start.format(DAY_MONTH)
                                + " đến " + end.format(DAY_MONTH));
            }
            for (ProductItem item : picked) {
                order.getItems().add(newItem(order, p, item, start, end, days));
            }
        }
        // Chèn theo id bộ đồ: hai đơn chèn cùng lúc chờ nhau cùng một thứ tự, không deadlock
        order.getItems().sort(Comparator.comparing(i -> i.getProductItem().getId()));

        Store store = storeRepository.findAllByStatusOrderBySortOrderAsc(StoreStatus.ACTIVE).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Không có cửa hàng ACTIVE để nhận đơn"));
        long rentalFee = order.getItems().stream().mapToLong(RentalOrderItem::getRentalFee).sum();
        long deposit = order.getItems().stream().mapToLong(RentalOrderItem::getDepositAmount).sum();
        order.setUserId(userId);
        order.setStore(store);
        order.setChannel(OrderChannel.ONLINE);
        order.setCustomerName(req.customerName());
        order.setCustomerPhone(req.customerPhone());
        order.setCustomerEmail(email);
        order.setNote(req.note());
        order.setStartDate(start);
        order.setEndDate(end);
        order.setRentalDays(days);
        order.setRentalFee(rentalFee);
        order.setDepositAmount(deposit);
        order.setTotalAmount(rentalFee + deposit);
        // 8
        order.setStatus(RentalOrderStatus.PENDING_PAYMENT);
        order.setHoldExpiresAt(now.plus(Duration.ofMinutes(policies.holdMinutes())));
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        try {
            orderRepository.saveAndFlush(order);
        } catch (DataAccessException e) {
            // Người khác vừa giữ cùng bộ (EXCLUDE ở DB). Transaction đã hỏng: chỉ ném lỗi, không chạy thêm SQL
            if (causedBy(e, OVERLAP_CONSTRAINT)) {
                throw new ApiException(HttpStatus.CONFLICT, "ITEMS_UNAVAILABLE",
                        "Đồ vừa có người khác đặt, vui lòng chọn lại");
            }
            throw e;
        }
        // 9
        cartItemRepository.deleteAll(lines);
        return mapper.toDto(order, now);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryDto> list(Long userId, String status, int page, int limit) {
        expiry.expireOverdue();
        List<RentalOrderStatus> statuses = parseStatuses(status);
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        String where = " from RentalOrder o where o.userId = :userId"
                + (statuses.isEmpty() ? "" : " and o.status in :statuses");
        TypedQuery<Long> count = em.createQuery("select count(o)" + where, Long.class);
        TypedQuery<RentalOrder> rows = em.createQuery("select o" + where + " order by o.createdAt desc, o.id desc",
                RentalOrder.class);
        for (TypedQuery<?> q : List.of(count, rows)) {
            q.setParameter("userId", userId);
            if (!statuses.isEmpty()) {
                q.setParameter("statuses", statuses);
            }
        }
        List<RentalOrder> orders = rows.setFirstResult((page - 1) * limit).setMaxResults(limit).getResultList();
        return PageResponse.of(new PageImpl<>(mapper.toSummaries(orders), PageRequest.of(page - 1, limit),
                count.getSingleResult()));
    }

    @Transactional(readOnly = true)
    public OrderDto get(Long userId, Long id) {
        expiry.expireOverdue();
        return mapper.toDto(findMine(userId, id), Instant.now(clock));
    }

    /** POST /api/me/orders/{id}/cancel: khách hủy, tính phí theo CancellationPolicy. */
    @Transactional
    public OrderDto cancelMine(Long userId, Long id, String reason) {
        expiry.expireOverdue();
        RentalOrder order = orderRepository.findWithLockById(id)
                .filter(o -> userId.equals(o.getUserId()))
                .orElseThrow(OrderService::orderNotFound);
        cancel(order, CancelledBy.CUSTOMER, reason, false);
        return mapper.toDto(order, Instant.now(clock));
    }

    /**
     * Hủy đơn đã khóa (findWithLockById). waiveFee = true (nhân viên): đơn PENDING_PAYMENT hoặc CONFIRMED,
     * không phí, không chặn theo ngày nhận, đã thu bao nhiêu hoàn bấy nhiêu. Đơn đã trả → dòng REFUND PENDING.
     * Nhả lịch mọi bộ đồ của đơn.
     */
    public void cancel(RentalOrder order, CancelledBy by, String reason, boolean waiveFee) {
        Instant now = Instant.now(clock);
        RentalOrderStatus status = order.getStatus();
        long fee;
        long refund;
        if (waiveFee) {
            if (status != RentalOrderStatus.PENDING_PAYMENT && status != RentalOrderStatus.CONFIRMED) {
                throw CancellationPolicy.invalidStatus();
            }
            fee = 0;
            refund = status == RentalOrderStatus.CONFIRMED ? order.getTotalAmount() : 0;
        } else {
            CancellationDto c = cancellationPolicy.require(order, now);
            fee = c.cancelFee();
            refund = c.refundAmount();
        }
        order.setStatus(RentalOrderStatus.CANCELLED);
        order.setCancelledAt(now);
        order.setCancelledBy(by);
        order.setCancelReason(reason);
        order.setCancelFee(fee);
        order.setRefundAmount(refund);
        order.setUpdatedAt(now);
        order.getItems().forEach(i -> i.setActive(false));
        if (refund > 0) {
            Payment p = new Payment();
            p.setOrder(order);
            p.setType(PaymentType.REFUND);
            p.setMethod(PaymentMethod.BANK_TRANSFER);
            p.setStatus(PaymentStatus.PENDING);
            p.setAmount(refund);
            p.setCreatedAt(now);
            paymentRepository.save(p);
        }
    }

    /** Đơn hết hạn/đã hủy → đưa các món về giỏ theo luật POST /api/me/cart; món lỗi thì bỏ qua. */
    @Transactional
    public ReorderResult reorder(Long userId, Long id) {
        expiry.expireOverdue();
        RentalOrder order = findMine(userId, id);
        if (order.getStatus() != RentalOrderStatus.EXPIRED && order.getStatus() != RentalOrderStatus.CANCELLED) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_ORDER_STATUS",
                    "Chỉ đặt lại được đơn hết hạn hoặc đã hủy");
        }
        record Line(Long productId, ProductSize size, String color) {
        }
        Map<Line, Integer> lines = new LinkedHashMap<>();
        for (RentalOrderItem i : mapper.sortedItems(order)) {
            lines.merge(new Line(i.getProduct().getId(), i.getSize(), i.getColor()), 1, Integer::sum);
        }
        int added = 0;
        for (Map.Entry<Line, Integer> e : lines.entrySet()) {
            Line l = e.getKey();
            try {
                cartService.addLine(userId, l.productId(), l.size(), l.color(), order.getStartDate(),
                        order.getEndDate(), e.getValue());
                added++;
            } catch (ApiException skipped) {
                // ngày đã quá, hết đồ, sản phẩm ẩn, giỏ đầy... → tính vào skipped
            }
        }
        return new ReorderResult(added, lines.size() - added, cartService.view(userId));
    }

    /** "CANCELLED,EXPIRED" → [CANCELLED, EXPIRED]; trống = tất cả; giá trị lạ → 400. D4 dùng lại. */
    public static List<RentalOrderStatus> parseStatuses(String status) {
        List<RentalOrderStatus> result = new ArrayList<>();
        if (status == null) {
            return result;
        }
        for (String s : status.split(",")) {
            if (s.isBlank()) {
                continue;
            }
            try {
                result.add(RentalOrderStatus.valueOf(s.trim()));
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest("Trạng thái không hợp lệ: " + s.trim());
            }
        }
        return result;
    }

    private RentalOrder findMine(Long userId, Long id) {
        return orderRepository.findById(id)
                .filter(o -> userId.equals(o.getUserId()))
                .orElseThrow(OrderService::orderNotFound);
    }

    private static ApiException orderNotFound() {
        return ApiException.notFound("Không tìm thấy đơn thuê");
    }

    private static RentalOrderItem newItem(RentalOrder order, Product p, ProductItem item, LocalDate start,
            LocalDate end, int days) {
        RentalOrderItem i = new RentalOrderItem();
        i.setOrder(order);
        i.setProduct(p);
        i.setProductItem(item);
        i.setProductName(p.getName());
        i.setSize(item.getSize());
        i.setColor(item.getColor());
        i.setPricePerDay(p.getPricePerDay());
        i.setDepositAmount(p.getDepositAmount());
        i.setRentalFee(p.getPricePerDay() * days);
        i.setStartDate(start);
        i.setEndDate(end);
        i.setActive(true);
        return i;
    }

    private static boolean causedBy(Throwable e, String constraint) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t.getMessage() != null && t.getMessage().contains(constraint)) {
                return true;
            }
        }
        return false;
    }
}
