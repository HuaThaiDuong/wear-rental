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
import java.util.stream.Collectors;

import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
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

import lombok.RequiredArgsConstructor;

/**
 * Đặt thuê, đơn của tôi, hủy, đặt lại (contract 7). Mọi API gọi expireOverdue() trước
 * (bean riêng, REQUIRES_NEW: commit ngay, trước khi đọc lịch hoặc khóa đơn).
 */
@Service
@RequiredArgsConstructor
public class OrderService {
    static final int MAX_PENDING = 3;
    static final int MAX_PAY_ON_PICKUP = 2;
    static final int MAX_LIMIT = 50;
    private static final String OVERLAP_CONSTRAINT = "ex_rental_item_no_overlap";
    static final String LATE_PAYMENT_REASON = "Thanh toán sau khi hết giờ giữ đồ, đồ đã có người khác đặt";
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
        List<Specification<RentalOrder>> specs = new ArrayList<>();
        specs.add((root, query, cb) -> cb.equal(root.get("userId"), userId));
        if (!statuses.isEmpty()) {
            specs.add((root, query, cb) -> root.get("status").in(statuses));
        }
        Page<RentalOrder> orders = orderRepository.findAll(Specification.allOf(specs),
                PageRequest.of(page - 1, limit, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return PageResponse.of(new PageImpl<>(mapper.toSummaries(orders.getContent()), orders.getPageable(),
                orders.getTotalElements()));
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
     * POST /api/me/orders/{id}/pay-on-pickup: khách chọn trả khi nhận đồ (COD). Đơn PENDING_PAYMENT còn hạn →
     * CONFIRMED, bỏ link VNPay đang chờ, ghi khoản CASH PENDING để nhân viên thu sau (9.3). paidAt vẫn null.
     */
    @Transactional
    public OrderDto payOnPickup(Long userId, Long id) {
        expiry.expireOverdue();
        RentalOrder order = orderRepository.findWithLockById(id)
                .filter(o -> userId.equals(o.getUserId()))
                .orElseThrow(OrderService::orderNotFound);
        Instant now = Instant.now(clock);
        if (!OrderMapper.canPay(order, now)) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_PAYABLE", "Đơn không còn chờ thanh toán");
        }
        // ponytail: đếm không khóa (như MAX_PENDING), hai đơn chọn COD đúng cùng lúc có thể lọt thành 3;
        // cần chặt thì khóa dòng users trước khi đếm
        long unpaid = orderRepository.countByUserIdAndStatusAndPayOnPickupTrueAndPaidAtIsNull(userId,
                RentalOrderStatus.CONFIRMED);
        if (unpaid >= MAX_PAY_ON_PICKUP) {
            throw new ApiException(HttpStatus.CONFLICT, "TOO_MANY_PAY_ON_PICKUP", "Bạn đang có " + unpaid
                    + " đơn chưa thanh toán, hãy thanh toán hoặc hủy bớt trước khi chọn trả khi nhận đồ");
        }
        cancelPendingPayments(order);
        Payment p = new Payment();
        p.setOrder(order);
        p.setType(PaymentType.CHARGE);
        p.setMethod(PaymentMethod.CASH);
        p.setStatus(PaymentStatus.PENDING);
        p.setAmount(order.getTotalAmount());
        p.setNote("Thanh toán khi nhận đồ");
        p.setCreatedAt(now);
        paymentRepository.save(p);
        order.setStatus(RentalOrderStatus.CONFIRMED);
        order.setPayOnPickup(true);
        order.setHoldExpiresAt(null);
        order.setUpdatedAt(now);
        addRentCount(order, 1);
        return mapper.toDto(order, now);
    }

    /** Khoản đang chờ của đơn (link VNPay, CASH trả khi nhận đồ) → CANCELLED. Không gọi VNPay. */
    private void cancelPendingPayments(RentalOrder order) {
        paymentRepository.findByOrderIdAndStatus(order.getId(), PaymentStatus.PENDING)
                .forEach(p -> p.setStatus(PaymentStatus.CANCELLED));
    }

    /**
     * Hủy đơn đã khóa (findWithLockById). waiveFee = true (nhân viên): đơn PENDING_PAYMENT hoặc CONFIRMED,
     * không phí, không chặn theo ngày nhận, đã thu bao nhiêu hoàn bấy nhiêu. Đơn đã trả → dòng REFUND PENDING.
     * Đơn chưa thu đồng nào (đang chờ thanh toán, trả khi nhận đồ) → hoàn 0, khoản đang chờ → CANCELLED.
     * Nhả lịch mọi bộ đồ của đơn; đơn CONFIRMED thì rentCount −1 mỗi bộ (khách lẫn nhân viên hủy).
     */
    public void cancel(RentalOrder order, CancelledBy by, String reason, boolean waiveFee) {
        Instant now = Instant.now(clock);
        RentalOrderStatus status = order.getStatus();
        boolean unpaid = status == RentalOrderStatus.PENDING_PAYMENT || order.isAwaitingPickupPayment();
        long fee;
        long refund;
        if (waiveFee) {
            if (status != RentalOrderStatus.PENDING_PAYMENT && status != RentalOrderStatus.CONFIRMED) {
                throw CancellationPolicy.invalidStatus();
            }
            fee = 0;
            refund = unpaid ? 0 : order.getTotalAmount();
        } else {
            CancellationDto c = cancellationPolicy.require(order, now);
            fee = c.cancelFee();
            refund = c.refundAmount();
        }
        if (status == RentalOrderStatus.CONFIRMED) {
            addRentCount(order, -1);
        }
        if (unpaid) {
            // Khách lỡ trả link VNPay cũ sau đó thì markPaid ghi trả thừa
            cancelPendingPayments(order);
        }
        close(order, by, reason, fee, refund, now);
    }

    /**
     * Ghi nhận một khoản thu (nhân viên 9.3, VNPay 8.3/8.4). Khóa đơn; payment đã PAID thì không làm gì.
     * Gọi lặp (IPN gửi lại) an toàn: trạng thái đơn xét sau khi khóa nên đơn chỉ chuyển trạng thái một lần.
     * Đơn PENDING_PAYMENT → CONFIRMED. Đơn EXPIRED: mọi bộ còn trống (isItemFree, bỏ qua chính đơn này) thì bật lại
     * lịch rồi CONFIRMED; không còn thì failIfTaken (nhân viên) → 409 ITEMS_UNAVAILABLE, ngược lại (VNPay) đơn
     * CANCELLED bởi SYSTEM kèm REFUND toàn bộ số đã trả. Đơn trả khi nhận đồ chưa thu: đây là tiền của đơn (nhân viên
     * thu, hoặc khách vẫn trả link VNPay cũ) → ghi paidAt, khoản CASH còn chờ → CANCELLED, không phải trả thừa.
     * Trạng thái khác (đơn đã được nhân viên thu tiền, đã hủy...):
     * payment vẫn PAID, đơn giữ nguyên, thêm REFUND PENDING bằng số vừa thu (trả thừa, Iter3 hoàn).
     * Nhân viên (9.3) không vào nhánh trả thừa vì confirmPayment chặn trạng thái trước khi gọi.
     */
    @Transactional
    public RentalOrder markPaid(Long orderId, Payment payment, boolean failIfTaken) {
        RentalOrder order = orderRepository.findWithLockById(orderId).orElseThrow(OrderService::orderNotFound);
        if (payment.getStatus() == PaymentStatus.PAID) {
            return order;
        }
        Instant now = Instant.now(clock);
        RentalOrderStatus status = order.getStatus();
        // Kiểm tra trước rồi mới bật active: bật trước thì EXCLUDE báo lỗi làm hỏng transaction
        boolean taken = status == RentalOrderStatus.EXPIRED && !order.getItems().stream()
                .allMatch(i -> availability.isItemFree(i.getProductItem().getId(), order.getStartDate(),
                        order.getEndDate(), orderId));
        if (taken && failIfTaken) {
            throw new ApiException(HttpStatus.CONFLICT, "ITEMS_UNAVAILABLE", "Đồ của đơn này đã có người khác đặt");
        }
        payment.setStatus(PaymentStatus.PAID);
        payment.setPaidAt(now);
        paymentRepository.save(payment);
        if (taken) {
            close(order, CancelledBy.SYSTEM, LATE_PAYMENT_REASON, 0, payment.getAmount(), now);
            return order;
        }
        if (order.isAwaitingPickupPayment()) {
            cancelPendingPayments(order);
            order.setPaidAt(now);
            order.setUpdatedAt(now);
            return order;
        }
        if (status != RentalOrderStatus.PENDING_PAYMENT && status != RentalOrderStatus.EXPIRED) {
            addRefund(order, payment.getAmount(), "Khách thanh toán VNPay khi đơn đã " + doneLabel(status), now);
            return order;
        }
        order.getItems().forEach(i -> i.setActive(true));
        order.setStatus(RentalOrderStatus.CONFIRMED);
        order.setPaidAt(now);
        order.setHoldExpiresAt(null);
        order.setUpdatedAt(now);
        addRentCount(order, 1);
        try {
            orderRepository.flush();
        } catch (DataAccessException e) {
            // Có người giữ bộ đồ ngay sau isItemFree. Transaction đã hỏng: chỉ ném lỗi (VNPay sẽ gọi lại IPN)
            if (causedBy(e, OVERLAP_CONSTRAINT)) {
                throw new ApiException(HttpStatus.CONFLICT, "ITEMS_UNAVAILABLE", "Đồ của đơn này đã có người khác đặt");
            }
            throw e;
        }
        return order;
    }

    /** rentCount mỗi sản phẩm += delta × số bộ của đơn, không xuống dưới 0. */
    private static void addRentCount(RentalOrder order, int delta) {
        // ponytail: đọc-sửa-ghi trên entity, hai đơn cùng sản phẩm xác nhận đồng thời có thể mất một lần đếm;
        // cần chính xác thì đổi sang UPDATE products SET rent_count = rent_count + :n
        Map<Product, Long> perProduct = order.getItems().stream()
                .collect(Collectors.groupingBy(RentalOrderItem::getProduct, Collectors.counting()));
        perProduct.forEach((p, n) -> p.setRentCount((int) Math.max(0, p.getRentCount() + delta * n)));
    }

    /** Đơn → CANCELLED, nhả lịch mọi bộ; refund > 0 thì thêm dòng REFUND PENDING. */
    private void close(RentalOrder order, CancelledBy by, String reason, long fee, long refund, Instant now) {
        order.setStatus(RentalOrderStatus.CANCELLED);
        order.setCancelledAt(now);
        order.setCancelledBy(by);
        order.setCancelReason(reason);
        order.setCancelFee(fee);
        order.setRefundAmount(refund);
        order.setUpdatedAt(now);
        order.getItems().forEach(i -> i.setActive(false));
        if (refund > 0) {
            addRefund(order, refund, null, now);
        }
    }

    /** Dòng REFUND BANK_TRANSFER PENDING, Iter3 (Payment List) chuyển tiền. */
    private void addRefund(RentalOrder order, long amount, String note, Instant now) {
        Payment p = new Payment();
        p.setOrder(order);
        p.setType(PaymentType.REFUND);
        p.setMethod(PaymentMethod.BANK_TRANSFER);
        p.setStatus(PaymentStatus.PENDING);
        p.setAmount(amount);
        p.setNote(note);
        p.setCreatedAt(now);
        paymentRepository.save(p);
    }

    /** "Khách thanh toán VNPay khi đơn đã ..." */
    private static String doneLabel(RentalOrderStatus status) {
        return switch (status) {
            case CONFIRMED -> "xác nhận";
            case CANCELLED -> "hủy";
            case PICKED_UP -> "giao đồ";
            case RETURNED -> "trả đồ";
            case COMPLETED -> "hoàn tất";
            default -> status.name();
        };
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
