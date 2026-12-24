package com.rentwear.rental.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.order.dto.CancellationDto;

class CancellationPolicyTest {
    // Nhận 20/12/2026 → 0h 20/12 giờ VN = 19/12 17:00Z → mốc miễn phí (48 giờ trước) = 17/12 17:00Z
    private static final Instant FREE_UNTIL = Instant.parse("2026-12-17T17:00:00Z");

    private final CancellationPolicy policy = new CancellationPolicy(policies());

    private static RentalPolicies policies() {
        RentalPolicies p = mock(RentalPolicies.class);
        given(p.freeCancelHours()).willReturn(48);
        given(p.cancelFeePercent()).willReturn(30);
        return p;
    }

    // rentalFee 1.234.567 → 30% = 370.370,1 → làm tròn xuống nghìn = 370.000
    private static RentalOrder order(RentalOrderStatus status) {
        RentalOrder o = new RentalOrder();
        o.setStatus(status);
        o.setStartDate(LocalDate.parse("2026-12-20"));
        o.setRentalFee(1_234_567L);
        o.setDepositAmount(1_500_000L);
        o.setTotalAmount(2_734_567L);
        return o;
    }

    @Test
    void confirmed_upToFreeUntil_noFee_fullRefund() {
        for (Instant now : new Instant[] {FREE_UNTIL.minusSeconds(3600), FREE_UNTIL}) {
            CancellationDto c = policy.preview(order(RentalOrderStatus.CONFIRMED), now);
            assertThat(c).isEqualTo(new CancellationDto(true, FREE_UNTIL, 0L, 2_734_567L));
        }
    }

    @Test
    void confirmed_afterFreeUntil_fee30Percent_roundedDownToThousand() {
        for (Instant now : new Instant[] {FREE_UNTIL.plusSeconds(1), Instant.parse("2026-12-19T16:59:59Z")}) {
            CancellationDto c = policy.preview(order(RentalOrderStatus.CONFIRMED), now);
            assertThat(c).isEqualTo(new CancellationDto(true, FREE_UNTIL, 370_000L, 2_364_567L));
        }
    }

    // Giảm 234.567 → thực thu 1.000.000 → phí 30% = 300.000; hoàn = tổng đã giảm 2.500.000 − 300.000
    @Test
    void discountedOrder_feeOnNetRentalFee_refundIsPaidAmountMinusFee() {
        RentalOrder o = order(RentalOrderStatus.CONFIRMED);
        o.setVoucherCode("CHAOBAN");
        o.setDiscountAmount(234_567L);
        o.setTotalAmount(2_500_000L);
        assertThat(o.getNetRentalFee()).isEqualTo(1_000_000L);
        assertThat(policy.preview(o, FREE_UNTIL)).isEqualTo(new CancellationDto(true, FREE_UNTIL, 0L, 2_500_000L));
        assertThat(policy.preview(o, FREE_UNTIL.plusSeconds(1)))
                .isEqualTo(new CancellationDto(true, FREE_UNTIL, 300_000L, 2_200_000L));
    }

    @Test
    void confirmed_fromStartDateVN_notAllowed_requireThrowsCancelTooLate() {
        // 19/12 17:00Z = 0h 20/12 giờ VN (UTC vẫn là 19/12): đã tới ngày nhận
        Instant startDayVN = Instant.parse("2026-12-19T17:00:00Z");
        RentalOrder o = order(RentalOrderStatus.CONFIRMED);
        assertThat(policy.preview(o, startDayVN)).isEqualTo(CancellationDto.NOT_ALLOWED);
        assertThatThrownBy(() -> policy.require(o, startDayVN))
                .hasFieldOrPropertyWithValue("code", "CANCEL_TOO_LATE")
                .hasMessage("Đã đến ngày nhận đồ, vui lòng liên hệ cửa hàng để hủy");
    }

    @Test
    void pending_anyTime_noFee_noRefund() {
        CancellationDto c = policy.preview(order(RentalOrderStatus.PENDING_PAYMENT), FREE_UNTIL.plusSeconds(60));
        assertThat(c).isEqualTo(new CancellationDto(true, FREE_UNTIL, 0L, 0L));
    }

    @Test
    void unpaidPayOnPickup_noFee_noRefund_evenAfterFreeUntil_butNotFromStartDate() {
        RentalOrder o = order(RentalOrderStatus.CONFIRMED);
        o.setPayOnPickup(true);
        assertThat(policy.preview(o, FREE_UNTIL.plusSeconds(60)))
                .isEqualTo(new CancellationDto(true, FREE_UNTIL, 0L, 0L));
        assertThatThrownBy(() -> policy.require(o, Instant.parse("2026-12-19T17:00:00Z")))
                .hasFieldOrPropertyWithValue("code", "CANCEL_TOO_LATE");

        // Đã thu tiền rồi thì theo luật như đơn trả online
        o.setPaidAt(FREE_UNTIL);
        assertThat(policy.preview(o, FREE_UNTIL.plusSeconds(60)))
                .isEqualTo(new CancellationDto(true, FREE_UNTIL, 370_000L, 2_364_567L));
    }

    @Test
    void otherStatuses_notAllowed_requireThrowsInvalidOrderStatus() {
        for (RentalOrderStatus s : new RentalOrderStatus[] {RentalOrderStatus.EXPIRED, RentalOrderStatus.CANCELLED,
                RentalOrderStatus.PICKED_UP, RentalOrderStatus.RETURNED, RentalOrderStatus.COMPLETED}) {
            RentalOrder o = order(s);
            assertThat(policy.preview(o, FREE_UNTIL.minusSeconds(3600)).allowed()).isFalse();
            assertThatThrownBy(() -> policy.require(o, FREE_UNTIL.minusSeconds(3600)))
                    .hasFieldOrPropertyWithValue("code", "INVALID_ORDER_STATUS");
        }
    }
}
