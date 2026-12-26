package com.rentwear.payment;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.payment.dto.PaymentDto;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.rental.order.OrderService;
import com.rentwear.rental.order.dto.OrderDto;

import lombok.RequiredArgsConstructor;

/**
 * Thanh toán VNPay sandbox (contract 8). Không có @Transactional, giống StaffOrderService: expireOverdue() cần kết nối
 * DB riêng nên gọi trước, phần còn lại chạy trong TransactionTemplate. Không gọi mạng: link do backend tự ký.
 */
@Service
@RequiredArgsConstructor
public class PaymentService {
    static final int CODE_TRIES = 3;
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final RentalOrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final OrderService orderService;
    private final OrderMapper mapper;
    private final OrderExpiryService expiry;
    private final VnPaySigner signer;
    private final VnPayProperties props;
    private final TransactionTemplate tx;
    private final Clock clock;

    /** Kết quả xử lý IPN/return. orderId = null khi sai chữ ký hoặc không tìm thấy payment. */
    public record VnPayResult(String code, String message, Long orderId) {
    }

    /** 8.1: dùng lại payment VNPAY PENDING còn hạn của đơn, chưa có thì tạo. */
    public PaymentDto create(Long userId, Long orderId, String ipAddr) {
        expiry.expireOverdue();
        for (int attempt = 0;; attempt++) {
            long code = Instant.now(clock).toEpochMilli() + attempt;
            try {
                return tx.execute(s -> createOrReuse(userId, orderId, ipAddr, code));
            } catch (DataIntegrityViolationException e) {
                // provider_order_code trùng (hai đơn tạo link cùng mili giây): cộng 1 rồi thử lại
                if (attempt + 1 >= CODE_TRIES
                        || !String.valueOf(e.getMostSpecificCause().getMessage()).contains("provider_order_code")) {
                    throw e;
                }
            }
        }
    }

    private PaymentDto createOrReuse(Long userId, Long orderId, String ipAddr, long code) {
        Instant now = Instant.now(clock);
        // Khóa đơn: bấm đúp không tạo 2 payment
        RentalOrder order = orderRepository.findWithLockById(orderId)
                .filter(o -> userId.equals(o.getUserId()))
                .orElseThrow(PaymentService::orderNotFound);
        if (!OrderMapper.canPay(order, now)) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_PAYABLE", "Đơn không còn chờ thanh toán");
        }
        if (!props.isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_UNAVAILABLE",
                    "Cửa hàng chưa bật thanh toán online, vui lòng thanh toán tại cửa hàng");
        }
        Payment p = paymentRepository.findByOrderIdAndStatus(orderId, PaymentStatus.PENDING).stream()
                .filter(x -> x.getMethod() == PaymentMethod.VNPAY && x.getExpiresAt() != null
                        && now.isBefore(x.getExpiresAt()))
                .findFirst()
                .orElseGet(() -> newPayment(order, code, now));
        return new PaymentDto(p.getMethod(), p.getStatus(), p.getAmount(), signer.checkoutUrl(p, ipAddr),
                p.getDescription(), p.getExpiresAt(), props.isSandbox());
    }

    private Payment newPayment(RentalOrder order, long code, Instant now) {
        Payment p = new Payment();
        p.setOrder(order);
        p.setType(PaymentType.CHARGE);
        p.setPurpose(PaymentPurpose.RENTAL);
        p.setMethod(PaymentMethod.VNPAY);
        p.setStatus(PaymentStatus.PENDING);
        p.setAmount(order.getTotalAmount());
        p.setProviderOrderCode(code);
        p.setDescription(OrderCodes.format(order.getId()));
        p.setExpiresAt(order.getHoldExpiresAt());
        p.setCreatedAt(now);
        return paymentRepository.saveAndFlush(p);
    }

    /** 8.2: không gọi VNPay, đơn được xác nhận qua IPN/return. */
    public OrderDto refresh(Long userId, Long orderId) {
        expiry.expireOverdue();
        return tx.execute(s -> mapper.toDto(orderRepository.findById(orderId)
                .filter(o -> userId.equals(o.getUserId()))
                .orElseThrow(PaymentService::orderNotFound), Instant.now(clock)));
    }

    /**
     * IPN (8.4) và return (8.3) dùng chung, gọi lặp an toàn. Xét theo thứ tự 97 → 01 → 04 → 02 → 00.
     * Không ném lỗi: lỗi bất ngờ ghi log, trả 99 (VNPay sẽ gọi lại IPN).
     */
    public VnPayResult handleVnPay(Map<String, String> params) {
        Long orderId = null;
        try {
            if (!signer.verify(params)) {
                return new VnPayResult("97", "Invalid Checksum", null);
            }
            Payment found = paymentRepository.findByProviderOrderCode(Long.valueOf(params.get("vnp_TxnRef")))
                    .filter(p -> p.getMethod() == PaymentMethod.VNPAY)
                    .orElse(null);
            if (found == null) {
                return new VnPayResult("01", "Order not found", null);
            }
            Long id = found.getOrder().getId();
            orderId = id;
            if (!String.valueOf(found.getAmount() * 100).equals(params.get("vnp_Amount"))) {
                return new VnPayResult("04", "Invalid amount", id);
            }
            return tx.execute(s -> {
                // Khóa đơn rồi mới đọc lại payment: IPN và return tới cùng lúc thì chỉ một bên xác nhận
                orderRepository.findWithLockById(id).orElseThrow();
                Payment p = paymentRepository.findById(found.getId()).orElseThrow();
                if (p.getStatus() == PaymentStatus.PAID) {
                    return new VnPayResult("02", "Order already confirmed", id);
                }
                if ("00".equals(params.get("vnp_ResponseCode")) && "00".equals(params.get("vnp_TransactionStatus"))) {
                    p.setReference(params.get("vnp_TransactionNo"));
                    orderService.markPaid(id, p, false);
                } else {
                    // Khách hủy, sai OTP...: đơn giữ nguyên, còn hạn thì tạo link mới để trả lại
                    p.setStatus(PaymentStatus.CANCELLED);
                }
                return new VnPayResult("00", "Confirm Success", id);
            });
        } catch (RuntimeException e) {
            log.error("VNPay callback failed, vnp_TxnRef={}", params.get("vnp_TxnRef"), e);
            return new VnPayResult("99", "Unknown error", orderId);
        }
    }

    private static ApiException orderNotFound() {
        return ApiException.notFound("Không tìm thấy đơn thuê");
    }
}
