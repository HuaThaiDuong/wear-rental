package com.rentwear.rental.ops;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.ops.dto.PickupRequest;
import com.rentwear.rental.staff.StaffOrderService;
import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;
import com.rentwear.rental.staff.dto.StaffOrderDetail;
import com.rentwear.user.UserRepository;

import lombok.RequiredArgsConstructor;

/** Giao đồ (contract Iter3 3.2, 5.1). Không có @Transactional: xem StaffOrderService. */
@Service
@RequiredArgsConstructor
public class PickupService {
    private static final DateTimeFormatter VN_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RentalOrderRepository orderRepository;
    private final UserRepository userRepository;
    private final StaffOrderService staffOrders;
    private final ItemLocks itemLocks;
    private final RentalDates rentalDates;
    private final OrderEventService events;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;
    private final Clock clock;

    /** Thu tiền COD (nếu còn nợ) và giao đồ trong một transaction: không giao được thì tiền cũng không ghi nhận. */
    public StaffOrderDetail pickup(Long id, Long staffId, PickupRequest req) {
        expiry.expireOverdue();
        return tx.execute(s -> {
            RentalOrder order = orderRepository.findWithLockById(id)
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn thuê"));
            handOver(order, staffId, req.payment(), req.note());
            return staffOrders.detail(order);
        });
    }

    /**
     * Giao đồ của đơn đã khóa (hoặc vừa tạo), trong transaction của người gọi, đã kiểm giấy tờ. payment, note có thể null.
     * Đơn tại quầy giao ngay (5.4) gọi thẳng hàm này.
     */
    void handOver(RentalOrder order, Long staffId, ConfirmPaymentRequest payment, String note) {
        if (order.getStatus() != RentalOrderStatus.CONFIRMED) {
            throw conflict("INVALID_ORDER_STATUS", "Chỉ giao được đơn đã xác nhận");
        }
        LocalDate today = rentalDates.today();
        if (today.isBefore(order.getStartDate())) {
            throw conflict("NOT_PICKUP_DAY", "Đơn nhận từ ngày " + order.getStartDate().format(VN_DATE));
        }
        if (today.isAfter(order.getEndDate())) {
            throw conflict("NOT_PICKUP_DAY", "Đã quá ngày trả, đơn sẽ được hệ thống hủy");
        }
        boolean unpaid = order.isAwaitingPickupPayment();
        if (unpaid && payment == null) {
            throw conflict("PAYMENT_REQUIRED", "Đơn trả khi nhận đồ: vui lòng thu "
                    + OrderEventService.vnd(order.getTotalAmount()) + " trước khi giao");
        }
        List<ProductItem> items = itemLocks.lock(
                order.getItems().stream().map(i -> i.getProductItem().getId()).toList());
        requireReady(items);
        if (unpaid) {
            staffOrders.collectPayment(order, staffId, payment);
        }
        items.forEach(i -> i.setStatus(ProductItemStatus.RENTED));
        Instant now = Instant.now(clock);
        order.setStatus(RentalOrderStatus.PICKED_UP);
        order.setPickedUpAt(now);
        order.setPickedUpBy(userRepository.getReferenceById(staffId));
        order.setUpdatedAt(now);
        events.log(order.getId(), OrderEventType.PICKED_UP, "Giao " + items.size() + " bộ cho khách"
                + (note == null ? "" : ". Ghi chú: " + note), staffId);
    }

    /** Mọi bộ phải AVAILABLE; báo hết các bộ chưa sẵn sàng để nhân viên đổi một lượt. */
    static void requireReady(List<ProductItem> items) {
        String notReady = items.stream()
                .filter(i -> i.getStatus() != ProductItemStatus.AVAILABLE)
                .map(i -> i.getCode() + ": " + label(i.getStatus()))
                .collect(Collectors.joining(", "));
        if (!notReady.isEmpty()) {
            throw conflict("ITEM_NOT_READY", "Bộ " + notReady + ". Đổi sang bộ khác trước khi giao");
        }
    }

    /** Khớp nhãn ở frontend (utils/catalog.js). */
    static String label(ProductItemStatus status) {
        return switch (status) {
            case AVAILABLE -> "Sẵn sàng";
            case RENTED -> "Đang cho thuê";
            case CLEANING -> "Đang giặt";
            case REPAIR -> "Đang sửa";
            case RETIRED -> "Ngừng dùng";
        };
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
