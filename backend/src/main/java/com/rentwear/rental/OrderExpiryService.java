package com.rentwear.rental;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.payment.PaymentRepository;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.voucher.VoucherRedemptionRepository;

import lombok.RequiredArgsConstructor;

/**
 * Chuyển đơn PENDING_PAYMENT quá holdExpiresAt sang EXPIRED, nhả lịch các bộ đồ, payment PENDING → EXPIRED,
 * trả lại lượt mã giảm giá (contract 3.3, Iter4 3.5). Gọi ở đầu mọi API đọc/ghi lịch hoặc đơn (Render Free ngủ
 * thì job định kỳ không chạy), và chạy thêm mỗi 60 giây.
 * Bean riêng + REQUIRES_NEW: gọi được từ service readOnly, và commit ngay trước khi service gọi đọc lịch.
 * Gọi trước khi khóa đơn: đơn đang bị khóa sẽ bị bỏ qua (xem findIdsByStatusAndHoldExpiresAtBefore).
 * Yêu cầu gia hạn quá giờ trả tiền cũng sang EXPIRED cùng khoản của nó (Iter4 3.6), đơn giữ nguyên.
 * Trả số đơn vừa hết hạn (job EXPIRE_PENDING ghi vào nhật ký), không tính yêu cầu gia hạn.
 */
@Service
@RequiredArgsConstructor
public class OrderExpiryService {

    private static final Logger log = LoggerFactory.getLogger(OrderExpiryService.class);

    private final RentalOrderRepository rentalOrderRepository;
    private final RentalOrderItemRepository rentalOrderItemRepository;
    private final PaymentRepository paymentRepository;
    // Dùng thẳng repository: VoucherService gọi expireOverdue() nên gọi ngược lại là vòng phụ thuộc
    private final VoucherRedemptionRepository voucherRedemptionRepository;
    private final OrderExtensionRepository extensionRepository;
    private final OrderEventService orderEventService;
    private final Clock clock;

    @Scheduled(fixedDelay = 60_000)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int expireOverdue() {
        Instant now = Instant.now(clock);
        expireExtensions(now);
        List<Long> ids = rentalOrderRepository.findIdsByStatusAndHoldExpiresAtBefore(
                RentalOrderStatus.PENDING_PAYMENT, now);
        if (ids.isEmpty()) {
            return 0;
        }
        rentalOrderRepository.expireByIds(ids, now);
        rentalOrderItemRepository.deactivateByOrderIds(ids);
        paymentRepository.expirePendingByOrderIds(ids);
        voucherRedemptionRepository.releaseByOrderIds(ids, now);
        ids.forEach(id -> orderEventService.log(id, OrderEventType.EXPIRED, "Hết giờ giữ đồ mà chưa thanh toán", null));
        log.info("Expired {} unpaid order(s): {}", ids.size(), ids);
        return ids.size();
    }

    private void expireExtensions(Instant now) {
        List<Long> ids = extensionRepository.findOverdueIds(now);
        if (ids.isEmpty()) {
            return;
        }
        extensionRepository.expireByIds(ids);
        paymentRepository.expirePendingByExtensionIds(ids);
        log.info("Expired {} unpaid extension(s): {}", ids.size(), ids);
    }
}
