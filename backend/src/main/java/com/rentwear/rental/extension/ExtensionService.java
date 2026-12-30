package com.rentwear.rental.extension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.notification.AppNotifier;
import com.rentwear.notification.NotificationKind;
import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentRepository;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderItemRepository;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.extension.ExtensionPlanner.Swap;
import com.rentwear.rental.extension.dto.ExtensionOptions;
import com.rentwear.rental.extension.dto.StaffExtensionRequest;
import com.rentwear.rental.order.OrderService;
import com.rentwear.rental.staff.StaffOrderService;
import com.rentwear.rental.staff.dto.StaffOrderDetail;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * Gia hạn thuê (contract Iter4 3.6, 5.6, 10.6). PaymentService gọi vào đây để tạo yêu cầu và áp dụng khi tiền về; không gọi
 * ngược lại (vòng phụ thuộc). Hàm MANDATORY chạy trong transaction của người gọi, hàm còn lại tự mở (xem StaffOrderService).
 */
@Service
@RequiredArgsConstructor
public class ExtensionService {
    /** Số lần chạy cả transaction khi có người giành bộ thay thế (retryable). */
    public static final int APPLY_TRIES = 3;
    static final String TAKEN = "Đồ đã có khách khác đặt trong những ngày gia hạn";
    private static final DateTimeFormatter VN_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");

    private final RentalOrderRepository orderRepository;
    private final RentalOrderItemRepository orderItemRepository;
    private final OrderExtensionRepository extensionRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final ExtensionPlanner planner;
    private final StaffOrderService staffOrders;
    private final RentalDates rentalDates;
    private final RentalPolicies policies;
    private final OrderEventService events;
    private final AppNotifier notifier;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;
    private final Clock clock;

    /** Lập lại kế hoạch sau khi khóa thì thấy đơn chưa khóa: phải chạy lại cả transaction. */
    static class PlanChangedException extends RuntimeException {
        PlanChangedException() {
            super("Có đơn mới giữ lịch trong lúc gia hạn");
        }
    }

    /** Lỗi do tranh chấp với đơn khác. Transaction đã hỏng, chạy lại từ đầu thì có thể được. */
    public static boolean retryable(RuntimeException e) {
        return e instanceof PlanChangedException || e instanceof ConcurrencyFailureException
                || (e instanceof DataAccessException d && OrderService.isOverlap(d));
    }

    // ---------- Xem trước ----------

    public ExtensionOptions options(Long orderId) {
        expiry.expireOverdue();
        return tx.execute(s -> optionsOf(orderRepository.findById(orderId).orElseThrow(ExtensionService::notFound)));
    }

    public ExtensionOptions myOptions(Long userId, Long orderId) {
        expiry.expireOverdue();
        return tx.execute(s -> optionsOf(orderRepository.findById(orderId)
                .filter(o -> userId.equals(o.getUserId()))
                .orElseThrow(ExtensionService::notFound)));
    }

    private ExtensionOptions optionsOf(RentalOrder order) {
        LocalDate end = order.getEndDate();
        String reason = blockedReason(order);
        LocalDate max = end;
        LocalDate last = lastEndDate(order);
        while (reason == null && max.isBefore(last) && planner.plan(order, max.plusDays(1)).isPresent()) {
            max = max.plusDays(1);
        }
        String limit = max.isBefore(last) ? "Từ " + max.plusDays(1).format(DAY_MONTH) + " đồ đã có khách khác đặt"
                : "Thuê tối đa " + policies.maxRentalDays() + " ngày";
        if (reason == null && max.equals(end)) {
            reason = limit;
        }
        return reason == null ? new ExtensionOptions(true, null, end, max, feePerDay(order), limit)
                : new ExtensionOptions(false, reason, end, null, feePerDay(order), null);
    }

    /** Lý do không gia hạn được, chưa xét vướng lịch; null là được. */
    private String blockedReason(RentalOrder order) {
        if (order.getStatus() != RentalOrderStatus.PICKED_UP) {
            return "Chỉ gia hạn được đơn đang thuê";
        }
        if (rentalDates.today().isAfter(order.getEndDate())) {
            return "Đơn đã quá hạn trả";
        }
        return order.getEndDate().isBefore(lastEndDate(order)) ? null
                : "Đơn đã thuê tối đa " + policies.maxRentalDays() + " ngày";
    }

