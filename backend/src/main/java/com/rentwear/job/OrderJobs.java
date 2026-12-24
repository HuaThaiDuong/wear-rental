package com.rentwear.job;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.LongFunction;
import java.util.function.Predicate;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.notification.AppNotifier;
import com.rentwear.notification.NotificationKind;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.order.OrderService;

/**
 * Bốn job đổi trạng thái đơn (contract Iter3 3.7). Mỗi hàm trả số đơn đã đổi; chạy lại bao nhiêu lần cũng ra cùng kết quả.
 * Gọi khi không có transaction nào đang mở: mỗi lô tự mở một transaction riêng.
 */
@Component
public class OrderJobs {
    static final int BATCH = 100;
    static final String COD_REASON = "Khách không tới nhận đồ (trả khi nhận)";
    static final String PAID_REASON = "Khách không tới nhận đồ";
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");

    private final RentalOrderRepository orderRepository;
    private final OrderExpiryService expiry;
    private final OrderService orderService;
    private final OrderEventService events;
    private final AppNotifier notifier;
    private final RentalDates rentalDates;
    private final RentalPolicies policies;
    private final Clock clock;
    private final TransactionTemplate newTx;

    public OrderJobs(RentalOrderRepository orderRepository, OrderExpiryService expiry, OrderService orderService,
            OrderEventService events, AppNotifier notifier, RentalDates rentalDates, RentalPolicies policies,
            Clock clock, PlatformTransactionManager transactionManager) {
        this.orderRepository = orderRepository;
        this.expiry = expiry;
        this.orderService = orderService;
        this.events = events;
        this.notifier = notifier;
        this.rentalDates = rentalDates;
        this.policies = policies;
        this.clock = clock;
        // Không dùng @Transactional(REQUIRES_NEW): gọi trong cùng một bean thì không có tác dụng
        this.newTx = new TransactionTemplate(transactionManager);
        this.newTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** EXPIRE_PENDING */
    public int expirePending() {
        return expiry.expireOverdue();
    }

    /** MARK_OVERDUE: khách giữ đồ quá ngày trả. */
    public int markOverdue() {
        LocalDate today = rentalDates.today();
        return inBatches(afterId -> orderRepository.findNewlyOverdueIds(today, afterId, BATCH), order -> {
            if (order.getStatus() != RentalOrderStatus.PICKED_UP || !order.getEndDate().isBefore(today)
                    || order.getOverdueSince() != null) {
                return false;
            }
            LocalDate since = order.getEndDate().plusDays(1);
            order.setOverdueSince(since);
            order.setUpdatedAt(Instant.now(clock));
            events.log(order.getId(), OrderEventType.OVERDUE, "Quá hạn trả từ " + since.format(DAY_MONTH), null);
            notifier.publish(NotificationKind.ORDER_OVERDUE, order.getId());
            return true;
        });
    }

    /**
     * COD_NO_SHOW: đơn trả khi nhận đồ, quá ngày nhận + COD_PICKUP_GRACE_DAYS hoặc quá ngày trả mà khách không tới.
     * Chưa thu tiền nên phí 0, hoàn 0.
     */
    public int cancelUnpaidNoShows() {
        LocalDate today = rentalDates.today();
        LocalDate startBefore = today.minusDays(policies.codPickupGraceDays());
        return inBatches(afterId -> orderRepository.findUnpaidNoShowIds(startBefore, today, afterId, BATCH), order -> {
            if (!order.isAwaitingPickupPayment()
                    || !(order.getStartDate().isBefore(startBefore) || order.getEndDate().isBefore(today))) {
                return false;
            }
            orderService.cancelNoShow(order, COD_REASON, 0, 0);
            return true;
        });
    }

    /**
     * PAID_NO_SHOW: đã thu tiền, quá ngày trả mà khách không tới. Giữ NO_SHOW_FEE_PERCENT tiền thuê thực thu, hoàn phần
     * còn lại.
     */
    public int cancelPaidNoShows() {
        LocalDate today = rentalDates.today();
        int percent = policies.noShowFeePercent();
        return inBatches(afterId -> orderRepository.findPaidNoShowIds(today, afterId, BATCH), order -> {
            if (order.getStatus() != RentalOrderStatus.CONFIRMED || order.getPaidAt() == null
                    || !order.getEndDate().isBefore(today)) {
                return false;
            }
            long fee = order.getNetRentalFee() * percent / 100 / 1000 * 1000;
            orderService.cancelNoShow(order, PAID_REASON, fee, order.getTotalAmount() - fee);
            return true;
        });
    }

    private record Batch(int size, long lastId, int changed) {
    }

    /**
     * nextIds(afterId) khóa và trả tối đa BATCH id lớn hơn afterId, tăng dần. Mỗi lô một transaction; change xét lại điều
     * kiện trên đơn đã khóa, trả true nếu có đổi.
     */
    // ponytail: một đơn lỗi thì cả lô 100 đơn chứa nó bị hủy và job dừng (ghi ERROR); cần cách ly từng đơn thì mỗi đơn
    // một transaction
    private int inBatches(LongFunction<List<Long>> nextIds, Predicate<RentalOrder> change) {
        int changed = 0;
        Batch batch = new Batch(BATCH, 0, 0);
        while (batch.size() == BATCH) {
            long afterId = batch.lastId();
            batch = newTx.execute(s -> {
                List<Long> ids = nextIds.apply(afterId);
                int n = 0;
                for (Long id : ids) {
                    if (orderRepository.findWithLockById(id).filter(change).isPresent()) {
                        n++;
                    }
                }
                return new Batch(ids.size(), ids.isEmpty() ? afterId : ids.getLast(), n);
            });
            changed += batch.changed();
        }
        return changed;
    }
}
