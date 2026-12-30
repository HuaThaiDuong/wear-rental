package com.rentwear.user;

import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.auth.AuthService;
import com.rentwear.auth.dto.AuthResponse;
import com.rentwear.common.ApiException;
import com.rentwear.mail.PasswordMailer;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.dto.ChangePasswordRequest;
import com.rentwear.user.dto.MeasurementsDto;
import com.rentwear.user.dto.UpdateProfileRequest;
import com.rentwear.user.dto.UserResponse;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserService {
    private static final MeasurementsDto NO_MEASUREMENTS = new MeasurementsDto(null, null, null, null, null);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenVersionService tokenVersions;
    private final AuthService authService;
    private final PasswordMailer passwordMailer;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public UserResponse getMe(Long userId) {
        return toResponse(findUser(userId));
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = findUser(userId);
        MeasurementsDto m = request.measurements() == null ? NO_MEASUREMENTS : request.measurements();
        user.setFullName(request.fullName());
        user.setPhone(request.phone());
        user.setAddress(request.address());
        user.setHeightCm(m.heightCm());
        user.setWeightKg(m.weightKg());
        user.setBustCm(m.bustCm());
        user.setWaistCm(m.waistCm());
        user.setHipCm(m.hipCm());
        user.setUpdatedAt(Instant.now());
        return toResponse(user);
    }

    // Mọi token cũ hết hiệu lực, trả token mới cho thiết bị đang dùng.
    // Sai mật khẩu hiện tại trả 400, không phải 401: frontend coi 401 là hết phiên và đăng xuất
    @Transactional
    public AuthResponse changePassword(Long userId, ChangePasswordRequest request) {
        User user = findUser(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WRONG_PASSWORD", "Mật khẩu hiện tại không đúng");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SAME_PASSWORD",
                    "Mật khẩu mới phải khác mật khẩu hiện tại");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        user.setUpdatedAt(Instant.now());
        tokenVersions.bump(userId);
        audit.log(AuditAction.PASSWORD_CHANGED, AuditTarget.ACCOUNT, userId, user.getEmail(), null);
        passwordMailer.passwordChanged(user);
        return authService.toAuthResponse(user);
    }

    /** Đăng xuất mọi thiết bị, kể cả thiết bị đang dùng. */
    public void logoutAll(Long userId) {
        tokenVersions.bump(userId);
    }

    public static UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getAddress(),
                user.getRole(),
                new MeasurementsDto(user.getHeightCm(), user.getWeightKg(), user.getBustCm(),
                        user.getWaistCm(), user.getHipCm()),
                user.getCreatedAt(),
                user.isMustChangePassword());
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Vui lòng đăng nhập"));
    }
}
