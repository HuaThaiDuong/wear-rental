package com.rentwear.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.config.TimeConfig;
import com.rentwear.fitting.FittingAppointment;
import com.rentwear.fitting.FittingAppointmentRepository;
import com.rentwear.mail.EmailService;
import com.rentwear.mail.EmailTemplates;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.extension.OrderExtension;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.rental.order.OrderService;
import com.rentwear.store.Store;
import com.rentwear.user.User;

class NotificationListenerTest {
    private static final Instant NOW = Instant.parse("2026-12-24T03:00:00Z");
    private static final String EMAIL = "khach@gmail.com";

    private final RentalOrderRepository orders = mock();
    private final OrderExtensionRepository extensions = mock();
    private final FittingAppointmentRepository fittings = mock();
    private final NotificationRepository notifications = mock();
    private final EmailService emails = mock();
    private final PlatformTransactionManager txManager = mock();
    private final NotificationListener listener = new NotificationListener(orders, extensions, fittings, notifications,
            emails, new EmailTemplates("https://web.vn"), new TransactionTemplate(txManager),
            Clock.fixed(NOW, TimeConfig.VIETNAM));
    private final RentalOrder order = new RentalOrder();
    // "người nhận loại khóa", bỏ trùng như UNIQUE (user_id, dedupe_key) ở DB
    private final Set<String> bells = new LinkedHashSet<>();

    @BeforeEach
    void setUp() {
        order.setId(123L);
        order.setUserId(3L);
        order.setStore(new Store());
        order.setChannel(OrderChannel.ONLINE);
        order.setStatus(RentalOrderStatus.CONFIRMED);
        order.setCustomerName("Minh Anh");
        order.setCustomerPhone("0912345678");
        order.setCustomerEmail(EMAIL);
        order.setStartDate(LocalDate.parse("2026-12-25"));
        order.setEndDate(LocalDate.parse("2026-12-27"));
        order.setRentalFee(1L);
        order.setDepositAmount(1L);
        order.setTotalAmount(2L);
        given(orders.findById(123L)).willReturn(Optional.of(order));
        given(notifications.findStaffIds()).willReturn(List.of(1L, 2L));
        given(notifications.insertIfAbsent(any(), any(), any(), any(), any(), any(), any())).willAnswer(inv ->
                bells.add(inv.getArgument(0) + " " + inv.getArgument(5)) ? 1 : 0);
    }

    private void on(NotificationKind kind, long refId) {
        listener.on(new NotificationEvent(kind, refId));
    }

    private void verifyEmail(NotificationKind kind, String key, boolean quiet) {
        verify(emails).enqueue(eq(kind), eq(key), eq(EMAIL), eq("Minh Anh"), any(), eq(quiet));
    }

