package com.rentwear.voucher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.config.TimeConfig;
import com.rentwear.product.Product;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.cart.CartItem;
import com.rentwear.rental.cart.CartItemRepository;
import com.rentwear.voucher.VoucherRedemptionRepository.Usage;
import com.rentwear.voucher.VoucherService.Amounts;
import com.rentwear.voucher.VoucherService.Evaluation;
import com.rentwear.voucher.dto.VoucherCheckRequest;
import com.rentwear.voucher.dto.VoucherOption;
import com.rentwear.voucher.dto.VoucherQuote;

class VoucherServiceTest {
    private static final Long USER = 3L;
    // 23:30 UTC ngày 15 = 6:30 ngày 16/12 giờ VN
    private static final Instant NOW = Instant.parse("2026-12-15T23:30:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-16");
    private static final Amounts CART = new Amounts(1_800_000, 3_000_000);

    private final VoucherRepository voucherRepository = mock();
    private final VoucherRedemptionRepository redemptions = mock();
    private final CartItemRepository cart = mock();
    private final OrderExpiryService expiry = mock();
    private final PlatformTransactionManager txManager = mock();
    private final VoucherService service = new VoucherService(voucherRepository, redemptions, cart, expiry,
            new TransactionTemplate(txManager), Clock.fixed(NOW, TimeConfig.VIETNAM));
    private Voucher voucher;

    @BeforeEach
    void setUp() {
        voucher = voucher(1L, "CHAOBAN", VoucherType.PERCENT, 10);
        voucher.setMaxDiscount(100_000L);
    }

    private static Voucher voucher(Long id, String code, VoucherType type, long value) {
        Voucher v = new Voucher();
        v.setId(id);
        v.setCode(code);
        v.setName("Mã " + code);
        v.setType(type);
        v.setValue(value);
        v.setStartDate(TODAY);
        v.setEndDate(TODAY);
        return v;
    }

    /** 2 bộ, 3 ngày, 300.000đ/ngày: tiền thuê 1.800.000đ, cọc 3.000.000đ. */
    private static CartItem line(Long id, LocalDate end) {
        Product p = new Product();
        p.setPricePerDay(300_000L);
        p.setDepositAmount(1_500_000L);
        CartItem c = new CartItem();
        c.setId(id);
        c.setProduct(p);
        c.setQuantity(2);
        c.setStartDate(LocalDate.parse("2026-12-20"));
        c.setEndDate(end);
        return c;
    }

    private static CartItem line(Long id) {
        return line(id, LocalDate.parse("2026-12-22"));
    }

    private Evaluation evaluate(Amounts a, long used, long mine) {
        return VoucherService.evaluate(voucher, a, used, mine, TODAY);
    }

    private static long discount(VoucherType type, long value, Long max, long rentalFee, long deposit) {
        Voucher v = voucher(1L, "MA1", type, value);
        v.setMaxDiscount(max);
        return VoucherService.evaluate(v, new Amounts(rentalFee, deposit), 0, 0, TODAY).discount();
    }

    // ---------- Điều kiện ----------

    @Test
    void refusals_checkedInContractOrder() {
        voucher.setMinRentalFee(2_000_000L);
        voucher.setUsageLimit(5);
        voucher.setStartDate(LocalDate.parse("2027-01-01"));
        voucher.setEndDate(LocalDate.parse("2027-01-31"));
        // Mọi điều kiện sau đều sai: mỗi lần sửa một điều kiện thì lộ lý do kế tiếp
        Amounts tiny = new Amounts(5_000, 0);
        assertThat(evaluate(tiny, 5, 1)).isEqualTo(new Evaluation(0, "Mã dùng được từ 01/01/2027"));
        voucher.setStartDate(LocalDate.parse("2026-12-01"));
        voucher.setEndDate(TODAY.minusDays(1));
        assertThat(evaluate(tiny, 5, 1).reason()).isEqualTo("Mã đã hết hạn");
        voucher.setEndDate(TODAY);
        assertThat(evaluate(tiny, 5, 1).reason()).isEqualTo("Mã áp dụng cho tiền thuê từ 2.000.000đ");
        voucher.setMinRentalFee(5_000L);
        assertThat(evaluate(tiny, 5, 1).reason()).isEqualTo("Mã đã hết lượt dùng");
        assertThat(evaluate(tiny, 4, 1).reason()).isEqualTo("Bạn đã dùng hết lượt của mã này");
        assertThat(evaluate(tiny, 4, 0).reason()).isEqualTo("Mã không giảm được cho đơn này");
        assertThat(evaluate(CART, 4, 0)).isEqualTo(new Evaluation(100_000, null));
    }

