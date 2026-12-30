package com.rentwear.rental;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.rentwear.common.ApiException;
import com.rentwear.config.TimeConfig;

class RentalDatesTest {

    // Múi giờ lấy từ bean Clock thật, để test bắt được nếu TimeConfig lỡ đổi sang UTC
    private static RentalDates at(String instant) {
        return at(instant, 1);
    }

    private static RentalDates at(String instant, int minLeadDays) {
        RentalPolicies policies = mock(RentalPolicies.class);
        given(policies.minLeadDays()).willReturn(minLeadDays);
        given(policies.sameDayCutoffHour()).willReturn(18);
        given(policies.bookingWindowDays()).willReturn(90);
        given(policies.minRentalDays()).willReturn(1);
        given(policies.maxRentalDays()).willReturn(14);
        Clock clock = Clock.fixed(Instant.parse(instant), new TimeConfig().clock().getZone());
        return new RentalDates(clock, policies);
    }

    // 14/12/2026 10:00 giờ VN
    private final RentalDates dates = at("2026-12-14T03:00:00Z");

    private static LocalDate d(String s) {
        return LocalDate.parse(s);
    }

    private static void assertInvalid(Runnable call, String message) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("INVALID_DATES");
                    assertThat(ex.getMessage()).isEqualTo(message);
                });
    }

    @Test
    void startToday_invalid_startTomorrow_ok() {
        assertInvalid(() -> dates.validate(d("2026-12-14"), d("2026-12-16")), "Ngày nhận sớm nhất là 15/12/2026");
        assertThat(dates.validate(d("2026-12-15"), d("2026-12-17"))).isEqualTo(3);
    }

    @Test
    void minLeadDaysZero_startToday_ok_yesterday_invalid() {
        RentalDates sameDay = at("2026-12-14T03:00:00Z", 0);
        assertThat(sameDay.firstStartDate()).isEqualTo(d("2026-12-14"));
        assertThat(sameDay.validate(d("2026-12-14"), d("2026-12-14"))).isEqualTo(1);
        assertInvalid(() -> sameDay.validate(d("2026-12-13"), d("2026-12-14")), "Ngày nhận sớm nhất là 14/12/2026");
    }

    @Test
    void minLeadDaysZero_cutoff18h_1759Today_1800Tomorrow() {
        // 17:59 và 18:00 ngày 14/12 giờ VN
        RentalDates before = at("2026-12-14T10:59:59Z", 0);
        assertThat(before.firstStartDate()).isEqualTo(d("2026-12-14"));
        assertThat(before.validate(d("2026-12-14"), d("2026-12-15"))).isEqualTo(2);

        RentalDates after = at("2026-12-14T11:00:00Z", 0);
        assertThat(after.firstStartDate()).isEqualTo(d("2026-12-15"));
        assertInvalid(() -> after.validate(d("2026-12-14"), d("2026-12-15")), "Ngày nhận sớm nhất là 15/12/2026");

        // 0h hôm sau: lại nhận được trong ngày
        assertThat(at("2026-12-14T17:00:00Z", 0).firstStartDate()).isEqualTo(d("2026-12-15"));
    }

    @Test
    void walkIn_ignoresLeadDaysAndCutoff_keepsOtherRules() {
        // 20:00 ngày 14/12, quá giờ chốt 18h và MIN_LEAD_DAYS = 1
        RentalDates evening = at("2026-12-14T13:00:00Z", 1);
        assertThat(evening.validateWalkIn(d("2026-12-14"), d("2026-12-14"))).isEqualTo(1);
        assertInvalid(() -> evening.validateWalkIn(d("2026-12-13"), d("2026-12-14")), "Ngày nhận sớm nhất là 14/12/2026");
        assertThat(evening.validateWalkIn(d("2027-03-14"), d("2027-03-14"))).isEqualTo(1);
        assertInvalid(() -> evening.validateWalkIn(d("2027-03-15"), d("2027-03-15")), "Ngày nhận muộn nhất là 14/03/2027");
        assertInvalid(() -> evening.validateWalkIn(d("2026-12-14"), d("2026-12-28")), "Thời gian thuê từ 1 đến 14 ngày");
        assertInvalid(() -> evening.validateWalkIn(d("2026-12-14"), null), "Vui lòng chọn ngày nhận và ngày trả");
    }

    @Test
    void cutoffOnlyAppliesToSameDay_leadDaysOne_unchanged() {
        assertThat(at("2026-12-14T13:00:00Z", 1).firstStartDate()).isEqualTo(d("2026-12-15"));
    }

    @Test
    void sameDay_isOneDay() {
        assertThat(dates.validate(d("2026-12-20"), d("2026-12-20"))).isEqualTo(1);
    }

    @Test
    void fourteenDays_ok_fifteenDays_invalid() {
        assertThat(dates.validate(d("2026-12-20"), d("2027-01-02"))).isEqualTo(14);
        assertInvalid(() -> dates.validate(d("2026-12-20"), d("2027-01-03")), "Thời gian thuê từ 1 đến 14 ngày");
    }

    @Test
    void bookingWindow_lastStartIs90DaysAhead() {
        assertThat(dates.firstStartDate()).isEqualTo(d("2026-12-15"));
        assertThat(dates.lastStartDate()).isEqualTo(d("2027-03-14"));
        assertThat(dates.validate(d("2027-03-14"), d("2027-03-15"))).isEqualTo(2);
        assertInvalid(() -> dates.validate(d("2027-03-15"), d("2027-03-16")), "Ngày nhận muộn nhất là 14/03/2027");
    }

    @Test
    void endBeforeStart_invalid() {
        assertInvalid(() -> dates.validate(d("2026-12-20"), d("2026-12-19")), "Ngày trả phải bằng hoặc sau ngày nhận");
    }

    @Test
    void missingDate_invalid() {
        assertInvalid(() -> dates.validate(null, d("2026-12-19")), "Vui lòng chọn ngày nhận và ngày trả");
    }

    @Test
    void todayFollowsVietnamTime() {
        // 23:30 ngày 14/12 giờ VN (16:30 UTC): vẫn là 14/12
        RentalDates lateEvening = at("2026-12-14T16:30:00Z");
        assertThat(lateEvening.today()).isEqualTo(d("2026-12-14"));
        assertThat(lateEvening.validate(d("2026-12-15"), d("2026-12-15"))).isEqualTo(1);

        // 00:30 ngày 15/12 giờ VN (17:30 UTC ngày 14/12): đã sang 15/12, nhận 15/12 thành lỗi
        RentalDates afterMidnight = at("2026-12-14T17:30:00Z");
        assertThat(afterMidnight.today()).isEqualTo(d("2026-12-15"));
        assertInvalid(() -> afterMidnight.validate(d("2026-12-15"), d("2026-12-15")),
                "Ngày nhận sớm nhất là 16/12/2026");
    }
}
