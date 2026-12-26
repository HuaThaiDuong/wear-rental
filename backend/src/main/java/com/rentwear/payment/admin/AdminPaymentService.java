package com.rentwear.payment.admin;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.payment.admin.dto.PaymentListRow;
import com.rentwear.payment.admin.dto.PaymentPage;
import com.rentwear.payment.admin.dto.PaymentSummary;
import com.rentwear.payment.admin.dto.ProcessPaymentRequest;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.ops.OrderSettlementService;
import com.rentwear.rental.staff.StaffOrderService;
import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;
import com.rentwear.user.UserRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;

/** Payment List của admin (contract Iter3 6.3). Không có @Transactional: xem StaffOrderService. */
@Service
@RequiredArgsConstructor
public class AdminPaymentService {
    static final int MAX_LIMIT = 100;
    static final int MAX_Q = 100;

    private final AdminPaymentRepository repository;
    private final RentalOrderRepository orderRepository;
    private final UserRepository userRepository;
    private final StaffOrderService staffOrders;
    private final OrderSettlementService settlement;
    private final OrderEventService events;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;
    private final EntityManager em;
    private final Clock clock;

    public PaymentPage list(PaymentType type, PaymentMethod method, PaymentStatus status, PaymentPurpose purpose,
            LocalDate from, LocalDate to, String q, int page, int limit) {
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
        Specification<Payment> filter = Specification.allOf(AdminPaymentSpecs.is("type", type),
                AdminPaymentSpecs.is("method", method), AdminPaymentSpecs.is("purpose", purpose),
                AdminPaymentSpecs.createdFrom(from), AdminPaymentSpecs.createdTo(to));
        Specification<Payment> spec = q == null || q.isBlank() ? filter
                : filter.and(AdminPaymentSpecs.matches(q.trim()));
        // Khoản VNPay của đơn hết giờ giữ đồ không còn là "đang chờ"
        expiry.expireOverdue();
        return tx.execute(s -> PaymentPage.of(PageResponse.of(repository
                .findAll(spec.and(AdminPaymentSpecs.is("status", status)), PageRequest.of(page - 1, limit,
                        Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))))
                .map(PaymentListRow::from)), summary(spec)));
    }

    private PaymentSummary summary(Specification<Payment> spec) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<PaymentSummary.Group> query = cb.createQuery(PaymentSummary.Group.class);
        Root<Payment> p = query.from(Payment.class);
        query.select(cb.construct(PaymentSummary.Group.class, p.get("type"), p.get("status"),
                cb.sum(p.<Long>get("amount")), cb.count(p)));
        Predicate where = spec.toPredicate(p, query, cb);
        if (where != null) {
            query.where(where);
        }
        return PaymentSummary.of(em.createQuery(query.groupBy(p.get("type"), p.get("status"))).getResultList());
    }

    /** Admin đã hoàn/đã thu xong một khoản đang chờ. Khoản quyết toán cuối cùng xong thì đơn COMPLETED. */
    public PaymentListRow process(Long id, Long adminId, ProcessPaymentRequest req) {
        return tx.execute(s -> {
            // Khóa đơn trước, khoản sau: cùng thứ tự với hủy đơn, thu tiền
            Long orderId = repository.findOrderId(id).orElseThrow(AdminPaymentService::notFound);
            RentalOrder order = orderRepository.findWithLockById(orderId).orElseThrow(AdminPaymentService::notFound);
            Payment p = repository.findWithLockById(id).orElseThrow(AdminPaymentService::notFound);
            if (p.getStatus() != PaymentStatus.PENDING) {
                throw notProcessable("Khoản này đã được xử lý hoặc không còn chờ");
            }
            if (p.getMethod() != PaymentMethod.CASH && p.getMethod() != PaymentMethod.BANK_TRANSFER) {
                throw notProcessable("Khoản khách đang thanh toán online, không xử lý tay được");
            }
            if (p.getPurpose() == PaymentPurpose.RENTAL) {
                // Tiền đơn trả khi nhận đồ: như nhân viên thu ở trang đơn (ghi cả paidAt của đơn và event)
                staffOrders.collectPayment(order, adminId,
                        new ConfirmPaymentRequest(req.method(), req.reference(), req.note()));
            } else {
                p.setMethod(PaymentMethod.valueOf(req.method()));
                p.setReference(req.reference());
                // Không nhập thì giữ ghi chú có sẵn (lý do hoàn tiền trả thừa)
                if (req.note() != null) {
                    p.setNote(req.note());
                }
                p.setStatus(PaymentStatus.PAID);
                p.setPaidAt(Instant.now(clock));
                boolean refund = p.getType() == PaymentType.REFUND;
                events.log(orderId, refund ? OrderEventType.REFUND_PROCESSED : OrderEventType.EXTRA_FEE_COLLECTED,
                        label(p.getPurpose()) + " " + OrderEventService.vnd(p.getAmount())
                                + (p.getMethod() == PaymentMethod.CASH ? " tiền mặt" : " chuyển khoản"), adminId);
            }
            p.setProcessedBy(userRepository.getReferenceById(adminId));
            settlement.tryComplete(orderId, adminId);
            return PaymentListRow.from(p);
        });
    }

    private static String label(PaymentPurpose purpose) {
        return switch (purpose) {
            case DEPOSIT_REFUND -> "Hoàn cọc";
            case CANCEL_REFUND -> "Hoàn tiền hủy";
            case OVERPAY_REFUND -> "Hoàn tiền trả thừa";
            case EXTENSION -> "Tiền gia hạn";
            case EXTRA_FEE, RENTAL -> "Thu thêm";
        };
    }

    private static ApiException notProcessable(String message) {
        return new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_PROCESSABLE", message);
    }

    private static ApiException notFound() {
        return ApiException.notFound("Không tìm thấy khoản thanh toán");
    }
}
