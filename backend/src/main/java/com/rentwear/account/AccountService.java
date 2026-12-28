package com.rentwear.account;

import java.time.Clock;
import java.util.List;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.account.dto.AccountDetail;
import com.rentwear.account.dto.AccountRow;
import com.rentwear.account.dto.CreateAccountRequest;
import com.rentwear.account.dto.CreateAccountResponse;
import com.rentwear.account.dto.TemporaryPasswordResponse;
import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.security.LoginThrottleService;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserStatus;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

/** Admin quản lý tài khoản (contract Iter3 3.9, 6.1). Không ghi mật khẩu tạm ra log. */
@Service
@RequiredArgsConstructor
public class AccountService {
    static final int MAX_LIMIT = 100;

    private final AccountRepository repository;
    private final TokenVersionService tokenVersions;
    private final PasswordEncoder passwordEncoder;
    private final LoginThrottleService throttles;
    private final AuditService audit;
    private final EntityManager em;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<AccountRow> list(String q, List<Role> roles, UserStatus status, int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        Specification<User> spec = AccountSpecs.staffFirst();
        if (q != null && !q.isBlank()) {
            spec = spec.and(AccountSpecs.matches(q.trim()));
        }
        if (roles != null && !roles.isEmpty()) {
            spec = spec.and(AccountSpecs.roleIn(roles));
        }
        if (status != null) {
            spec = spec.and(AccountSpecs.status(status));
        }
        return PageResponse.of(repository.findAll(spec, PageRequest.of(page - 1, limit)).map(AccountRow::from));
    }

    @Transactional(readOnly = true)
    public AccountDetail get(Long id) {
        return detail(repository.findById(id).orElseThrow(AccountService::notFound));
    }

    @Transactional
    public CreateAccountResponse create(CreateAccountRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (repository.existsByEmail(email)) {
            throw emailExists();
        }
        String temporary = req.password() == null ? TemporaryPasswords.generate() : null;
        User user = new User();
        user.setEmail(email);
        user.setFullName(req.fullName());
        user.setPhone(req.phone());
        user.setRole(Role.valueOf(req.role()));
        user.setPasswordHash(passwordEncoder.encode(temporary != null ? temporary : req.password()));
        user.setMustChangePassword(temporary != null);
        try {
            repository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw emailExists();
        }
        em.refresh(user); // created_at, updated_at do DB điền
        log(AuditAction.ACCOUNT_CREATED, user, "Vai trò: " + user.getRole());
        return new CreateAccountResponse(detail(user), temporary);
    }

    @Transactional
    public AccountDetail changeRole(Long id, Role role, Long actorId) {
        forbidSelf(id, actorId);
        long admins = repository.lockAndCountActiveAdmins();
        User user = lock(id);
        if (user.getRole() == role) {
            return detail(user);
        }
        if (isActiveAdmin(user) && admins <= 1) {
            throw lastAdmin();
        }
        log(AuditAction.ACCOUNT_ROLE_CHANGED, user, "Vai trò: " + user.getRole() + " → " + role);
        user.setRole(role);
        return saveAndRevoke(user);
    }

    @Transactional
    public AccountDetail lock(Long id, String reason, Long actorId) {
        forbidSelf(id, actorId);
        long admins = repository.lockAndCountActiveAdmins();
        User user = lock(id);
        if (user.getStatus() == UserStatus.LOCKED) {
            return detail(user);
        }
        if (isActiveAdmin(user) && admins <= 1) {
            throw lastAdmin();
        }
        user.setStatus(UserStatus.LOCKED);
        user.setLockedReason(reason);
        user.setLockedAt(clock.instant());
        log(AuditAction.ACCOUNT_LOCKED, user, "Lý do: " + reason);
        return saveAndRevoke(user);
    }

    @Transactional
    public AccountDetail unlock(Long id) {
        User user = lock(id);
        if (user.getStatus() == UserStatus.LOCKED) {
            user.setStatus(UserStatus.ACTIVE);
            user.setLockedReason(null);
            user.setLockedAt(null);
            user.setUpdatedAt(clock.instant());
            log(AuditAction.ACCOUNT_UNLOCKED, user, null);
        }
        return detail(user);
    }

    @Transactional
    public TemporaryPasswordResponse resetPassword(Long id) {
        User user = lock(id);
        String temporary = TemporaryPasswords.generate();
        user.setPasswordHash(passwordEncoder.encode(temporary));
        user.setMustChangePassword(true);
        saveAndRevoke(user);
        throttles.clear(user.getEmail());
        log(AuditAction.ACCOUNT_PASSWORD_ISSUED, user, null);
        return new TemporaryPasswordResponse(temporary);
    }

    // Khóa admin trước (trong lockAndCountActiveAdmins) rồi mới tới user: mọi request khóa cùng một thứ tự
    private User lock(Long id) {
        return repository.findWithLockById(id).orElseThrow(AccountService::notFound);
    }

    private void log(AuditAction action, User user, String detail) {
        audit.log(action, AuditTarget.ACCOUNT, user.getId(), user.getEmail(), detail);
    }

    private AccountDetail saveAndRevoke(User user) {
        user.setUpdatedAt(clock.instant());
        tokenVersions.bump(user.getId());
        return detail(user);
    }

    private AccountDetail detail(User user) {
        return AccountDetail.from(user, repository.countOrders(user.getId()));
    }

    private static boolean isActiveAdmin(User user) {
        return user.getRole() == Role.ADMIN && user.getStatus() == UserStatus.ACTIVE;
    }

    private static void forbidSelf(Long id, Long actorId) {
        if (id.equals(actorId)) {
            throw new ApiException(HttpStatus.CONFLICT, "SELF_ACTION_FORBIDDEN",
                    "Không thể tự khóa hoặc tự đổi vai trò của chính mình");
        }
    }

    private static ApiException lastAdmin() {
        return new ApiException(HttpStatus.CONFLICT, "LAST_ADMIN",
                "Phải còn ít nhất một quản trị viên đang hoạt động");
    }

    private static ApiException emailExists() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS", "Email này đã được đăng ký");
    }

    private static ApiException notFound() {
        return ApiException.notFound("Không tìm thấy tài khoản");
    }
}
