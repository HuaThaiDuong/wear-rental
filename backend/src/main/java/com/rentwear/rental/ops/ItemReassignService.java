package com.rentwear.rental.ops;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.common.ApiException;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderItemRepository;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.ops.dto.ReassignReport;
import com.rentwear.rental.order.OrderService;

import lombok.RequiredArgsConstructor;

/** Bộ đồ phải sửa/ngừng dùng thì tự đổi các đơn sắp tới sang bộ khác (contract Iter3 3.3). */
@Service
@RequiredArgsConstructor
public class ItemReassignService {
    // Đơn PICKED_UP không bao giờ bị đổi: khách đang giữ đồ
    private static final Set<RentalOrderStatus> MOVABLE =
            Set.of(RentalOrderStatus.CONFIRMED, RentalOrderStatus.PENDING_PAYMENT);
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");

    private final RentalOrderRepository orderRepository;
    private final RentalOrderItemRepository orderItemRepository;
    private final ProductItemRepository productItemRepository;
    private final AvailabilityService availability;
    private final RentalDates rentalDates;
    private final OrderEventService events;

    /**
     * Khóa trước mọi đơn sắp bị đổi của nhiều bộ, id tăng dần. Gọi khi cần đổi trạng thái nhiều bộ trong một transaction,
     * trước khi khóa bộ đầu tiên: nếu không, bộ thứ nhất đã khóa rồi mới khóa đơn của bộ thứ hai, dễ deadlock với giao đồ.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockUpcomingOrders(Collection<Long> itemIds) {
        LocalDate today = rentalDates.today();
        itemIds.stream()
                .flatMap(id -> orderItemRepository.findUpcomingOrderIds(id, today, MOVABLE).stream())
                .distinct().sorted()
                .forEach(orderRepository::findWithLockById);
    }

    /**
     * Tự khóa theo đúng thứ tự (các đơn bị ảnh hưởng theo id tăng dần → bộ đồ), đổi trạng thái bộ (REPAIR/RETIRED)
     * rồi đổi các đơn sắp tới. Gọi trong transaction của người gọi; người gọi không khóa bộ đồ trước
     * (đổi nhiều bộ: gọi lockUpcomingOrders trước).
     * Dòng không đổi được giữ nguyên bộ cũ, nằm trong failed. Bộ thay thế vừa bị đơn khác giữ → 409 SWAP_UNAVAILABLE,
     * cả transaction bị hủy, người gọi thử lại.
     */
    // ponytail: checkout không khóa bộ đồ, nên đơn mới đặt đúng lúc này vẫn có thể giữ bộ vừa hỏng mà không có trong
    // báo cáo. Lúc giao đồ ITEM_NOT_READY sẽ chặn; cần chặt hơn thì checkout phải khóa các bộ đã chọn
    @Transactional(propagation = Propagation.MANDATORY)
    public ReassignReport changeStatusAndReassign(Long itemId, ProductItemStatus newStatus, Long actorId) {
        LocalDate today = rentalDates.today();
        List<Long> orderIds = orderItemRepository.findUpcomingOrderIds(itemId, today, MOVABLE);
        orderIds.forEach(orderRepository::findWithLockById);
        ProductItem item = productItemRepository.findWithLockById(itemId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy bộ đồ"));
        item.setStatus(newStatus);
        // Ghi trước khi tìm bộ thay thế: bộ này không còn cho thuê được nên không tự chọn lại chính nó
        productItemRepository.saveAndFlush(item);

        ReassignReport report = new ReassignReport(new ArrayList<>(), new ArrayList<>());
        if (!orderIds.isEmpty()) {
            // Đọc lại sau khi khóa: đơn vừa bị hủy/hết hạn trong lúc chờ khóa thì không còn trong danh sách
            for (RentalOrderItem line : orderItemRepository.findUpcomingLines(itemId, today, orderIds, MOVABLE)) {
                reassign(line, item, actorId, report);
            }
        }
        return report;
    }

    private void reassign(RentalOrderItem line, ProductItem from, Long actorId, ReassignReport report) {
        Long orderId = line.getOrder().getId();
        String code = OrderCodes.format(orderId);
        LocalDate start = line.getStartDate();
        LocalDate end = line.getEndDate();
        List<ProductItem> free = availability.pickFreeItems(line.getProduct().getId(), line.getSize(), line.getColor(),
                start, end, 1);
        if (free.isEmpty()) {
            String reason = "Không còn bộ " + line.getSize() + (line.getColor() == null ? "" : " " + line.getColor())
                    + " nào trống từ " + start.format(DAY_MONTH) + " đến " + end.format(DAY_MONTH);
            report.failed().add(new ReassignReport.Failed(orderId, code, start, from.getCode(), reason));
            events.log(orderId, OrderEventType.REASSIGN_FAILED, "Chưa đổi được " + from.getCode() + ": " + reason,
                    actorId);
            return;
        }
        ProductItem to = free.get(0);
        line.setProductItem(to);
        try {
            // Ghi ngay từng dòng: dòng sau không chọn trùng bộ vừa đổi
            orderItemRepository.flush();
        } catch (DataAccessException e) {
            // Đơn online vừa giữ bộ thay thế (EXCLUDE ở DB). Transaction đã hỏng: chỉ ném lỗi, không chạy thêm SQL
            if (OrderService.isOverlap(e)) {
                throw new ApiException(HttpStatus.CONFLICT, "SWAP_UNAVAILABLE",
                        "Bộ thay thế vừa có người đặt, vui lòng thử lại");
            }
            throw e;
        }
        report.moved().add(new ReassignReport.Moved(orderId, code, start, from.getCode(), to.getCode()));
        events.log(orderId, OrderEventType.ITEM_SWAPPED, "Đổi " + from.getCode() + " → " + to.getCode(), actorId);
    }
}
