package com.rentwear.voucher;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.voucher.dto.VoucherCheckRequest;
import com.rentwear.voucher.dto.VoucherOption;
import com.rentwear.voucher.dto.VoucherQuote;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Chỉ CUSTOMER, do luật /api/me/vouchers/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/me/vouchers")
@RequiredArgsConstructor
public class VoucherController {
    private final VoucherService service;

    @GetMapping
    public List<VoucherOption> options(@AuthenticationPrincipal Jwt jwt, @RequestParam List<Long> cartItemIds) {
        return service.options(Long.valueOf(jwt.getSubject()), cartItemIds);
    }

    @PostMapping("/check")
    public VoucherQuote check(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody VoucherCheckRequest req) {
        return service.check(Long.valueOf(jwt.getSubject()), req);
    }
}
