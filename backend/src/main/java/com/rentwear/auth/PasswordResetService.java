package com.rentwear.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.auth.dto.ForgotPasswordRequest;
import com.rentwear.auth.dto.ResetPasswordRequest;
import com.rentwear.common.ApiException;
import com.rentwear.mail.PasswordMailer;
import com.rentwear.security.LoginThrottleService;
import com.rentwear.security.SecurityProperties;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;
import com.rentwear.user.UserStatus;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PasswordResetService {
    private static final Duration TOKEN_TTL = Duration.ofMinutes(30);

    private final SecureRandom secureRandom = new SecureRandom();
    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenVersionService tokenVersions;
    private final PasswordMailer passwordMailer;
    private final LoginThrottleService throttles;
    private final SecurityProperties limits;
    private final AuditService audit;

    @Transactional
    public void forgot(ForgotPasswordRequest request) {
        userRepository.findByEmail(AuthService.normalizeEmail(request.email()))
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .ifPresent(this::createResetLink);
    }

    @Transactional
    public void reset(ResetPasswordRequest request) {
        Instant now = Instant.now();
        PasswordResetToken resetToken = tokenRepository.findByTokenHash(sha256Hex(request.token()))
                .filter(t -> t.isUsable(now))
                .orElseThrow(PasswordResetService::invalidToken);
        User user = userRepository.findById(resetToken.getUserId())
                .orElseThrow(PasswordResetService::invalidToken);
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        user.setUpdatedAt(now);
        resetToken.setUsedAt(now);
        tokenVersions.bump(user.getId());
        throttles.clear(user.getEmail());
        audit.logAs(user.getId(), user.getEmail(), AuditAction.PASSWORD_RESET, AuditTarget.ACCOUNT, user.getId(),
                user.getEmail(), null);
        passwordMailer.passwordChanged(user);
    }

    private void createResetLink(User user) {
        Instant now = Instant.now();
        // Im lặng bỏ qua: báo lỗi là lộ email có tài khoản. Link gửi trước đó vẫn dùng được
        if (tokenRepository.countByUserIdAndCreatedAtAfter(user.getId(), now.minus(Duration.ofHours(1)))
                >= limits.resetEmailsPerHour()) {
            return;
        }
        tokenRepository.markUnusedAsUsed(user.getId(), now);

        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUserId(user.getId());
        resetToken.setTokenHash(sha256Hex(token));
        resetToken.setExpiresAt(now.plus(TOKEN_TTL));
        tokenRepository.save(resetToken);

        passwordMailer.passwordReset(user, token, resetToken.getExpiresAt());
    }

    static String sha256Hex(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static ApiException invalidToken() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN",
                "Link đặt lại mật khẩu không hợp lệ hoặc đã hết hạn");
    }
}