    /** Khai báo sai một chữ ở đây là gửi trước khi commit, hoặc bắt khách chờ. */
    @Test
    void runsAfterCommit_onNotifyThread() throws Exception {
        var on = NotificationListener.class.getMethod("on", NotificationEvent.class);
        assertThat(on.getAnnotation(Async.class).value()).isEqualTo("notifyExecutor");
        TransactionalEventListener l = AnnotatedElementUtils.findMergedAnnotation(on, TransactionalEventListener.class);
        assertThat(l.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
        assertThat(l.fallbackExecution()).isTrue();
    }

    @Test
    void confirmed_onlineOrder_emailAndBells_sentAfterCommit() {
        on(NotificationKind.ORDER_CONFIRMED, 123);

        verifyEmail(NotificationKind.ORDER_CONFIRMED, "ORDER_CONFIRMED:123", false);
        assertThat(bells).containsExactly("3 ORDER_CONFIRMED:123", "1 ORDER_CONFIRMED:123", "2 ORDER_CONFIRMED:123");
        InOrder steps = inOrder(txManager, emails);
        steps.verify(emails).enqueue(any(), any(), any(), any(), any(), anyBoolean());
        steps.verify(txManager).commit(any());
        steps.verify(emails).sendDue();
    }

    /** DB chặn trùng theo khóa; ở đây khóa của hai lần phải giống nhau. */
    @Test
    void publishedTwice_sameKeys_oneBellEach() {
        on(NotificationKind.ORDER_CONFIRMED, 123);
        on(NotificationKind.ORDER_CONFIRMED, 123);

        assertThat(bells).hasSize(3);
        verify(emails, times(2)).enqueue(any(), eq("ORDER_CONFIRMED:123"), any(), any(), any(), anyBoolean());
    }

    @Test
    void walkInOrder_noAccount_onlyEmail_noStaffBell() {
        order.setChannel(OrderChannel.WALK_IN);
        order.setUserId(null);
        order.setStatus(RentalOrderStatus.PICKED_UP);
        on(NotificationKind.ORDER_CONFIRMED, 123);
        verifyEmail(NotificationKind.ORDER_CONFIRMED, "ORDER_CONFIRMED:123", false);
        assertThat(bells).isEmpty();
    }

    @Test
    void cancelled_staffBellOnlyWhenCustomerCancels() {
        order.setStatus(RentalOrderStatus.CANCELLED);
        order.setCancelledBy(CancelledBy.STAFF);
        on(NotificationKind.ORDER_CANCELLED, 123);
        assertThat(bells).containsExactly("3 ORDER_CANCELLED:123");
        verifyEmail(NotificationKind.ORDER_CANCELLED, "ORDER_CANCELLED:123", false);

        order.setCancelledBy(CancelledBy.CUSTOMER);
        on(NotificationKind.ORDER_CANCELLED, 123);
        assertThat(bells).hasSize(3);
    }

    /** Giờ yên tĩnh chỉ cho email do job tạo: tiền VNPay về trễ cũng là SYSTEM hủy nhưng do khách vừa trả tiền. */
    @Test
    void cancelledBySystem_quietOnlyForNoShow() {
        order.setStatus(RentalOrderStatus.CANCELLED);
        order.setCancelledBy(CancelledBy.SYSTEM);
        order.setCancelReason("Khách không tới nhận đồ");
        on(NotificationKind.ORDER_CANCELLED, 123);
        verifyEmail(NotificationKind.ORDER_CANCELLED, "ORDER_CANCELLED:123", true);

        order.setCancelReason(OrderService.LATE_PAYMENT_REASON);
        on(NotificationKind.ORDER_CANCELLED, 123);
        verifyEmail(NotificationKind.ORDER_CANCELLED, "ORDER_CANCELLED:123", false);
    }

    @Test
    void reminderAndOverdue_keyHasDate_quiet() {
        order.setStatus(RentalOrderStatus.PICKED_UP);
        on(NotificationKind.RETURN_REMINDER, 123);
        verifyEmail(NotificationKind.RETURN_REMINDER, "RETURN_REMINDER:123:2026-12-27", true);
        assertThat(bells).containsExactly("3 RETURN_REMINDER:123:2026-12-27");

        order.setOverdueSince(LocalDate.parse("2026-12-28"));
        on(NotificationKind.ORDER_OVERDUE, 123);
        verifyEmail(NotificationKind.ORDER_OVERDUE, "ORDER_OVERDUE:123:2026-12-28", true);
        assertThat(bells).contains("1 ORDER_OVERDUE:123:2026-12-28").hasSize(4);
    }

    /** Tới lượt báo thì đơn đã khác: không gửi tin sai. */
    @Test
    void orderMovedOn_nothingSaid() {
        order.setStatus(RentalOrderStatus.CANCELLED);
        on(NotificationKind.ORDER_CONFIRMED, 123);
        order.setStatus(RentalOrderStatus.RETURNED);
        order.setOverdueSince(LocalDate.parse("2026-12-28"));
        on(NotificationKind.RETURN_REMINDER, 123);
        on(NotificationKind.ORDER_OVERDUE, 123);
        assertThat(bells).isEmpty();
        verify(emails, never()).enqueue(any(), any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void extension_staffBellOnlyWhenCustomerExtends_orFailed() {
        OrderExtension e = new OrderExtension();
        e.setId(5L);
        e.setOrder(order);
        e.setOldEndDate(order.getEndDate());
        e.setNewEndDate(order.getEndDate().plusDays(2));
        e.setFee(600_000L);
        e.setCreatedBy(new User());
        given(extensions.findById(5L)).willReturn(Optional.of(e));

        on(NotificationKind.ORDER_EXTENDED, 5);
        assertThat(bells).containsExactly("3 ORDER_EXTENDED:5");
        on(NotificationKind.EXTENSION_FAILED, 5);
        assertThat(bells).contains("1 EXTENSION_FAILED:5");
        e.setCreatedBy(null);
        on(NotificationKind.ORDER_EXTENDED, 5);
        assertThat(bells).contains("1 ORDER_EXTENDED:5", "2 ORDER_EXTENDED:5");
    }

    @Test
    void fitting_whoGetsWhat() {
        User customer = new User();
        customer.setId(3L);
        customer.setEmail(EMAIL);
        FittingAppointment f = new FittingAppointment();
        f.setId(12L);
        f.setUser(customer);
        f.setStore(new Store());
        f.setCustomerName("Minh Anh");
        f.setCustomerPhone("0912345678");
        f.setFitDate(LocalDate.parse("2026-12-26"));
        f.setSlotHour(9);
        given(fittings.findById(12L)).willReturn(Optional.of(f));

        on(NotificationKind.FITTING_BOOKED, 12);
        assertThat(bells).containsExactly("3 FITTING_BOOKED:12", "1 FITTING_BOOKED:12", "2 FITTING_BOOKED:12");
        bells.clear();
        on(NotificationKind.FITTING_CANCELLED, 12);
        assertThat(bells).containsExactly("3 FITTING_CANCELLED:12");
        bells.clear();
        on(NotificationKind.FITTING_CANCELLED_BY_CUSTOMER, 12);
        assertThat(bells).containsExactly("1 FITTING_CANCELLED_BY_CUSTOMER:12", "2 FITTING_CANCELLED_BY_CUSTOMER:12");
        verify(emails, times(2)).enqueue(any(), anyString(), eq(EMAIL), any(), any(), eq(false));
    }

    /** Luồng thông báo hỏng thì chỉ ghi log: đơn đã commit từ trước. */
    @Test
    void anyError_neverThrows() {
        given(orders.findById(anyLong())).willReturn(Optional.empty());
        assertThatCode(() -> on(NotificationKind.ORDER_CONFIRMED, 9)).doesNotThrowAnyException();
        verifyNoInteractions(emails);

        willThrow(new DataAccessResourceFailureException("db down")).given(txManager).getTransaction(any());
        assertThatCode(() -> on(NotificationKind.ORDER_CONFIRMED, 123)).doesNotThrowAnyException();
    }
}
