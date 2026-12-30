package com.rentwear.rental.ops;

import static java.util.stream.Collectors.toMap;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.maintenance.MaintenanceStatus;
import com.rentwear.maintenance.MaintenanceTicket;
import com.rentwear.maintenance.MaintenanceTicketRepository;
import com.rentwear.maintenance.MaintenanceType;
import com.rentwear.notification.AppNotifier;
import com.rentwear.notification.NotificationKind;
import com.rentwear.payment.PaymentMethod;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderItemRepository;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.ReturnCondition;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.extension.ExtensionService;
import com.rentwear.rental.ops.OrderSettlementService.SettleNow;
import com.rentwear.rental.ops.dto.ReassignReport;
import com.rentwear.rental.ops.dto.ReturnLineRequest;
import com.rentwear.rental.ops.dto.ReturnPreviewDto;
import com.rentwear.rental.ops.dto.ReturnRequest;
import com.rentwear.rental.staff.StaffOrderService;
import com.rentwear.rental.staff.dto.StaffOrderDetail;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

import lombok.RequiredArgsConstructor;

/** Trả đồ và kiểm tra, từng phần hoặc hết đơn (contract Iter3 3.4, 5.3). Không có @Transactional: xem StaffOrderService. */
@Service
@RequiredArgsConstructor
public class ReturnService {
    private static final Set<MaintenanceStatus> OPEN = Set.of(MaintenanceStatus.OPEN, MaintenanceStatus.IN_PROGRESS);

    private final RentalOrderRepository orderRepository;
    private final RentalOrderItemRepository orderItemRepository;
    private final MaintenanceTicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final StaffOrderService staffOrders;
    private final ReturnCalculator calculator;
    private final ItemLocks itemLocks;
    private final ItemReassignService reassign;
    private final NextBookingService nextBooking;
    private final OrderSettlementService settlement;
    private final ExtensionService extensions;
    private final RentalDates rentalDates;
    private final OrderEventService events;
    private final AppNotifier notifier;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;
    private final Clock clock;

    /** Tính thử, không lưu gì. */
    public ReturnPreviewDto preview(Long id, ReturnRequest req) {
        expiry.expireOverdue();
        return tx.execute(s -> calculator.calculate(orderRepository.findById(id).orElseThrow(ReturnService::notFound),
                req, rentalDates.today(), true));
    }

    public StaffOrderDetail returnItems(Long id, Long staffId, ReturnRequest req) {
        expiry.expireOverdue();
        return tx.execute(s -> {
            RentalOrder order = orderRepository.findWithLockById(id).orElseThrow(ReturnService::notFound);
            LocalDate today = rentalDates.today();
            ReturnPreviewDto result = calculator.calculate(order, req, today, false);
            // Tiền gia hạn đang chờ tính cho số bộ trước khi trả
            extensions.cancelPending(id);
            Map<Long, RentalOrderItem> lines = order.getItems().stream()
                    .collect(toMap(RentalOrderItem::getId, Function.identity()));
            Map<Long, String> notes = req.items().stream().filter(r -> r.note() != null)
                    .collect(toMap(ReturnLineRequest::lineId, ReturnLineRequest::note));
            Instant now = Instant.now(clock);
            User staff = userRepository.getReferenceById(staffId);

            // Khóa đơn hết rồi mới khóa bộ: bộ hư/mất sẽ đổi các đơn sắp tới của nó
            reassign.lockUpcomingOrders(result.lines().stream().filter(ReturnService::broken)
                    .map(l -> itemId(lines, l)).toList());
            Map<Long, ProductItem> items = itemLocks.lock(result.lines().stream().map(l -> itemId(lines, l)).toList())
                    .stream().collect(toMap(ProductItem::getId, Function.identity()));

            // Ghi phí, nhả lịch và đổi trạng thái mọi bộ trước khi đổi đơn sắp tới: đơn không bị chuyển sang một bộ
            // cũng vừa hư trong lần trả này, và chuyển được sang bộ vừa trả tốt
            for (ReturnPreviewDto.Line l : result.lines()) {
                RentalOrderItem line = lines.get(l.lineId());
                line.setReturnedAt(now);
                line.setReturnCondition(l.condition());
                line.setLateDays(l.lateDays());
                line.setLateFee(l.lateFee());
                line.setDamageFee(l.damageFee());
                line.setInspectionNote(notes.get(l.lineId()));
                line.setInspectedBy(staff);
                line.setActive(false);
                items.get(itemId(lines, l)).setStatus(l.itemStatusAfter());
            }
            orderItemRepository.flush();

            ReassignReport report = new ReassignReport(new ArrayList<>(), new ArrayList<>());
            result.lines().stream().filter(ReturnService::broken).forEach(l -> {
                ReassignReport r = reassign.changeStatusAndReassign(itemId(lines, l), l.itemStatusAfter(), staffId);
                report.moved().addAll(r.moved());
                report.failed().addAll(r.failed());
            });
            // Sau khi đổi đơn: hạn giặt/sửa tính theo lịch giữ mới nhất của bộ
            result.lines().forEach(l -> updateTicket(lines.get(l.lineId()), l, today, staff, now));

            order.setUpdatedAt(now);
            events.log(id, OrderEventType.ITEM_RETURNED, message(result, order.getItems().size(), report, req.note()),
                    staffId);
            if (result.completesOrder()) {
                settlement.settle(order, staffId, req.settleNow() == null ? null : new SettleNow(
                        PaymentMethod.valueOf(req.settleNow().method()), req.settleNow().reference()));
                notifier.publish(NotificationKind.ORDER_RETURNED, id);
            }
            return staffOrders.detail(order);
        });
    }

