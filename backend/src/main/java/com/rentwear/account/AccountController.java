package com.rentwear.account;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.account.dto.AccountDetail;
import com.rentwear.account.dto.AccountRow;
import com.rentwear.account.dto.ChangeRoleRequest;
import com.rentwear.account.dto.CreateAccountRequest;
import com.rentwear.account.dto.CreateAccountResponse;
import com.rentwear.account.dto.LockRequest;
import com.rentwear.account.dto.TemporaryPasswordResponse;
import com.rentwear.common.PageResponse;
import com.rentwear.user.Role;
import com.rentwear.user.UserStatus;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền ADMIN do luật /api/admin/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/admin/accounts")
@RequiredArgsConstructor
public class AccountController {
    private final AccountService service;

    @GetMapping
    public PageResponse<AccountRow> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) List<Role> role,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return service.list(q, role, status, page, limit);
    }

    @GetMapping("/{id}")
    public AccountDetail get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateAccountResponse create(@Valid @RequestBody CreateAccountRequest req) {
        return service.create(req);
    }

    @PatchMapping("/{id}/role")
    public AccountDetail changeRole(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ChangeRoleRequest req) {
        return service.changeRole(id, Role.valueOf(req.role()), Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/{id}/lock")
    public AccountDetail lock(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody LockRequest req) {
        return service.lock(id, req.reason(), Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/{id}/unlock")
    public AccountDetail unlock(@PathVariable Long id) {
        return service.unlock(id);
    }

    @PostMapping("/{id}/reset-password")
    public TemporaryPasswordResponse resetPassword(@PathVariable Long id) {
        return service.resetPassword(id);
    }
}
