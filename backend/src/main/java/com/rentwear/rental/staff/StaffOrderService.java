package com.rentwear.rental.staff;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.job.JobRunner;
import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.event.OrderEvent;
import com.rentwear.rental.event.dto.OrderEventDto;
import com.rentwear.rental.ops.ReturnFees;
import com.rentwear.rental.ops.dto.SettlementDto;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.rental.order.OrderService;
import com.rentwear.rental.order.dto.OrderItemDto;
import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;
import com.rentwear.rental.staff.dto.PaymentRowDto;
import com.rentwear.rental.staff.dto.StaffOrderDetail;
import com.rentwear.rental.staff.dto.StaffOrderRow;
import com.rentwear.store.StoreDto;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

/**
 * API nhân viên: đơn thuê (contract 9). Không có @Transactional: expireOverdue() cần kết nối DB riêng, gọi khi
 * đang giữ một kết nối dễ làm cạn pool. Gọi nó trước, phần còn lại chạy trong TransactionTemplate.
 */
@Service
@RequiredArgsConstructor
public class StaffOrderService {
    static final int MAX_LIMIT = 100;

    private final RentalOrderRepository orderRepository;
    private final UserRepository userRepository;
    private final OrderService orderService;
    private final OrderMapper mapper;
    private final OrderExpiryService expiry;
    private final JobRunner jobRunner;
    private final TransactionTemplate tx;
    private final EntityManager em;
    private final Clock clock;

