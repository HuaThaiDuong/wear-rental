package com.rentwear.rental.extension;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.rental.extension.dto.ExtensionOptions;
import com.rentwear.rental.extension.dto.StaffExtensionRequest;
import com.rentwear.rental.staff.dto.StaffOrderDetail;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Nhân viên gia hạn tại quầy (contract Iter4 5.6). Quyền STAFF, ADMIN do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/orders/{id}")
@RequiredArgsConstructor
public class StaffExtensionController {
    private final ExtensionService extensionService;

    @GetMapping("/extension")
    public ExtensionOptions options(@PathVariable Long id) {
        return extensionService.options(id);
    }

    @PostMapping("/extensions")
    public StaffOrderDetail extend(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody StaffExtensionRequest req) {
        return extensionService.extendAtCounter(id, Long.valueOf(jwt.getSubject()), req);
    }
}
