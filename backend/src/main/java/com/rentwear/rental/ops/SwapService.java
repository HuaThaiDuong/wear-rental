package com.rentwear.rental.ops;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderItemRepository;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.ops.dto.SwapOption;
import com.rentwear.rental.order.OrderService;
import com.rentwear.rental.staff.StaffOrderService;
import com.rentwear.rental.staff.dto.StaffOrderDetail;

import lombok.RequiredArgsConstructor;

/** Nhân viên đổi bộ đồ của một dòng trước khi giao (contract Iter3 3.3, 5.2). Không có @Transactional: xem StaffOrderService. */
@Service
@RequiredArgsConstructor
public class SwapService {
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");

    private final RentalOrderRepository orderRepository;
    private final RentalOrderItemRepository orderItemRepository;
    private final StaffOrderService staffOrders;
    private final AvailabilityService availability;
    private final ItemLocks itemLocks;
    private final RentalDates rentalDates;
    private final OrderEventService events;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;

    public List<SwapOption> options(Long orderId, Long lineId) {
        expiry.expireOverdue();
        return tx.execute(s -> {
            RentalOrder order = orderRepository.findById(orderId).orElseThrow(SwapService::orderNotFound);
            return replacements(swappableLine(order, lineId)).stream().map(SwapOption::from).toList();
        });
    }

    /** itemId null: tự chọn bộ đầu danh sách (AVAILABLE trước). */
    public StaffOrderDetail swap(Long orderId, Long lineId, Long staffId, Long itemId) {
        expiry.expireOverdue();
        return tx.execute(s -> {
            RentalOrder order = orderRepository.findWithLockById(orderId).orElseThrow(SwapService::orderNotFound);
            RentalOrderItem line = swappableLine(order, lineId);
            List<ProductItem> options = replacements(line);
            if (options.isEmpty()) {
                throw unavailable("Không còn bộ " + line.getSize() + (line.getColor() == null ? "" : " " + line.getColor())
                        + " nào trống từ " + line.getStartDate().format(DAY_MONTH) + " đến "
                        + line.getEndDate().format(DAY_MONTH));
            }
            ProductItem picked = options.stream()
                    .filter(i -> itemId == null || i.getId().equals(itemId))
                    .findFirst()
                    .orElseThrow(() -> unavailable("Bộ này không còn trống hoặc không cùng loại, vui lòng chọn bộ khác"));
            ProductItem to = itemLocks.lock(List.of(picked.getId())).getFirst();
            // Xét lại sau khi khóa: bộ có thể vừa bị chuyển đi giặt/sửa
            if (!usable(to, line.getStartDate())
                    || !availability.isItemFree(to.getId(), line.getStartDate(), line.getEndDate(), null)) {
                throw justTaken();
            }
            String from = line.getProductItem().getCode();
            line.setProductItem(to);
            try {
                orderItemRepository.saveAndFlush(line);
            } catch (DataAccessException e) {
                // Đơn khác vừa giữ bộ này (EXCLUDE ở DB), kể cả deadlock khi ghi đúng cùng lúc (xem OrderService.place).
                // Transaction đã hỏng: chỉ ném lỗi, không chạy thêm SQL
                if (OrderService.isOverlap(e) || e instanceof ConcurrencyFailureException) {
                    throw justTaken();
                }
                throw e;
            }
            events.log(orderId, OrderEventType.ITEM_SWAPPED, "Đổi " + from + " → " + to.getCode(), staffId);
            return staffOrders.detail(order);
        });
    }

    /** Bộ cùng loại, trống suốt khoảng thuê, khác bộ hiện tại. Bộ đang nằm trong đơn này cũng bị loại (đang giữ lịch). */
    private List<ProductItem> replacements(RentalOrderItem line) {
        LocalDate start = line.getStartDate();
        return availability.pickFreeItems(line.getProduct().getId(), line.getSize(), line.getColor(), start,
                line.getEndDate(), Integer.MAX_VALUE).stream()
                .filter(i -> !i.getId().equals(line.getProductItem().getId()) && usable(i, start))
                .toList();
    }

    /** Ngày nhận là hôm nay hoặc đã qua (khách nhận trễ) thì phải giao được ngay: chỉ bộ AVAILABLE. */
    private boolean usable(ProductItem item, LocalDate startDate) {
        return startDate.isAfter(rentalDates.today()) || item.getStatus() == ProductItemStatus.AVAILABLE;
    }

    private static RentalOrderItem swappableLine(RentalOrder order, Long lineId) {
        RentalOrderItem line = order.getItems().stream().filter(i -> i.getId().equals(lineId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy bộ đồ trong đơn"));
        if (line.getReturnedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_RETURNED", "Bộ này đã được trả");
        }
        if (order.getStatus() != RentalOrderStatus.CONFIRMED) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_ORDER_STATUS",
                    "Chỉ đổi bộ được khi đơn đã xác nhận và chưa giao đồ");
        }
        return line;
    }

    private static ApiException orderNotFound() {
        return ApiException.notFound("Không tìm thấy đơn thuê");
    }

    private static ApiException justTaken() {
        return unavailable("Bộ thay thế vừa có người đặt, vui lòng thử lại");
    }

    private static ApiException unavailable(String message) {
        return new ApiException(HttpStatus.CONFLICT, "SWAP_UNAVAILABLE", message);
    }
}
