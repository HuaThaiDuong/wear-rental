package com.rentwear.rental.ops;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.common.ApiException;
import com.rentwear.payment.Payment;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.payment.PaymentPurpose;
import com.rentwear.payment.PaymentRepository;
import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.ops.dto.SettlementDto;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

import lombok.RequiredArgsConstructor;

/** Quyết toán cọc khi bộ cuối cùng được trả (contract Iter3 3.5). Gọi trong transaction của người gọi. */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class OrderSettlementService {
    private static final List<PaymentPurpose> SETTLEMENT =
            List.of(PaymentPurpose.DEPOSIT_REFUND, PaymentPurpose.EXTRA_FEE);

    private final RentalOrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final OrderEventService events;
    private final Clock clock;

    /** Hoàn/thu ngay tại quầy. */
    public record SettleNow(PaymentMethod method, String reference) {
    }

    /**
     * Đơn đã khóa, mọi dòng đã ghi phí: tính quyết toán, tạo khoản hoàn cọc/thu thêm, chuyển RETURNED hoặc COMPLETED.
     * settleNow = null: để khoản PENDING cho admin xử lý ở Payment List.
     */
    public void settle(RentalOrder order, Long actorId, SettleNow settleNow) {
        Instant now = Instant.now(clock);
        SettlementDto s = SettlementDto.of(order.getDepositAmount(), sum(order, RentalOrderItem::getLateFee),
                sum(order, RentalOrderItem::getDamageFee));
        long depositRefund = s.depositRefund();
        long extraCharge = s.extraCharge();
        order.setLateFee(s.lateFee());
        order.setDamageFee(s.damageFee());
        order.setDepositRefund(depositRefund);
        order.setExtraCharge(extraCharge);
        order.setReturnedAt(now);
        order.setStatus(RentalOrderStatus.RETURNED);
        order.setUpdatedAt(now);
        events.log(order.getId(), OrderEventType.RETURNED, "Đã trả đủ đồ: phí trễ " + OrderEventService.vnd(s.lateFee())
                + ", phí hư hỏng " + OrderEventService.vnd(s.damageFee())
                + (extraCharge > 0 ? ", thu thêm " + OrderEventService.vnd(extraCharge)
                        : ", hoàn cọc " + OrderEventService.vnd(depositRefund)), actorId);
        if (depositRefund > 0) {
            addPayment(order, PaymentType.REFUND, PaymentPurpose.DEPOSIT_REFUND, PaymentMethod.BANK_TRANSFER,
                    depositRefund, actorId, settleNow, now);
        }
        if (extraCharge > 0) {
            addPayment(order, PaymentType.CHARGE, PaymentPurpose.EXTRA_FEE, PaymentMethod.CASH, extraCharge, actorId,
                    settleNow, now);
        }
        // Phí đúng bằng cọc thì không có khoản nào phải chờ
        if ((depositRefund == 0 && extraCharge == 0) || settleNow != null) {
            complete(order, actorId, now);
        }
    }

    /**
     * Đơn RETURNED và không còn khoản DEPOSIT_REFUND/EXTRA_FEE PENDING → COMPLETED. Gọi sau khi đã xử lý khoản, trong
     * transaction đã khóa đơn bằng findWithLockById từ đầu. Trả true nếu vừa chuyển COMPLETED.
     */
    public boolean tryComplete(Long orderId, Long actorId) {
        RentalOrder order = orderRepository.findWithLockById(orderId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn thuê"));
        if (order.getStatus() != RentalOrderStatus.RETURNED || paymentRepository
                .existsByOrderIdAndStatusAndPurposeIn(orderId, PaymentStatus.PENDING, SETTLEMENT)) {
            return false;
        }
        complete(order, actorId, Instant.now(clock));
        return true;
    }

    private void complete(RentalOrder order, Long actorId, Instant now) {
        order.setStatus(RentalOrderStatus.COMPLETED);
        order.setCompletedAt(now);
        order.setUpdatedAt(now);
        events.log(order.getId(), OrderEventType.COMPLETED, "Đã quyết toán xong", actorId);
    }

    private void addPayment(RentalOrder order, PaymentType type, PaymentPurpose purpose, PaymentMethod method,
            long amount, Long actorId, SettleNow settleNow, Instant now) {
        User actor = userRepository.getReferenceById(actorId);
        Payment p = new Payment();
        p.setOrder(order);
        p.setType(type);
        p.setPurpose(purpose);
        p.setMethod(method);
        p.setStatus(PaymentStatus.PENDING);
        p.setAmount(amount);
        p.setCreatedBy(actor);
        p.setCreatedAt(now);
        if (settleNow != null) {
            p.setMethod(settleNow.method());
            p.setReference(settleNow.reference());
            p.setStatus(PaymentStatus.PAID);
            p.setPaidAt(now);
            p.setProcessedBy(actor);
            boolean refund = type == PaymentType.REFUND;
            events.log(order.getId(),
                    refund ? OrderEventType.REFUND_PROCESSED : OrderEventType.EXTRA_FEE_COLLECTED,
                    (refund ? "Hoàn cọc " : "Thu thêm ") + OrderEventService.vnd(amount) + " ngay tại quầy", actorId);
        }
        paymentRepository.save(p);
    }

    /** Cộng mọi dòng, kể cả các lần trả trước. */
    static long sum(RentalOrder order, Function<RentalOrderItem, Long> fee) {
        return order.getItems().stream().map(fee).filter(Objects::nonNull).mapToLong(Long::longValue).sum();
    }
}
