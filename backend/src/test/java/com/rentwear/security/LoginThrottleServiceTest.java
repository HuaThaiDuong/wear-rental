package com.rentwear.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;

// Câu đếm (cửa sổ 15 phút, hai request cùng lúc) chạy bằng SQL của Postgres: kiểm ở state/h12/skills/check.sh
class LoginThrottleServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-26T03:00:00Z");
    private static final Duration LOCK = Duration.ofMinutes(15);
    private static final String EMAIL = "a@b.vn";

    private final LoginThrottleRepository repository = mock();
    private final AuditService auditService = mock();
    private final LoginThrottleService service = new LoginThrottleService(repository,
            new SecurityProperties("", 5, LOCK, 3, Map.of()), auditService, Clock.fixed(NOW, ZoneOffset.UTC));

    private static LoginThrottle row(int failures, Instant lockedUntil) {
        LoginThrottle t = new LoginThrottle();
        t.setEmail(EMAIL);
        t.setFailures(failures);
        t.setLockedUntil(lockedUntil);
        return t;
    }

    private void nextFailureIs(LoginThrottle row) {
        given(repository.addFailure(EMAIL, NOW, NOW.minus(LOCK), NOW.plus(LOCK), 5)).willReturn(row);
    }

    @Test
    void notLocked_whenNoRow_noLock_orLockJustEnded() {
        assertThatCode(() -> service.requireNotLocked(EMAIL)).doesNotThrowAnyException();
        given(repository.findById(EMAIL)).willReturn(Optional.of(row(4, null)));
        assertThatCode(() -> service.requireNotLocked(EMAIL)).doesNotThrowAnyException();
        given(repository.findById(EMAIL)).willReturn(Optional.of(row(5, NOW)));
        assertThatCode(() -> service.requireNotLocked(EMAIL)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({"705000, 705, 12", "900000, 900, 15", "60000, 60, 1", "60001, 61, 2", "200, 1, 1"})
    void locked_tellsSecondsLeft_minutesRoundedUp(long millisLeft, long seconds, int minutes) {
        given(repository.findById(EMAIL)).willReturn(Optional.of(row(5, NOW.plusMillis(millisLeft))));

        assertThatThrownBy(() -> service.requireNotLocked(EMAIL))
                .hasFieldOrPropertyWithValue("code", "LOGIN_LOCKED")
                .hasFieldOrPropertyWithValue("retryAfterSeconds", seconds)
                .hasMessage("Bạn đã đăng nhập sai nhiều lần, thử lại sau " + minutes + " phút");
    }

    @Test
    void failuresBelowLimit_noError_noAudit() {
        nextFailureIs(row(4, null));

        assertThat(service.recordFailure(EMAIL)).isEmpty();
        verifyNoInteractions(auditService);
    }

    @Test
    void fifthFailure_locks_andAuditsOnce_evenWhenRequestsRace() {
        // Postgres làm tròn lên micro giây: vẫn phải là 900 giây, không phải 901
        nextFailureIs(row(5, NOW.plus(LOCK).plusNanos(500)));
        assertThat(service.recordFailure(EMAIL)).get()
                .hasFieldOrPropertyWithValue("code", "LOGIN_LOCKED")
                .hasFieldOrPropertyWithValue("retryAfterSeconds", 900L);

        nextFailureIs(row(6, NOW.plus(LOCK)));
        assertThat(service.recordFailure(EMAIL)).isPresent();

        verify(auditService).logAs(null, null, AuditAction.LOGIN_LOCKED, AuditTarget.EMAIL, null, EMAIL, null);
    }
}
