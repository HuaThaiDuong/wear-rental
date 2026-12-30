package com.rentwear.policy.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.rentwear.common.ApiException;
import com.rentwear.policy.PolicyChange;
import com.rentwear.policy.PolicyChangeRepository;
import com.rentwear.policy.RentalPolicy;
import com.rentwear.policy.RentalPolicyRepository;
import com.rentwear.user.User;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

class SettingsServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-22T03:00:00Z");

    private final RentalPolicyRepository policies = mock();
    private final PolicyChangeRepository changes = mock();
    private final EntityManager em = mock();
    private final SettingsService service = new SettingsService(policies, changes, em, Clock.fixed(NOW, ZoneOffset.UTC));
    private final User admin = new User();

    SettingsServiceTest() {
        admin.setId(1L);
        admin.setFullName("Quản trị RentWear");
        given(em.getReference(User.class, 1L)).willReturn(admin);
    }

    private RentalPolicy policy(String code, String name, long value, long min, long max) {
        RentalPolicy p = new RentalPolicy();
        ReflectionTestUtils.setField(p, "code", code);
        ReflectionTestUtils.setField(p, "name", name);
        ReflectionTestUtils.setField(p, "minValue", min);
        ReflectionTestUtils.setField(p, "maxValue", max);
        p.setValue(value);
        given(em.find(RentalPolicy.class, code, LockModeType.PESSIMISTIC_WRITE)).willReturn(p);
        return p;
    }

    private static void assertError(Runnable call, String code, String message) {
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class).hasMessage(message)
                .extracting("code").isEqualTo(code);
    }

    @Test
    void outOfRange_is400_withLimitsInMessage() {
        policy("LATE_FEE_PERCENT_PER_DAY", "Phí trả trễ", 50, 0, 300);
        assertError(() -> service.update("LATE_FEE_PERCENT_PER_DAY", 1000, 1L), "POLICY_OUT_OF_RANGE",
                "Giá trị từ 0 đến 300");
        assertError(() -> service.update("LATE_FEE_PERCENT_PER_DAY", -1, 1L), "POLICY_OUT_OF_RANGE",
                "Giá trị từ 0 đến 300");
        verify(changes, never()).save(any());
    }

    @Test
    void crossRule_bothDirections_is400() {
        policy("MIN_RENTAL_DAYS", "Số ngày thuê tối thiểu", 5, 1, 30);
        policy("MAX_RENTAL_DAYS", "Số ngày thuê tối đa", 14, 1, 60);
        String msg = "Số ngày thuê tối thiểu không được lớn hơn Số ngày thuê tối đa";
        assertError(() -> service.update("MIN_RENTAL_DAYS", 15, 1L), "POLICY_CONFLICT", msg);
        assertError(() -> service.update("MAX_RENTAL_DAYS", 4, 1L), "POLICY_CONFLICT", msg);
        assertThat(service.update("MAX_RENTAL_DAYS", 5, 1L).value()).isEqualTo(5L);
    }

    @Test
    void crossRule_leadDays() {
        policy("MIN_LEAD_DAYS", "Đặt trước tối thiểu", 0, 0, 30);
        policy("BOOKING_WINDOW_DAYS", "Đặt trước tối đa", 10, 7, 365);
        assertError(() -> service.update("MIN_LEAD_DAYS", 11, 1L), "POLICY_CONFLICT",
                "Đặt trước tối thiểu không được lớn hơn Đặt trước tối đa");
        assertThat(service.update("MIN_LEAD_DAYS", 10, 1L).value()).isEqualTo(10L);
    }

    @Test
    void sameValue_writesNothing() {
        RentalPolicy p = policy("FREE_CANCEL_HOURS", "Hủy miễn phí", 72, 0, 336);
        assertThat(service.update("FREE_CANCEL_HOURS", 72, 1L).value()).isEqualTo(72L);
        verify(changes, never()).save(any());
        assertThat(p.getUpdatedBy()).isNull();
    }

    @Test
    void validChange_savesHistory_andWhoWhen() {
        RentalPolicy p = policy("FREE_CANCEL_HOURS", "Hủy miễn phí", 72, 0, 336);
        var dto = service.update("FREE_CANCEL_HOURS", 48, 1L);
        ArgumentCaptor<PolicyChange> saved = ArgumentCaptor.forClass(PolicyChange.class);
        verify(changes).save(saved.capture());
        assertThat(saved.getValue()).extracting("code", "oldValue", "newValue", "changedBy", "changedAt")
                .containsExactly("FREE_CANCEL_HOURS", 72L, 48L, admin, NOW);
        assertThat(p.getValue()).isEqualTo(48L);
        assertThat(dto.updatedAt()).isEqualTo(NOW);
        assertThat(dto.updatedByName()).isEqualTo("Quản trị RentWear");
    }

    @Test
    void unknownCode_is404() {
        assertError(() -> service.update("NOPE", 1, 1L), "NOT_FOUND", "Không tìm thấy cài đặt");
    }
}