    private LocalDate lastEndDate(RentalOrder order) {
        return order.getStartDate().plusDays(policies.maxRentalDays() - 1L);
    }

    /** Giá ngày lúc đặt của các bộ chưa trả. */
    private static long feePerDay(RentalOrder order) {
        return order.getItems().stream().filter(i -> i.getReturnedAt() == null)
                .mapToLong(RentalOrderItem::getPricePerDay).sum();
    }

    // ---------- Khách tự gia hạn ----------

    /**
     * Khóa đơn, bỏ yêu cầu đang chờ (và khoản của nó), lưu yêu cầu PENDING mới. Chưa đổi ngày trả: đợi tiền về (settle).
     * Người gọi (PaymentService) tạo khoản VNPay trong cùng transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public OrderExtension request(Long userId, Long orderId, LocalDate newEnd) {
        RentalOrder order = orderRepository.findWithLockById(orderId)
                .filter(o -> userId.equals(o.getUserId()))
                .orElseThrow(ExtensionService::notFound);
        ExtensionOptions options = optionsOf(order);
        if (!options.allowed()) {
            throw notAllowed(options.reason());
        }
        requireLater(order, newEnd);
        if (newEnd.isAfter(options.maxEndDate())) {
            throw unavailable(options);
        }
        // Hibernate chèn dòng mới trước khi ghi lệnh sửa: thiếu flush là dính uq_order_extensions_pending
        cancelPending(orderId);
        Instant now = Instant.now(clock);
        OrderExtension e = newExtension(order, newEnd, now);
        e.setExpiresAt(now.plus(Duration.ofMinutes(policies.holdMinutes())));
        return extensionRepository.saveAndFlush(e);
    }

    /** Yêu cầu đang chờ của đơn và khoản của nó → CANCELLED, ghi xuống DB ngay. Đơn phải khóa trước. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelPending(Long orderId) {
        List<OrderExtension> pending = extensionRepository.findByOrderIdAndStatus(orderId, ExtensionStatus.PENDING);
        for (OrderExtension e : pending) {
            e.setStatus(ExtensionStatus.CANCELLED);
            paymentRepository.findByExtensionIdAndStatus(e.getId(), PaymentStatus.PENDING)
                    .forEach(p -> p.setStatus(PaymentStatus.CANCELLED));
        }
        if (!pending.isEmpty()) {
            extensionRepository.flush();
        }
    }

    /**
     * Tiền gia hạn vừa về (đơn đã khóa, khoản đã PAID). Yêu cầu EXPIRED, CANCELLED vẫn xét: khách trả link cũ. Xếp được lịch
     * thì gia hạn, không thì FAILED và thêm khoản hoàn đúng số vừa trả, đơn giữ nguyên.
     * Ném lỗi retryable: người gọi chạy lại cả transaction. giveUp = true: hết lượt thử, ghi FAILED luôn.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void settle(RentalOrder order, OrderExtension e, Payment paid, boolean giveUp) {
        String problem = giveUp ? TAKEN : outdatedReason(order, e);
        if (problem == null && !reschedule(order, e.getNewEndDate(), null)) {
            problem = TAKEN;
        }
        if (problem != null) {
            fail(order, e, paid, problem);
            return;
        }
        e.setStatus(ExtensionStatus.APPLIED);
        e.setAppliedAt(Instant.now(clock));
        // Khách trả link cũ khi đã tạo yêu cầu khác: yêu cầu kia tính theo ngày trả cũ, không còn đúng
        cancelPending(order.getId());
        logExtended(e, " (khách thanh toán online)", null);
    }

    /** Đơn đã khác lúc tạo yêu cầu nên không áp dụng được nữa; null là vẫn đúng. */
    private String outdatedReason(RentalOrder order, OrderExtension e) {
        if (order.getStatus() != RentalOrderStatus.PICKED_UP) {
            return "Đơn không còn đang thuê";
        }
        if (!order.getEndDate().equals(e.getOldEndDate())) {
            return "Ngày trả của đơn đã thay đổi";
        }
        if (e.getNewEndDate().isBefore(rentalDates.today())) {
            return "Đã qua ngày trả mới";
        }
        // Đã trả bớt đồ: phí đã thu tính cho cả bộ không còn thuê
        return fee(order, e.getNewEndDate()) == e.getFee() ? null : "Số bộ đang thuê đã thay đổi";
    }

