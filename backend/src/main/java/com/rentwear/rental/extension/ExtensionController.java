package com.rentwear.rental.extension;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.payment.PaymentService;
import com.rentwear.rental.extension.dto.ExtensionCreated;
import com.rentwear.rental.extension.dto.ExtensionOptions;
import com.rentwear.rental.extension.dto.ExtensionRequest;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Khách tự gia hạn (contract Iter4 5.6). Chỉ CUSTOMER, do luật /api/me/orders/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/me/orders/{id}")
@RequiredArgsConstructor
public class ExtensionController {
    private final ExtensionService extensionService;
    private final PaymentService paymentService;

    @GetMapping("/extension")
    public ExtensionOptions options(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return extensionService.myOptions(Long.valueOf(jwt.getSubject()), id);
    }

    @PostMapping("/extensions")
    @ResponseStatus(HttpStatus.CREATED)
    public ExtensionCreated create(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ExtensionRequest req, HttpServletRequest request) {
        return paymentService.createExtension(Long.valueOf(jwt.getSubject()), id, req.newEndDate(),
                request.getHeader("X-Forwarded-For"), request.getRemoteAddr());
    }
}
