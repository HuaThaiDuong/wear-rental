package com.rentwear.rental.ops;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.rental.ops.dto.WalkInCustomerDto;
import com.rentwear.rental.ops.dto.WalkInRequest;
import com.rentwear.rental.staff.dto.StaffOrderDetail;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Đơn tại quầy (contract Iter3 5.4). Quyền STAFF, ADMIN do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff")
@RequiredArgsConstructor
public class WalkInController {
    private final WalkInService service;

    @GetMapping("/walk-in/customers")
    public List<WalkInCustomerDto> customers(@RequestParam(defaultValue = "") String phone) {
        return service.customers(phone);
    }

    @PostMapping("/walk-in-orders")
    @ResponseStatus(HttpStatus.CREATED)
    public StaffOrderDetail create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody WalkInRequest req) {
        return service.create(Long.valueOf(jwt.getSubject()), req);
    }
}