    /**
     * Phiếu giặt/sửa cho bộ vừa trả. Bộ còn phiếu mở từ trước thì dùng lại phiếu đó (DB chỉ cho một phiếu mở mỗi bộ).
     * Bộ mất: không tạo phiếu, phiếu cũ còn mở thì đóng, để không ai bấm xong phiếu mà đưa bộ đã mất về Sẵn sàng.
     */
    private void updateTicket(RentalOrderItem line, ReturnPreviewDto.Line l, LocalDate today, User staff, Instant now) {
        Long itemId = line.getProductItem().getId();
        MaintenanceTicket t = ticketRepository.findFirstByProductItemIdAndStatusIn(itemId, OPEN).orElse(null);
        if (l.condition() == ReturnCondition.LOST) {
            if (t != null) {
                t.setStatus(MaintenanceStatus.RETIRED);
                t.setCompletedBy(staff);
                t.setCompletedAt(now);
                t.setUpdatedAt(now);
            }
            return;
        }
        if (t == null) {
            t = new MaintenanceTicket();
            t.setProductItem(line.getProductItem());
            t.setCreatedBy(staff);
            t.setCreatedAt(now);
        }
        t.setType(l.condition() == ReturnCondition.DAMAGED ? MaintenanceType.REPAIR : MaintenanceType.CLEANING);
        t.setStatus(MaintenanceStatus.OPEN);
        t.setStartedAt(null);
        t.setSourceOrderItem(line);
        t.setNote(l.condition() == ReturnCondition.DIRTY ? "Bẩn nặng" : line.getInspectionNote());
        t.setDueDate(nextBooking.nextBooking(itemId, today).map(NextBookingService.NextBooking::startDate).orElse(null));
        t.setUpdatedAt(now);
        ticketRepository.save(t);
    }

    /** "Trả 2/3 bộ: 1 tốt, 1 hư hỏng (phí 300.000đ)". Ghi chú để cuối: message quá dài thì chỉ mất phần ghi chú. */
    private static String message(ReturnPreviewDto result, int total, ReassignReport report, String note) {
        List<String> parts = new ArrayList<>();
        for (ReturnCondition c : ReturnCondition.values()) {
            List<ReturnPreviewDto.Line> same = result.lines().stream().filter(l -> l.condition() == c).toList();
            if (!same.isEmpty()) {
                long fee = same.stream().mapToLong(ReturnPreviewDto.Line::damageFee).sum();
                parts.add(same.size() + " " + label(c) + (fee > 0 ? " (phí " + OrderEventService.vnd(fee) + ")" : ""));
            }
        }
        int lateDays = result.lines().getFirst().lateDays();
        if (lateDays > 0) {
            parts.add("trễ " + lateDays + " ngày (phí " + OrderEventService.vnd(
                    result.lines().stream().mapToLong(ReturnPreviewDto.Line::lateFee).sum()) + ")");
        }
        String failed = report.failed().stream().map(ReassignReport.Failed::orderCode).distinct()
                .collect(Collectors.joining(", "));
        return "Trả " + result.lines().size() + "/" + total + " bộ: " + String.join(", ", parts)
                + (report.moved().isEmpty() ? "" : ". Đã đổi bộ cho " + report.moved().size() + " lượt thuê sắp tới")
                + (failed.isEmpty() ? "" : ". Chưa đổi được bộ cho đơn " + failed)
                + (note == null ? "" : ". Ghi chú: " + note);
    }

    private static String label(ReturnCondition c) {
        return switch (c) {
            case GOOD -> "tốt";
            case DIRTY -> "bẩn nặng";
            case DAMAGED -> "hư hỏng";
            case LOST -> "mất";
        };
    }

    private static boolean broken(ReturnPreviewDto.Line l) {
        return l.itemStatusAfter() != ProductItemStatus.CLEANING;
    }

    private static Long itemId(Map<Long, RentalOrderItem> lines, ReturnPreviewDto.Line l) {
        return lines.get(l.lineId()).getProductItem().getId();
    }

    private static ApiException notFound() {
        return ApiException.notFound("Không tìm thấy đơn thuê");
    }
}
