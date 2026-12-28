package com.rentwear.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.auth.dto.ForgotPasswordRequest;
import com.rentwear.auth.dto.ResetPasswordRequest;
import com.rentwear.mail.PasswordMailer;
import com.rentwear.security.LoginThrottleService;
import com.rentwear.security.SecurityProperties;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;
import com.rentwear.user.UserStatus;

class PasswordResetServiceTest {
    private static final ResetPasswordRequest RESET = new ResetPasswordRequest("token", "matkhaumoi456");

    private final UserRepository userRepository = mock();
    private final PasswordResetTokenRepository tokenRepository = mock();
    private final PasswordEncoder passwordEncoder = mock();
    private final TokenVersionService tokenVersions = mock();
    private final PasswordMailer passwordMailer = mock();
    private final LoginThrottleService throttles = mock();
    private final AuditService audit = mock();
    private final PasswordResetService service = new PasswordResetService(userRepository, tokenRepository,
            passwordEncoder, tokenVersions, passwordMailer, throttles,
            new SecurityProperties("", 5, Duration.ofMinutes(15), 3, Map.of()), audit);

    private static User user(UserStatus status) {
        User user = new User();
        user.setId(3L);
        user.setEmail("a@b.vn");
        user.setPasswordHash("old");
        user.setStatus(status);
        return user;
    }

    private PasswordResetToken storedToken(Instant expiresAt, Instant usedAt) {
        PasswordResetToken token = new PasswordResetToken();
        token.setUserId(3L);
        token.setExpiresAt(expiresAt);
        token.setUsedAt(usedAt);
        given(tokenRepository.findByTokenHash(PasswordResetService.sha256Hex("token")))
                .willReturn(Optional.of(token));
        return token;
    }

    private void assertResetRejected() {
        assertThatThrownBy(() -> service.reset(RESET)).hasFieldOrPropertyWithValue("code", "INVALID_RESET_TOKEN");
        verifyNoInteractions(passwordEncoder, tokenVersions, passwordMailer, throttles, audit);
    }

    @Test
    void forgot_unknownEmail_savesNothing() {
        service.forgot(new ForgotPasswordRequest("khongco@b.vn"));

        verifyNoInteractions(tokenRepository, passwordMailer);
    }

    @Test
    void forgot_lockedAccount_savesNothing() {
        given(userRepository.findByEmail("a@b.vn")).willReturn(Optional.of(user(UserStatus.LOCKED)));

        service.forgot(new ForgotPasswordRequest("a@b.vn"));

        verifyNoInteractions(tokenRepository, passwordMailer);
    }

    /** Token chỉ đi vào email, DB lưu bản băm, log không có gì. */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void forgot_activeAccount_cancelsOldTokensAndSavesHash(CapturedOutput output) {
        given(userRepository.findByEmail("a@b.vn")).willReturn(Optional.of(user(UserStatus.ACTIVE)));

        service.forgot(new ForgotPasswordRequest("A@B.vn"));

        verify(tokenRepository).markUnusedAsUsed(eq(3L), any());
        ArgumentCaptor<PasswordResetToken> saved = ArgumentCaptor.captor();
        verify(tokenRepository).save(saved.capture());
        ArgumentCaptor<String> token = ArgumentCaptor.captor();
        verify(passwordMailer).passwordReset(any(), token.capture(), eq(saved.getValue().getExpiresAt()));
        assertThat(saved.getValue().getTokenHash()).isEqualTo(PasswordResetService.sha256Hex(token.getValue()));
        assertThat(output.getAll()).doesNotContain("token=", token.getValue());
        assertThat(saved.getValue().getTokenHash()).matches("[0-9a-f]{64}");
        assertThat(saved.getValue().getExpiresAt())
                .isCloseTo(Instant.now().plus(30, ChronoUnit.MINUTES), within(10, ChronoUnit.SECONDS));
    }

    @Test
    void forgot_overThreePerHour_sendsNothing_andKeepsLastLinkUsable() {
        given(userRepository.findByEmail("a@b.vn")).willReturn(Optional.of(user(UserStatus.ACTIVE)));
        given(tokenRepository.countByUserIdAndCreatedAtAfter(eq(3L), any())).willReturn(3);

        service.forgot(new ForgotPasswordRequest("a@b.vn"));

        verify(tokenRepository, never()).markUnusedAsUsed(any(), any());
        verify(tokenRepository, never()).save(any());
        verifyNoInteractions(passwordMailer);
    }

    @Test
    void reset_validToken_changesPasswordAndMarksUsed_revokesOldTokens() {
        User user = user(UserStatus.ACTIVE);
        user.setMustChangePassword(true);
        PasswordResetToken token = storedToken(Instant.now().plusSeconds(60), null);
        given(userRepository.findById(3L)).willReturn(Optional.of(user));
        given(passwordEncoder.encode("matkhaumoi456")).willReturn("new");

        service.reset(RESET);

        assertThat(user.getPasswordHash()).isEqualTo("new");
        assertThat(user.getUpdatedAt()).isNotNull();
        assertThat(token.getUsedAt()).isNotNull();
        assertThat(user.isMustChangePassword()).isFalse();
        verify(tokenVersions).bump(3L);
        verify(throttles).clear("a@b.vn");
        verify(passwordMailer).passwordChanged(user);
        verify(audit).logAs(3L, "a@b.vn", AuditAction.PASSWORD_RESET, AuditTarget.ACCOUNT, 3L, "a@b.vn", null);
    }

    @Test
    void reset_unknownToken_isInvalid() {
        assertResetRejected();
    }

    @Test
    void reset_expiredToken_isInvalid() {
        storedToken(Instant.now().minusSeconds(1), null);
        assertResetRejected();
    }

    @Test
    void reset_usedToken_isInvalid() {
        storedToken(Instant.now().plusSeconds(60), Instant.now());
        assertResetRejected();
    }
}
