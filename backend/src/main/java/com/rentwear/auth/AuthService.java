package com.rentwear.auth;

import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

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
import com.rentwear.user.UserService;
import com.rentwear.user.UserStatus;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final LoginThrottleService throttles;
    private final AuditService auditService;
    // So với chuỗi này khi email không có tài khoản, để thời gian trả lời như nhau
    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, TokenService tokenService,
            LoginThrottleService throttles, AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.throttles = throttles;
        this.auditService = auditService;
        this.dummyHash = passwordEncoder.encode("khong-co-tai-khoan");
    }

    // Không đặt @Transactional: createdAt do DB điền, phải đọc lại user sau khi lệnh lưu đã commit
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw emailExists();
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName());
        user.setPhone(request.phone());
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw emailExists();
        }
        return toAuthResponse(userRepository.findByEmail(email).orElseThrow());
    }

    // Không đặt @Transactional: lần đếm sai mật khẩu phải được lưu dù request trả lỗi
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        throttles.requireNotLocked(email);
        User user = userRepository.findByEmail(email).orElse(null);
        boolean matches = passwordEncoder.matches(request.password(), user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !matches) {
            throw throttles.recordFailure(email)
                    .orElseGet(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                            "Email hoặc mật khẩu không đúng"));
        }
        throttles.clear(email);
        if (user.getStatus() == UserStatus.LOCKED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED",
                    "Tài khoản đã bị khóa, vui lòng liên hệ cửa hàng");
        }
        if (user.getRole() != Role.CUSTOMER) {
            auditService.logAs(user.getId(), email, AuditAction.LOGIN_SUCCESS, AuditTarget.ACCOUNT, user.getId(), email,
                    null);
        }
        return toAuthResponse(user);
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** Token mới kèm thông tin user; UserService dùng lại khi đổi mật khẩu. */
    public AuthResponse toAuthResponse(User user) {
        return new AuthResponse(tokenService.createToken(user), "Bearer", tokenService.expiresInSeconds(),
                UserService.toResponse(user));
    }

    private static ApiException emailExists() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS", "Email này đã được đăng ký");
    }
}