    private void fail(RentalOrder order, OrderExtension e, Payment paid, String reason) {
        e.setStatus(ExtensionStatus.FAILED);
        e.setFailReason(reason);
        Payment refund = new Payment();
        refund.setOrder(order);
        refund.setType(PaymentType.REFUND);
        refund.setPurpose(PaymentPurpose.OVERPAY_REFUND);
        refund.setMethod(PaymentMethod.BANK_TRANSFER);
        refund.setStatus(PaymentStatus.PENDING);
        refund.setAmount(paid.getAmount());
        refund.setNote("Không gia hạn được: " + reason);
        refund.setCreatedAt(Instant.now(clock));
        paymentRepository.save(refund);
        events.log(order.getId(), OrderEventType.EXTENSION_FAILED, "Khách đã trả " + OrderEventService.vnd(paid.getAmount())
                + " nhưng không gia hạn được tới " + e.getNewEndDate().format(VN_DATE) + ": " + reason
                + ". Chờ hoàn lại", null);
        notifier.publish(NotificationKind.EXTENSION_FAILED, e.getId());
    }

    // ---------- Nhân viên gia hạn tại quầy ----------

    /** Thu tiền và gia hạn trong một transaction; không được thì 409, không lưu gì. */
    public StaffOrderDetail extendAtCounter(Long orderId, Long staffId, StaffExtensionRequest req) {
        expiry.expireOverdue();
        for (int attempt = 1;; attempt++) {
            try {
                return tx.execute(s -> extendNow(orderId, staffId, req));
            } catch (RuntimeException e) {
                if (!retryable(e)) {
                    throw e;
                }
                if (attempt == APPLY_TRIES) {
                    throw new ApiException(HttpStatus.CONFLICT, "EXTENSION_UNAVAILABLE",
                            "Đồ vừa có người khác đặt, vui lòng thử lại");
                }
            }
        }
    }

    private StaffOrderDetail extendNow(Long orderId, Long staffId, StaffExtensionRequest req) {
        RentalOrder order = orderRepository.findWithLockById(orderId).orElseThrow(ExtensionService::notFound);
        LocalDate newEnd = req.newEndDate();
        // Không gọi optionsOf ở đây: nó nạp các đơn sau trước khi khóa
        String reason = blockedReason(order);
        if (reason != null) {
            throw notAllowed(reason);
        }
        requireLater(order, newEnd);
        Instant now = Instant.now(clock);
        OrderExtension e = newExtension(order, newEnd, now);
        if (newEnd.isAfter(lastEndDate(order)) || !reschedule(order, newEnd, staffId)) {
            ExtensionOptions options = optionsOf(order);
            throw options.allowed() ? unavailable(options) : notAllowed(options.reason());
        }
        cancelPending(orderId);
        User staff = userRepository.getReferenceById(staffId);
        e.setStatus(ExtensionStatus.APPLIED);
        e.setAppliedAt(now);
        e.setCreatedBy(staff);
        extensionRepository.saveAndFlush(e);

        PaymentMethod method = PaymentMethod.valueOf(req.payment().method());
        Payment p = new Payment();
        p.setOrder(order);
        p.setExtension(e);
        p.setType(PaymentType.CHARGE);
        p.setPurpose(PaymentPurpose.EXTENSION);
        p.setMethod(method);
        p.setStatus(PaymentStatus.PAID);
        p.setAmount(e.getFee());
        p.setReference(req.payment().reference());
        p.setNote(req.payment().note());
        p.setPaidAt(now);
        p.setCreatedBy(staff);
        p.setProcessedBy(staff);
        p.setCreatedAt(now);
        paymentRepository.save(p);
        logExtended(e, method == PaymentMethod.CASH ? " tiền mặt" : " chuyển khoản", staffId);
        return staffOrders.detail(order);
    }

    // ---------- Dùng chung ----------

