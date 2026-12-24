package com.rentwear.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.rentwear.fitting.FittingAppointment;
import com.rentwear.fitting.FittingItem;
import com.rentwear.notification.NotificationKind;
import com.rentwear.notification.NotificationTexts;
import com.rentwear.notification.NotificationTexts.Text;
import com.rentwear.product.Product;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.extension.OrderExtension;
import com.rentwear.store.Store;

/** Câu chữ (NotificationTexts) và khung email. */
class EmailTemplatesTest {
    private static final Set<NotificationKind> ORDER = EnumSet.range(NotificationKind.ORDER_CONFIRMED,
            NotificationKind.ORDER_RETURNED);
    private static final Set<NotificationKind> EXTENSION = EnumSet.of(NotificationKind.ORDER_EXTENDED,
            NotificationKind.EXTENSION_FAILED);
    private static final String LINK = "https://web.vn/account/rentals/123\"";

    private final EmailTemplates templates = new EmailTemplates("https://web.vn");
    private final Store store = new Store();
    private final RentalOrder order = new RentalOrder();
    private final OrderExtension extension = new OrderExtension();
    private final FittingAppointment fitting = new FittingAppointment();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(store, "name", "RentWear USTH");
        ReflectionTestUtils.setField(store, "address", "Tòa A21, 18 Hoàng Quốc Việt");
        ReflectionTestUtils.setField(store, "city", "Hà Nội");
        ReflectionTestUtils.setField(store, "phone", "0824160205");
        order.setId(123L);
        order.setUserId(3L);
        order.setStore(store);
        order.setStatus(RentalOrderStatus.CONFIRMED);
        order.setCustomerName("Nguyễn Minh Anh");
        order.setCustomerPhone("0912345678");
        order.setStartDate(LocalDate.parse("2026-12-25"));
        order.setEndDate(LocalDate.parse("2026-12-27"));
        order.setRentalFee(1_800_000L);
        order.setDepositAmount(3_000_000L);
        order.setTotalAmount(4_800_000L);
        for (int n = 0; n < 2; n++) {
            RentalOrderItem i = new RentalOrderItem();
            i.setProductName("Vest nam 6 cúc");
            i.setSize(ProductSize.M);
            i.setColor("Đen");
            order.getItems().add(i);
        }
        extension.setId(5L);
        extension.setOrder(order);
        extension.setOldEndDate(LocalDate.parse("2026-12-27"));
        extension.setNewEndDate(LocalDate.parse("2026-12-29"));
        extension.setFee(600_000L);
        Product product = new Product();
        product.setName("Áo dài cưới");
        FittingItem item = new FittingItem();
        item.setProduct(product);
        item.setSize(ProductSize.L);
        fitting.setId(12L);
        fitting.setStore(store);
        fitting.setCustomerName("Nguyễn Minh Anh");
        fitting.setCustomerPhone("0912345678");
        fitting.setFitDate(LocalDate.parse("2026-12-26"));
        fitting.setSlotHour(9);
        fitting.getItems().add(item);
    }

    private EmailTemplates.Email email(NotificationKind kind) {
        return ORDER.contains(kind) ? templates.order(kind, order)
                : EXTENSION.contains(kind) ? templates.extension(kind, extension) : templates.fitting(kind, fitting);
    }

    private Text customer(NotificationKind kind) {
        return ORDER.contains(kind) ? NotificationTexts.customer(kind, order)
                : EXTENSION.contains(kind) ? NotificationTexts.customer(kind, extension)
                        : NotificationTexts.customer(kind, fitting);
    }

    private Text staff(NotificationKind kind) {
        return ORDER.contains(kind) ? NotificationTexts.staff(kind, order)
                : EXTENSION.contains(kind) ? NotificationTexts.staff(kind, extension)
                        : NotificationTexts.staff(kind, fitting);
    }

    /** Đủ bảng contract 3.4: ai có chuông, ai có email, link đi đâu. */
    @ParameterizedTest
    @EnumSource(NotificationKind.class)
    void everyKind_hasTextsAndLinks(NotificationKind kind) {
        String page = kind.name().startsWith("FITTING") ? "/account/fittings" : "/account/rentals/123";
        if (kind == NotificationKind.FITTING_CANCELLED_BY_CUSTOMER) {
            assertThatThrownBy(() -> customer(kind)).isInstanceOf(IllegalArgumentException.class);
        } else {
            assertThat(customer(kind).title()).isNotBlank();
            assertThat(customer(kind).body()).endsWith(".").doesNotContain("null");
            assertThat(customer(kind).link()).isEqualTo(page);
            assertThat(email(kind).subject()).startsWith(customer(kind).title());
            assertThat(email(kind).html()).contains("href=\"https://web.vn" + page + "\"").doesNotContain("null");
        }
        if (Set.of(NotificationKind.RETURN_REMINDER, NotificationKind.ORDER_RETURNED, NotificationKind.FITTING_CANCELLED)
                .contains(kind)) {
            assertThatThrownBy(() -> staff(kind)).isInstanceOf(IllegalArgumentException.class);
        } else {
            assertThat(staff(kind).body()).contains("Nguyễn Minh Anh").endsWith(".").doesNotContain("null");
            assertThat(staff(kind).link()).isEqualTo(kind.name().startsWith("FITTING")
                    ? "/staff/fittings?date=2026-12-26" : "/staff/orders/123");
        }
    }

    @Test
    void longestInputs_stillFitColumns() {
        order.setCustomerName("A".repeat(100));
        order.setCustomerPhone("0".repeat(20));
        order.setCancelledBy(CancelledBy.STAFF);
        order.setCancelReason("B".repeat(255));
        order.setCancelFee(900_000_000L);
        order.setRefundAmount(900_000_000L);
        extension.setFailReason("C".repeat(255));
        fitting.setCustomerName("A".repeat(100));
        fitting.setCustomerPhone("0".repeat(20));
        fitting.setCancelReason("D".repeat(255));
        for (NotificationKind kind : NotificationKind.values()) {
            for (Function<NotificationKind, Text> f
                    : List.<Function<NotificationKind, Text>>of(this::customer, this::staff)) {
                try {
                    Text t = f.apply(kind);
                    assertThat(t.title().length()).isLessThanOrEqualTo(150);
                    assertThat(t.body().length()).isLessThanOrEqualTo(500);
                } catch (IllegalArgumentException noSuchReceiver) {
                    // everyKind_hasTextsAndLinks kiểm phần này
                }
            }
        }
    }

    @Test
    void userInput_escapedEverywhere_vietnameseKept() {
        order.setCustomerName("<b>Minh</b> & \"Anh\"");
        order.setCancelledBy(CancelledBy.STAFF);
        order.setCancelReason("<script>alert(1)</script>");
        order.getItems().getFirst().setProductName("<img src=x>");
        String html = templates.order(NotificationKind.ORDER_CANCELLED, order).html();
        assertThat(html).doesNotContain("<b>", "<script>", "<img")
                .contains("&lt;b&gt;Minh&lt;/b&gt; &amp; &quot;Anh&quot;", "&lt;script&gt;", "&lt;img src=x&gt;",
                        "Ngày nhận", "Tòa A21, 18 Hoàng Quốc Việt, Hà Nội", "0824160205", "max-width:600px");
        // Chuông là chữ thường, frontend tự escape
        assertThat(NotificationTexts.customer(NotificationKind.ORDER_CANCELLED, order).body())
                .contains("<script>alert(1)</script>");
    }

    @Test
    void confirmed_matchesContractSample_codMentionsAmount_walkInAlreadyPickedUp() {
        assertThat(customer(NotificationKind.ORDER_CONFIRMED)).isEqualTo(new Text("Đặt thuê thành công",
                "Đơn RW000123, nhận đồ ngày 25/12/2026.", "/account/rentals/123"));
        assertThat(email(NotificationKind.ORDER_CONFIRMED).html())
                .contains("Vest nam 6 cúc (M, Đen) × 2", "4.800.000đ", LINK).doesNotContain("Giảm giá");

        order.setPayOnPickup(true);
        assertThat(customer(NotificationKind.ORDER_CONFIRMED).body())
                .isEqualTo("Đơn RW000123, nhận đồ ngày 25/12/2026. Thanh toán 4.800.000đ khi nhận đồ.");

        order.setStatus(RentalOrderStatus.PICKED_UP);
        order.setVoucherCode("CHAOBAN");
        order.setDiscountAmount(100_000L);
        assertThat(customer(NotificationKind.ORDER_CONFIRMED).body())
                .isEqualTo("Đơn RW000123 đã giao đồ, trả đồ ngày 27/12/2026.");
        assertThat(email(NotificationKind.ORDER_CONFIRMED).html()).contains("Giảm giá (CHAOBAN)", "−100.000đ");
    }

    @Test
    void returned_feesAndDeposit() {
        order.setStatus(RentalOrderStatus.RETURNED);
        order.setLateFee(300_000L);
        order.setDamageFee(0L);
        order.setDepositRefund(2_700_000L);
        assertThat(customer(NotificationKind.ORDER_RETURNED).body()).isEqualTo("Đơn RW000123 đã trả đủ đồ. Phí trễ "
                + "300.000đ, phí hư hỏng 0đ. Cửa hàng sẽ hoàn cọc 2.700.000đ.");
        order.setStatus(RentalOrderStatus.COMPLETED);
        assertThat(customer(NotificationKind.ORDER_RETURNED).body()).endsWith("Đã hoàn cọc 2.700.000đ.");
        order.setDepositRefund(0L);
        order.setExtraCharge(500_000L);
        order.setStatus(RentalOrderStatus.RETURNED);
        assertThat(customer(NotificationKind.ORDER_RETURNED).body()).endsWith("bạn cần thanh toán thêm 500.000đ.");
    }

    @Test
    void reminder_listsOnlyItemsStillHeld() {
        order.getItems().getFirst().setReturnedAt(Instant.now());
        assertThat(email(NotificationKind.RETURN_REMINDER).html()).contains("Vest nam 6 cúc (M, Đen) × 1");
    }

    /** Đơn tại quầy không gắn tài khoản: khách không mở được trang đơn. */
    @Test
    void orderWithoutAccount_buttonGoesHome() {
        order.setUserId(null);
        assertThat(email(NotificationKind.ORDER_CONFIRMED).html()).contains("href=\"https://web.vn\"")
                .doesNotContain("/account/");
    }

    @Test
    void passwordReset_linkAndExpiryInVietnamTime() {
        String html = templates.passwordReset("<i>A</i>", "https://web.vn/reset-password?token=abc_-1",
                Instant.parse("2026-12-24T08:30:00Z"), store).html();
        assertThat(html).contains("href=\"https://web.vn/reset-password?token=abc_-1\"", "15:30 ngày 24/12/2026",
                "&lt;i&gt;A&lt;/i&gt;");
        assertThat(templates.passwordChanged("A", Instant.now(), null).html())
                .contains("Nếu không phải bạn, liên hệ cửa hàng ngay");
    }
}
