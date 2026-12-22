package com.rentwear.rental.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;

class ReturnFeesTest {
    private static final LocalDate END = LocalDate.parse("2026-12-30");

    private final RentalPolicies policies = mock();
    private final ReturnFees fees = new ReturnFees(policies);

    @BeforeEach
    void setUp() {
        given(policies.lateFeePercentPerDay()).willReturn(50);
        given(policies.maxDamageFeePercent()).willReturn(80);
        given(policies.lostFeePercent()).willReturn(120);
    }

    @Test
    void onTime_noLateDays_noFee() {
        assertThat(fees.lateDays(END, END)).isZero();
        assertThat(fees.lateFee(300_000, 0)).isZero();
    }

    @Test
    void returnedEarly_noLateDays() {
        assertThat(fees.lateDays(END, END.minusDays(3))).isZero();
    }

    @Test
    void twoDaysLate_acrossNewYear() {
        assertThat(fees.lateDays(END, LocalDate.parse("2027-01-01"))).isEqualTo(2);
        assertThat(fees.lateFee(300_000, 2)).isEqualTo(300_000);
    }

    @Test
    void orderLateDays_onlyWhilePickedUp() {
        RentalOrder order = new RentalOrder();
        order.setEndDate(END);
        order.setStatus(RentalOrderStatus.PICKED_UP);
        assertThat(ReturnFees.lateDays(order, END)).isZero();
        assertThat(ReturnFees.lateDays(order, END.plusDays(3))).isEqualTo(3);
        order.setStatus(RentalOrderStatus.RETURNED);
        assertThat(ReturnFees.lateDays(order, END.plusDays(3))).isZero();
    }

    @Test
    void lateFee_roundedDownToThousandOnce() {
        // 155.500 × 50% = 77.750/ngày: 1 ngày → 77.000; 2 ngày = 155.500 → 155.000 (không phải 2 × 77.000)
        assertThat(fees.lateFee(155_500, 1)).isEqualTo(77_000);
        assertThat(fees.lateFee(155_500, 2)).isEqualTo(155_000);
    }

    @Test
    void damageAndLostFee_percentOfDeposit() {
        assertThat(fees.maxDamageFee(1_500_000)).isEqualTo(1_200_000);
        assertThat(fees.lostFee(1_500_000)).isEqualTo(1_800_000);
    }
}
