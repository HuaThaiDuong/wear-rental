package com.rentwear.voucher.admin;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.common.PageResponse;
import com.rentwear.voucher.dto.VoucherActiveRequest;
import com.rentwear.voucher.dto.VoucherRequest;
import com.rentwear.voucher.dto.VoucherRow;
import com.rentwear.voucher.dto.VoucherState;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền ADMIN do luật /api/admin/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/admin/vouchers")
@RequiredArgsConstructor
public class AdminVoucherController {
    private final AdminVoucherService service;

    @GetMapping
    public PageResponse<VoucherRow> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) VoucherState state,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return service.list(q, state, page, limit);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VoucherRow create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody VoucherRequest req) {
        return service.create(Long.valueOf(jwt.getSubject()), req);
    }

    @PutMapping("/{id}")
    public VoucherRow update(@PathVariable Long id, @Valid @RequestBody VoucherRequest req) {
        return service.update(id, req);
    }

    @PatchMapping("/{id}/active")
    public VoucherRow setActive(@PathVariable Long id, @Valid @RequestBody VoucherActiveRequest req) {
        return service.setActive(id, req.active());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