    // ---------- Tính tiền ----------

    @Test
    void percent_floorsToThousand_thenCapsAtMaxDiscount() {
        assertThat(discount(VoucherType.PERCENT, 15, null, 333_000, 500_000)).isEqualTo(49_000); // 49.950
        assertThat(discount(VoucherType.PERCENT, 10, 100_000L, 1_800_000, 3_000_000)).isEqualTo(100_000);
        assertThat(discount(VoucherType.PERCENT, 10, 200_000L, 1_800_000, 3_000_000)).isEqualTo(180_000);
        assertThat(discount(VoucherType.PERCENT, 1, null, 90_000, 100_000)).isZero(); // 900đ làm tròn còn 0
    }

    @Test
    void discount_neverExceedsRentalFee_andLeavesTenThousand() {
        assertThat(discount(VoucherType.FIXED, 500_000, null, 300_000, 1_000_000)).isEqualTo(300_000);
        // Không cọc: đơn còn đúng 10.000đ
        assertThat(discount(VoucherType.PERCENT, 100, null, 300_000, 0)).isEqualTo(290_000);
        assertThat(discount(VoucherType.FIXED, 500_000, null, 300_000, 4_000)).isEqualTo(294_000);
        assertThat(discount(VoucherType.FIXED, 5_000, null, 10_000, 0)).isZero();
    }

    // ---------- Xem trước, gợi ý ----------

    @Test
    void check_quotesCart_afterExpiringOutsideTransaction_withoutLock() {
        given(cart.findByIdInAndUserIdOrderByIdAsc(List.of(7L), USER)).willReturn(List.of(line(7L)));
        given(voucherRepository.findByCode("CHAOBAN")).willReturn(Optional.of(voucher));

        VoucherQuote q = service.check(USER, new VoucherCheckRequest(" chaoban ", List.of(7L, 7L)));

        assertThat(q).isEqualTo(new VoucherQuote("CHAOBAN", "Mã CHAOBAN", 1_800_000, 3_000_000, 100_000, 4_700_000));
        InOrder order = inOrder(expiry, txManager);
        order.verify(expiry).expireOverdue();
        order.verify(txManager).getTransaction(any());
        verify(voucherRepository, never()).findWithLockByCode(any());
    }

    @Test
    void check_unknownOrPausedCode_notFound() {
        given(cart.findByIdInAndUserIdOrderByIdAsc(List.of(7L), USER)).willReturn(List.of(line(7L)));
        voucher.setActive(false);
        given(voucherRepository.findByCode("CHAOBAN")).willReturn(Optional.of(voucher));

        for (String code : List.of("CHAOBAN", "KHONGCO")) {
            assertThatThrownBy(() -> service.check(USER, new VoucherCheckRequest(code, List.of(7L))))
                    .hasFieldOrPropertyWithValue("code", "VOUCHER_NOT_FOUND")
                    .hasMessage("Mã giảm giá không tồn tại");
        }
    }

    @Test
    void check_otherUsersItem_notFound_differentDates_mismatch() {
        given(cart.findByIdInAndUserIdOrderByIdAsc(List.of(7L, 8L), USER)).willReturn(List.of(line(7L)));
        assertThatThrownBy(() -> service.check(USER, new VoucherCheckRequest("CHAOBAN", List.of(7L, 8L))))
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND");

        given(cart.findByIdInAndUserIdOrderByIdAsc(List.of(7L, 8L), USER))
                .willReturn(List.of(line(7L), line(8L, LocalDate.parse("2026-12-23"))));
        assertThatThrownBy(() -> service.check(USER, new VoucherCheckRequest("CHAOBAN", List.of(7L, 8L))))
                .hasFieldOrPropertyWithValue("code", "DATES_MISMATCH");
    }

