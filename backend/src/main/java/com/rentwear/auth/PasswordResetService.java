package com.rentwear.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HexFormat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.auth.dto.ForgotPasswordRequest;
import com.rentwear.auth.dto.ResetPasswordRequest;
import com.rentwear.common.ApiException;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;
import com.rentwear.user.UserStatus;

@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final Duration TOKEN_TTL = Duration.ofMinutes(30);
    private static final DateTimeFormatter VN_TIME = DateTimeFormatter.ofPattern("HH:mm")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final SecureRandom secureRandom = new SecureRandom();
    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenVersionService tokenVersions;
    private final String frontendUrl;

    public PasswordResetService(UserRepository userRepository, PasswordResetTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder, TokenVersionService tokenVersions,
            @Value("${app.frontend-url}") String frontendUrl) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenVersions = tokenVersions;
        this.frontendUrl = frontendUrl;
    }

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
    }

    private void createResetLink(User user) {
        Instant now = Instant.now();
        tokenRepository.markUnusedAsUsed(user.getId(), now);

        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUserId(user.getId());
        resetToken.setTokenHash(sha256Hex(token));
        resetToken.setExpiresAt(now.plus(TOKEN_TTL));
        tokenRepository.save(resetToken);

        log.info("[DEV] Link đặt lại mật khẩu cho {} (hết hạn {}): {}/reset-password?token={}",
                user.getEmail(), VN_TIME.format(resetToken.getExpiresAt()), frontendUrl, token);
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
