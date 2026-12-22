package com.rentwear.policy.admin;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.policy.admin.dto.PolicyChangeDto;
import com.rentwear.policy.admin.dto.SettingDto;
import com.rentwear.policy.admin.dto.UpdateSettingRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền ADMIN do luật /api/admin/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/admin/settings")
@RequiredArgsConstructor
public class SettingsController {
    private final SettingsService service;

    @GetMapping
    public List<SettingDto> list() {
        return service.list();
    }

    @PutMapping("/{code}")
    public SettingDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable String code,
            @Valid @RequestBody UpdateSettingRequest req) {
        return service.update(code, req.value(), Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/history")
    public List<PolicyChangeDto> history(@RequestParam(required = false) String code,
            @RequestParam(defaultValue = "50") int limit) {
        return service.history(code, limit);
    }
}
