package com.rentwear.notification;

import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.config.AsyncConfig;
import com.rentwear.fitting.FittingAppointment;
import com.rentwear.fitting.FittingAppointmentRepository;
import com.rentwear.mail.EmailService;
import com.rentwear.mail.EmailTemplates;
import com.rentwear.notification.NotificationTexts.Text;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.extension.OrderExtension;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.rental.order.OrderService;

import lombok.RequiredArgsConstructor;

/**
 * Nghe AppNotifier (contract Iter4 3.4, 10.4). Chạy sau khi nghiệp vụ đã commit, ở luồng riêng: mở transaction mới, đọc
 * lại dữ liệu theo refId, ghi chuông và hàng đợi email, commit rồi mới gửi. Lỗi ở đây chỉ ghi log.
 */
@Component
@RequiredArgsConstructor
public class NotificationListener {
    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    private final RentalOrderRepository orderRepository;
    private final OrderExtensionRepository extensionRepository;
    private final FittingAppointmentRepository fittingRepository;
    private final NotificationRepository notificationRepository;
    private final EmailService emailService;
    private final EmailTemplates templates;
    private final TransactionTemplate tx;
    private final Clock clock;

    @Async(AsyncConfig.NOTIFY_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(NotificationEvent event) {
        try {
            tx.executeWithoutResult(s -> handle(event.kind(), event.refId()));
            emailService.sendDue();
        } catch (RuntimeException e) {
            log.error("Không báo được sự kiện {} {}", event.kind(), event.refId(), e);
        }
    }

    private void handle(NotificationKind kind, Long refId) {
        switch (kind) {
            case ORDER_CONFIRMED, ORDER_CANCELLED, RETURN_REMINDER, ORDER_OVERDUE, ORDER_RETURNED ->
                    order(kind, orderRepository.findById(refId).orElseThrow());
            case ORDER_EXTENDED, EXTENSION_FAILED -> extension(kind, extensionRepository.findById(refId).orElseThrow());
            case FITTING_BOOKED, FITTING_CANCELLED, FITTING_CANCELLED_BY_CUSTOMER ->
                    fitting(kind, fittingRepository.findById(refId).orElseThrow());
        }
    }

    private void order(NotificationKind kind, RentalOrder o) {
        if (outdated(kind, o)) {
            return;
        }
        // Gia hạn xong thì ngày trả, ngày quá hạn khác đi: phải nhắc lại được
        String key = kind + ":" + o.getId() + switch (kind) {
            case RETURN_REMINDER -> ":" + o.getEndDate();
            case ORDER_OVERDUE -> ":" + o.getOverdueSince();
            default -> "";
        };
        emailService.enqueue(kind, key, o.getCustomerEmail(), o.getCustomerName(), templates.order(kind, o),
                createdByJob(kind, o));
        bell(o.getUserId(), kind, NotificationTexts.customer(kind, o), key);
        boolean staffToo = switch (kind) {
            case ORDER_CONFIRMED -> o.getChannel() == OrderChannel.ONLINE;
            // Khách hủy đơn chưa xác nhận thì không có sự kiện này
            case ORDER_CANCELLED -> o.getCancelledBy() == CancelledBy.CUSTOMER;
            case ORDER_OVERDUE -> true;
            default -> false;
        };
        if (staffToo) {
            staffBell(kind, NotificationTexts.staff(kind, o), key);
        }
    }

    private void extension(NotificationKind kind, OrderExtension e) {
        RentalOrder o = e.getOrder();
        String key = kind + ":" + e.getId();
        emailService.enqueue(kind, key, o.getCustomerEmail(), o.getCustomerName(), templates.extension(kind, e), false);
        bell(o.getUserId(), kind, NotificationTexts.customer(kind, e), key);
        // Nhân viên tự gia hạn tại quầy thì không cần báo lại nhân viên
        if (kind == NotificationKind.EXTENSION_FAILED || e.getCreatedBy() == null) {
            staffBell(kind, NotificationTexts.staff(kind, e), key);
        }
    }

    private void fitting(NotificationKind kind, FittingAppointment f) {
        String key = kind + ":" + f.getId();
        if (kind != NotificationKind.FITTING_CANCELLED_BY_CUSTOMER) {
            emailService.enqueue(kind, key, f.getUser().getEmail(), f.getCustomerName(), templates.fitting(kind, f), false);
            bell(f.getUser().getId(), kind, NotificationTexts.customer(kind, f), key);
        }
        if (kind != NotificationKind.FITTING_CANCELLED) {
            staffBell(kind, NotificationTexts.staff(kind, f), key);
        }
    }

    /** Đơn đã đổi trạng thái trước khi tới lượt báo, tin này không còn đúng. */
    private static boolean outdated(NotificationKind kind, RentalOrder o) {
        return switch (kind) {
            case ORDER_CONFIRMED -> o.getStatus() == RentalOrderStatus.CANCELLED;
            case RETURN_REMINDER -> o.getStatus() != RentalOrderStatus.PICKED_UP;
            case ORDER_OVERDUE -> o.getStatus() != RentalOrderStatus.PICKED_UP || o.getOverdueSince() == null;
            default -> false;
        };
    }

    /** Email do job tạo thì tránh giờ yên tĩnh. Đơn SYSTEM hủy vì tiền về trễ là do khách vừa trả tiền: báo ngay. */
    private static boolean createdByJob(NotificationKind kind, RentalOrder o) {
        return switch (kind) {
            case RETURN_REMINDER, ORDER_OVERDUE -> true;
            case ORDER_CANCELLED -> o.getCancelledBy() == CancelledBy.SYSTEM
                    && !OrderService.LATE_PAYMENT_REASON.equals(o.getCancelReason());
            default -> false;
        };
    }

    private void staffBell(NotificationKind kind, Text text, String key) {
        notificationRepository.findStaffIds().forEach(id -> bell(id, kind, text, key));
    }

    private void bell(Long userId, NotificationKind kind, Text text, String key) {
        if (userId != null) {
            notificationRepository.insertIfAbsent(userId, kind.name(), text.title(), text.body(), text.link(), key,
                    Instant.now(clock));
        }
    }
}