    @Test
    void options_usableFirst_biggestDiscountFirst_refusedKeepReason() {
        given(cart.findByIdInAndUserIdOrderByIdAsc(List.of(7L), USER)).willReturn(List.of(line(7L)));
        Voucher big = voucher(2L, "LON", VoucherType.FIXED, 300_000);
        Voucher usedUp = voucher(3L, "HET", VoucherType.FIXED, 900_000);
        usedUp.setUsageLimit(1);
        Voucher mine = voucher(4L, "DADUNG", VoucherType.FIXED, 900_000);
        given(voucherRepository.findSuggested(TODAY)).willReturn(List.of(voucher, usedUp, big, mine));
        List<Long> ids = List.of(1L, 3L, 2L, 4L);
        given(redemptions.usages(ids)).willReturn(List.of(new Usage(3L, 1, 900_000), new Usage(4L, 1, 900_000)));
        given(redemptions.usagesOfUser(ids, USER)).willReturn(List.of(new Usage(4L, 1, 900_000)));

        assertThat(service.options(USER, List.of(7L))).containsExactly(
                new VoucherOption("LON", "Mã LON", 300_000, true, null),
                new VoucherOption("CHAOBAN", "Mã CHAOBAN", 100_000, true, null),
                new VoucherOption("DADUNG", "Mã DADUNG", 0, false, "Bạn đã dùng hết lượt của mã này"),
                new VoucherOption("HET", "Mã HET", 0, false, "Mã đã hết lượt dùng"));
    }

    @Test
    void options_emptyOrTooManyItems_validationError() {
        List<Long> tooMany = java.util.stream.LongStream.rangeClosed(1, 21).boxed().toList();
        for (List<Long> ids : List.of(List.<Long>of(), tooMany)) {
            assertThatThrownBy(() -> service.options(USER, ids))
                    .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        }
    }

    // ---------- Checkout, trả lại, bật lại ----------

    private static RentalOrder order(String voucherCode) {
        RentalOrder o = new RentalOrder();
        o.setId(123L);
        o.setUserId(USER);
        o.setVoucherCode(voucherCode);
        return o;
    }

    @Test
    void apply_locksOnFirstRead_thenRedeemSavesActiveUse() {
        given(voucherRepository.findWithLockByCode("CHAOBAN")).willReturn(Optional.of(voucher));
        RentalOrder o = order(null);

        VoucherService.Applied applied = service.apply(o, "CHAOBAN", List.of(line(7L)));
        service.redeem(applied, o);

        assertThat(o.getVoucherCode()).isEqualTo("CHAOBAN");
        assertThat(o.getDiscountAmount()).isEqualTo(100_000L);
        verify(voucherRepository, never()).findByCode(any());
        InOrder order = inOrder(voucherRepository, redemptions);
        order.verify(voucherRepository).findWithLockByCode("CHAOBAN");
        order.verify(redemptions).usages(List.of(1L));
        ArgumentCaptor<VoucherRedemption> saved = ArgumentCaptor.forClass(VoucherRedemption.class);
        verify(redemptions).save(saved.capture());
        VoucherRedemption r = saved.getValue();
        assertThat(r.getVoucher()).isSameAs(voucher);
        assertThat(r.getOrderId()).isEqualTo(123L);
        assertThat(r.getUserId()).isEqualTo(USER);
        assertThat(r.getDiscountAmount()).isEqualTo(100_000L);
        assertThat(r.getCreatedAt()).isEqualTo(NOW);
        assertThat(r.getReleasedAt()).isNull();
    }

    @Test
    void apply_lastUseTaken_refused_orderUntouched() {
        voucher.setUsageLimit(1);
        given(voucherRepository.findWithLockByCode("CHAOBAN")).willReturn(Optional.of(voucher));
        given(redemptions.usages(List.of(1L))).willReturn(List.of(new Usage(1L, 1, 100_000)));
        RentalOrder o = order(null);

        assertThatThrownBy(() -> service.apply(o, "CHAOBAN", List.of(line(7L))))
                .hasFieldOrPropertyWithValue("code", "VOUCHER_NOT_APPLICABLE")
                .hasMessage("Mã đã hết lượt dùng");
        assertThat(o.getVoucherCode()).isNull();
        assertThat(o.getDiscountAmount()).isZero();
    }

    @Test
    void releaseAndRestore_onlyForOrdersWithCode() {
        service.release(order(null), NOW);
        service.restore(order(null));
        verifyNoInteractions(redemptions);

        service.release(order("CHAOBAN"), NOW);
        service.restore(order("CHAOBAN"));
        verify(redemptions).releaseByOrderIds(List.of(123L), NOW);
        verify(redemptions).restoreByOrderId(123L);
    }
}
