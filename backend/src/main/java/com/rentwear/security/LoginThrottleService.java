package com.rentwear.security;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.common.ApiException;

import lombok.RequiredArgsConstructor;

/**
 * Khóa tạm đăng nhập khi sai mật khẩu nhiều lần (contract Iter4 3.12). Đếm theo email đã chuẩn hóa, kể cả email
 * không có tài khoản. Khác với khóa tài khoản của admin (ACCOUNT_LOCKED).
 */
@Service
@RequiredArgsConstructor
public class LoginThrottleService {
    private final LoginThrottleRepository repository;
    private final SecurityProperties props;
    private final AuditService auditService;
    private final Clock clock;

    /** Đang khóa tạm thì ném LOGIN_LOCKED. */
    public void requireNotLocked(String email) {
        Instant now = clock.instant();
        repository.findById(email).map(LoginThrottle::getLockedUntil).filter(until -> until.isAfter(now))
                .ifPresent(until -> {
                    throw locked(until, now);
                });
    }

    /**
     * Ghi một lần sai. Có giá trị: lỗi LOGIN_LOCKED vì vừa đủ số lần. Trả về chứ không ném: ném ở đây thì
     * transaction bị hủy, mất luôn lần đếm này.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<ApiException> recordFailure(String email) {
        Instant now = clock.instant();
        LoginThrottle t = repository.addFailure(email, now, now.minus(props.loginLock()), now.plus(props.loginLock()),
                props.loginMaxFailures());
        if (t.getLockedUntil() == null) {
            return Optional.empty();
        }
        // Các request sai cùng lúc có thể đếm quá ngưỡng, chỉ ghi nhật ký ở đúng lần làm khóa
        if (t.getFailures() == props.loginMaxFailures()) {
            auditService.logAs(null, null, AuditAction.LOGIN_LOCKED, AuditTarget.EMAIL, null, email, null);
        }
        return Optional.of(locked(t.getLockedUntil(), now));
    }

    /** Đăng nhập đúng, đặt lại mật khẩu, admin cấp mật khẩu tạm. Chung transaction với người gọi. */
    @Transactional
    public void clear(String email) {
        repository.clear(email);
    }

    private static ApiException locked(Instant until, Instant now) {
        return ApiException.tooManyRequests("LOGIN_LOCKED", "Bạn đã đăng nhập sai nhiều lần",
                RateLimiter.secondsUntil(until, now));
    }
}