    /**
     * Đổi bộ cho các đơn sau rồi dời ngày trả của đơn đã khóa. Đúng thứ tự: khóa các đơn sau theo id tăng dần → lập lại kế
     * hoạch → đổi bộ → flush → dời ngày → flush (dời ngày trước thì EXCLUDE ở DB báo lỗi). false: không xếp được, chưa đổi gì.
     */
    // ponytail: không khóa bộ thay thế (như ItemReassignService): bộ vừa bị chuyển sang sửa đúng lúc này vẫn có thể được
    // chọn, lúc giao đồ ITEM_NOT_READY sẽ chặn. Cần chặt hơn thì khóa bộ sau khi khóa đơn
    private boolean reschedule(RentalOrder order, LocalDate newEnd, Long actorId) {
        // Chỉ lấy id: đơn sau phải được nạp lần đầu bằng findWithLockById, không thì Hibernate giữ dữ liệu cũ
        List<Long> laterIds = orderItemRepository.findExtensionBlockingOrderIds(order.getId(), newEnd);
        laterIds.forEach(orderRepository::findWithLockById);
        Optional<List<Swap>> plan = planner.plan(order, newEnd);
        if (plan.isEmpty()) {
            return false;
        }
        if (plan.get().stream().anyMatch(s -> !laterIds.contains(s.line().getOrder().getId()))) {
            throw new PlanChangedException();
        }
        for (Swap s : plan.get()) {
            String from = s.line().getProductItem().getCode();
            s.line().setProductItem(s.to());
            events.log(s.line().getOrder().getId(), OrderEventType.ITEM_SWAPPED, "Đổi " + from + " → " + s.to().getCode(),
                    actorId);
        }
        orderItemRepository.flush();

        long fee = fee(order, newEnd);
        int extraDays = extraDays(order, newEnd);
        for (RentalOrderItem i : order.getItems()) {
            if (i.getReturnedAt() == null) {
                i.setEndDate(newEnd);
                i.setRentalFee(i.getRentalFee() + i.getPricePerDay() * extraDays);
            }
        }
        order.setEndDate(newEnd);
        order.setRentalDays(order.getRentalDays() + extraDays);
        order.setRentalFee(order.getRentalFee() + fee);
        order.setTotalAmount(order.getTotalAmount() + fee);
        order.setOverdueSince(null);
        order.setUpdatedAt(Instant.now(clock));
        orderRepository.flush();
        return true;
    }

    private static OrderExtension newExtension(RentalOrder order, LocalDate newEnd, Instant now) {
        OrderExtension e = new OrderExtension();
        e.setOrder(order);
        e.setOldEndDate(order.getEndDate());
        e.setNewEndDate(newEnd);
        e.setFee(fee(order, newEnd));
        e.setCreatedAt(now);
        return e;
    }

    private void logExtended(OrderExtension e, String how, Long actorId) {
        events.log(e.getOrder().getId(), OrderEventType.EXTENDED, "Gia hạn từ " + e.getOldEndDate().format(VN_DATE) + " tới "
                + e.getNewEndDate().format(VN_DATE) + ", thu " + OrderEventService.vnd(e.getFee()) + how, actorId);
        notifier.publish(NotificationKind.ORDER_EXTENDED, e.getId());
    }

    private static int extraDays(RentalOrder order, LocalDate newEnd) {
        return (int) ChronoUnit.DAYS.between(order.getEndDate(), newEnd);
    }

    private static long fee(RentalOrder order, LocalDate newEnd) {
        return feePerDay(order) * extraDays(order, newEnd);
    }

    private static void requireLater(RentalOrder order, LocalDate newEnd) {
        if (!newEnd.isAfter(order.getEndDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATES",
                    "Ngày trả mới phải sau ngày trả hiện tại (" + order.getEndDate().format(VN_DATE) + ")");
        }
    }

    private static ApiException notAllowed(String reason) {
        return new ApiException(HttpStatus.CONFLICT, "EXTENSION_NOT_ALLOWED", reason);
    }

    private static ApiException unavailable(ExtensionOptions options) {
        return new ApiException(HttpStatus.CONFLICT, "EXTENSION_UNAVAILABLE",
                "Chỉ gia hạn được tới " + options.maxEndDate().format(VN_DATE));
    }

    private static ApiException notFound() {
        return ApiException.notFound("Không tìm thấy đơn thuê");
    }
}