    public PageResponse<StaffOrderRow> list(String q, String status, LocalDate from, LocalDate to, String sort,
            int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.badRequest("Ngày bắt đầu lọc phải trước hoặc bằng ngày kết thúc");
        }
        Sort order = switch (sort == null ? "newest" : sort) {
            case "newest" -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
            case "pickup" -> Sort.by("startDate", "id");
            default -> throw ApiException.badRequest("sort phải là newest hoặc pickup");
        };
        List<Specification<RentalOrder>> specs = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            specs.add(StaffOrderSpecs.matches(q.trim()));
        }
        List<RentalOrderStatus> statuses = OrderService.parseStatuses(status);
        if (!statuses.isEmpty()) {
            specs.add(StaffOrderSpecs.statusIn(statuses));
        }
        if (from != null) {
            specs.add(StaffOrderSpecs.startFrom(from));
        }
        if (to != null) {
            specs.add(StaffOrderSpecs.startTo(to));
        }
        // Trước khi mở transaction. Nhóm job có hết hạn đơn, nhưng thường bị bỏ qua (vừa chạy) nên vẫn gọi expireOverdue
        jobRunner.runIfStale();
        expiry.expireOverdue();
        LocalDate today = LocalDate.now(clock);
        return tx.execute(s -> PageResponse.of(orderRepository
                .findAll(Specification.allOf(specs), PageRequest.of(page - 1, limit, order))
                .map(o -> StaffOrderRow.from(o, today))));
    }

    public StaffOrderDetail get(Long id) {
        expiry.expireOverdue();
        return tx.execute(s -> detail(orderRepository.findById(id).orElseThrow(StaffOrderService::notFound)));
    }

    /** 9.3 */
    public StaffOrderDetail confirmPayment(Long id, Long staffId, ConfirmPaymentRequest req) {
        expiry.expireOverdue();
        return tx.execute(s -> {
            RentalOrder order = orderRepository.findWithLockById(id).orElseThrow(StaffOrderService::notFound);
            collectPayment(order, staffId, req);
            return detail(order);
        });
    }

    /**
     * Ghi khoản thu CASH/BANK_TRANSFER của nhân viên rồi markPaid; payment VNPay đang chờ → CANCELLED.
     * Đơn trả khi nhận đồ: dùng lại khoản CASH PENDING tạo lúc khách chọn, không thêm dòng mới.
     * Gọi trong transaction đã khóa đơn (findWithLockById): xác nhận thu tiền (9.3) và giao đồ (Iter3 5.1).
     */
    public void collectPayment(RentalOrder order, Long staffId, ConfirmPaymentRequest req) {
        if (!canConfirmPayment(order)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_ORDER_STATUS",
                    "Chỉ xác nhận thu tiền được đơn chờ thanh toán, hết hạn hoặc trả khi nhận đồ chưa thu");
        }
        List<Payment> existing = payments(order.getId());
        // Không gọi VNPay: khách lỡ trả sau đó thì IPN ghi trả thừa (markPaid). PAYOS còn trong dữ liệu mẫu V17
        existing.stream()
                .filter(p -> (p.getMethod() == PaymentMethod.VNPAY || p.getMethod() == PaymentMethod.PAYOS)
                        && p.getStatus() == PaymentStatus.PENDING)
                .forEach(p -> p.setStatus(PaymentStatus.CANCELLED));
        Payment p = existing.stream()
                .filter(x -> order.isAwaitingPickupPayment() && x.getType() == PaymentType.CHARGE
                        && x.getMethod() == PaymentMethod.CASH && x.getStatus() == PaymentStatus.PENDING)
                .findFirst()
                .orElseGet(() -> newCharge(order));
        p.setMethod(PaymentMethod.valueOf(req.method()));
        p.setReference(req.reference());
        p.setNote(req.note());
        p.setCreatedBy(userRepository.getReferenceById(staffId));
        orderService.markPaid(order.getId(), p, true);
    }

    private Payment newCharge(RentalOrder order) {
        Payment p = new Payment();
        p.setOrder(order);
        p.setType(PaymentType.CHARGE);
        p.setPurpose(PaymentPurpose.RENTAL);
        p.setAmount(order.getTotalAmount());
        p.setStatus(PaymentStatus.PENDING);
        p.setCreatedAt(Instant.now(clock));
        return p;
    }

    private static boolean canConfirmPayment(RentalOrder o) {
        return o.getStatus() == RentalOrderStatus.PENDING_PAYMENT || o.getStatus() == RentalOrderStatus.EXPIRED
                || o.isAwaitingPickupPayment();
    }

    /** 9.4: không tính phí, đã thu bao nhiêu hoàn bấy nhiêu (OrderService.cancel với waiveFee). */
    public StaffOrderDetail cancel(Long id, Long staffId, String reason) {
        expiry.expireOverdue();
        return tx.execute(s -> {
            RentalOrder order = orderRepository.findWithLockById(id).orElseThrow(StaffOrderService::notFound);
            orderService.cancel(order, CancelledBy.STAFF, reason, true, staffId);
            return detail(order);
        });
    }

    private List<Payment> payments(Long orderId) {
        return em.createQuery("select p from Payment p left join fetch p.createdBy left join fetch p.processedBy "
                + "where p.order.id = :orderId order by p.createdAt, p.id", Payment.class)
                .setParameter("orderId", orderId)
                .getResultList();
    }

    private List<OrderEvent> events(Long orderId) {
        return em.createQuery("select e from OrderEvent e left join fetch e.actor where e.orderId = :orderId "
                + "order by e.createdAt, e.id", OrderEvent.class)
                .setParameter("orderId", orderId)
                .getResultList();
    }

    /** Gọi trong transaction. Giao đồ, đổi bộ, trả đồ (rental.ops) cũng trả về object này. */
    public StaffOrderDetail detail(RentalOrder o) {
        RentalOrderStatus st = o.getStatus();
        List<RentalOrderItem> items = mapper.sortedItems(o);
        Map<Long, String> thumbs = mapper.thumbnails(items.stream().map(i -> i.getProduct().getId()).distinct().toList());
        List<StaffOrderDetail.Item> itemRows = items.stream().map(i -> {
            OrderItemDto d = mapper.toItemDto(i, thumbs);
            ProductItem item = i.getProductItem();
            return new StaffOrderDetail.Item(d.id(), d.productId(), d.productSlug(), d.productName(),
                    d.thumbnailUrl(), d.size(), d.color(), d.pricePerDay(), d.depositAmount(), d.rentalFee(),
                    d.returnedAt(), d.returnCondition(), d.lateDays(), d.lateFee(), d.damageFee(), d.inspectionNote(),
                    item.getId(), item.getCode(), item.getStatus(), i.getActive(),
                    st == RentalOrderStatus.CONFIRMED && i.getReturnedAt() == null,
                    item.getStatus() == ProductItemStatus.AVAILABLE);
        }).toList();
        LocalDate today = LocalDate.now(clock);
        int lateDays = ReturnFees.lateDays(o, today);
        return new StaffOrderDetail(o.getId(), OrderCodes.format(o.getId()), st, o.getChannel(),
                StoreDto.from(o.getStore()), o.getStartDate(), o.getEndDate(), o.getRentalDays(),
                o.getUserId(), o.getCustomerName(), o.getCustomerPhone(), o.getCustomerEmail(), o.getNote(),
                o.getRentalFee(), o.getVoucherCode(), o.getDiscountAmount(), o.getDepositAmount(), o.getTotalAmount(),
                o.getHoldExpiresAt(), o.isPayOnPickup(), o.getPaidAt(), o.getCreatedAt(),
                o.getCancelledAt(), o.getCancelledBy(), o.getCancelReason(), o.getCancelFee(), o.getRefundAmount(),
                o.getPickedUpAt(), o.getReturnedAt(), o.getCompletedAt(), lateDays > 0, lateDays,
                o.getLateFee(), o.getDamageFee(), o.getDepositRefund(), o.getExtraCharge(),
                name(o.getCreatedBy()), name(o.getPickedUpBy()),
                itemRows, payments(o.getId()).stream().map(PaymentRowDto::from).toList(),
                canConfirmPayment(o),
                st == RentalOrderStatus.PENDING_PAYMENT || st == RentalOrderStatus.CONFIRMED,
                st == RentalOrderStatus.CONFIRMED && !today.isBefore(o.getStartDate()) && !today.isAfter(o.getEndDate()),
                o.isAwaitingPickupPayment(), st == RentalOrderStatus.PICKED_UP,
                events(o.getId()).stream().map(OrderEventDto::from).toList(), SettlementDto.from(o),
                mapper.canExtend(o, today), mapper.extensions(o.getId()));
    }

    private static String name(User u) {
        return u == null ? null : u.getFullName();
    }

    private static ApiException notFound() {
        return ApiException.notFound("Không tìm thấy đơn thuê");
    }
}
