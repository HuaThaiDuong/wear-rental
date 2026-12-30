package com.rentwear.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.auth.dto.AuthResponse;
import com.rentwear.auth.dto.LoginRequest;
import com.rentwear.auth.dto.RegisterRequest;
import com.rentwear.common.ApiException;
import com.rentwear.security.LoginThrottleService;
import com.rentwear.security.TokenService;
import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;
import com.rentwear.user.UserStatus;

class AuthServiceTest {
    private static final String EMAIL = "minhanh@gmail.com";
    private static final RegisterRequest REGISTER =
            new RegisterRequest(" Nguyễn Minh Anh ", "MinhAnh@Gmail.com", "0912345678", "matkhau123");

    private final UserRepository userRepository = mock();
    private final PasswordEncoder passwordEncoder = mock();
    private final TokenService tokenService = mock();
    private final LoginThrottleService throttles = mock();
    private final AuditService auditService = mock();
    private AuthService service = new AuthService(userRepository, passwordEncoder, tokenService, throttles,
            auditService);

    private static User user(UserStatus status) {
        User user = new User();
        user.setId(3L);
        user.setEmail(EMAIL);
        user.setPasswordHash("hash");
        user.setStatus(status);
        return user;
    }

    @Test
    void register_savesNormalizedCustomerAndReturnsToken() {
        User stored = user(UserStatus.ACTIVE);
        given(passwordEncoder.encode("matkhau123")).willReturn("hash");
        given(userRepository.findByEmail(EMAIL)).willReturn(Optional.of(stored));
        given(tokenService.createToken(stored)).willReturn("jwt");
        given(tokenService.expiresInSeconds()).willReturn(86400L);

        AuthResponse response = service.register(REGISTER);

        ArgumentCaptor<User> saved = ArgumentCaptor.captor();
        verify(userRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(saved.getValue().getFullName()).isEqualTo("Nguyễn Minh Anh");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("hash");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(response.token()).isEqualTo("jwt");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(86400);
        assertThat(response.user().measurements()).isNotNull();
    }

    @Test
    void register_duplicateEmail_isEmailExists() {
        given(userRepository.existsByEmail(EMAIL)).willReturn(true);

        assertThatThrownBy(() -> service.register(REGISTER)).hasFieldOrPropertyWithValue("code", "EMAIL_EXISTS");
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void register_duplicateAtSameTime_isEmailExists() {
        given(userRepository.saveAndFlush(any())).willThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> service.register(REGISTER)).hasFieldOrPropertyWithValue("code", "EMAIL_EXISTS");
    }

    @Test
    void login_unknownEmailOrWrongPassword_isSameError() {
        given(userRepository.findByEmail(EMAIL)).willReturn(Optional.of(user(UserStatus.ACTIVE)));

        assertThatThrownBy(() -> service.login(new LoginRequest("khongco@gmail.com", "x")))
                .hasFieldOrPropertyWithValue("code", "INVALID_CREDENTIALS")
                .hasMessage("Email hoặc mật khẩu không đúng");
        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, "sai")))
                .hasFieldOrPropertyWithValue("code", "INVALID_CREDENTIALS")
                .hasMessage("Email hoặc mật khẩu không đúng");
    }

    @Test
    void login_lockedAccount_isRevealedOnlyWithCorrectPassword() {
        given(userRepository.findByEmail(EMAIL)).willReturn(Optional.of(user(UserStatus.LOCKED)));
        given(passwordEncoder.matches("dung", "hash")).willReturn(true);

        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, "dung")))
                .hasFieldOrPropertyWithValue("code", "ACCOUNT_LOCKED");
        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, "sai")))
                .hasFieldOrPropertyWithValue("code", "INVALID_CREDENTIALS");
    }

    @Test
    void login_unknownEmail_stillComparesWithDummyHash_andCountsFailure() {
        given(passwordEncoder.encode(any())).willReturn("dummy");
        service = new AuthService(userRepository, passwordEncoder, tokenService, throttles, auditService);
        // Dù khớp chuỗi giả cũng không được vào
        given(passwordEncoder.matches("x", "dummy")).willReturn(true);

        assertThatThrownBy(() -> service.login(new LoginRequest(" KhongCo@Gmail.com ", "x")))
                .hasFieldOrPropertyWithValue("code", "INVALID_CREDENTIALS");
        verify(passwordEncoder).matches("x", "dummy");
        verify(throttles).recordFailure("khongco@gmail.com");
        verify(throttles, never()).clear(any());
    }

    @Test
    void login_whileThrottled_neverChecksPassword() {
        willThrow(ApiException.tooManyRequests("LOGIN_LOCKED", "Khóa", 60)).given(throttles).requireNotLocked(EMAIL);

        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, "dung")))
                .hasFieldOrPropertyWithValue("code", "LOGIN_LOCKED");
        verifyNoInteractions(userRepository, auditService);
        verify(throttles, never()).recordFailure(any());
    }

    @Test
    void login_failureThatLocks_returnsLoginLocked() {
        given(throttles.recordFailure(EMAIL))
                .willReturn(Optional.of(ApiException.tooManyRequests("LOGIN_LOCKED", "Khóa", 900)));

        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, "sai")))
                .hasFieldOrPropertyWithValue("code", "LOGIN_LOCKED");
    }

    @Test
    void login_success_clearsCounter_andLogsOnlyStaffAndAdmin() {
        given(passwordEncoder.matches("dung", "hash")).willReturn(true);
        for (Role role : Role.values()) {
            User user = user(UserStatus.ACTIVE);
            user.setRole(role);
            given(userRepository.findByEmail(EMAIL)).willReturn(Optional.of(user));
            service.login(new LoginRequest(EMAIL, "dung"));
        }

        verify(throttles, times(3)).clear(EMAIL);
        verify(auditService, times(2)).logAs(3L, EMAIL, AuditAction.LOGIN_SUCCESS, AuditTarget.ACCOUNT, 3L, EMAIL, null);
    }
}
