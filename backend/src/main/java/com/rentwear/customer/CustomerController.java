package com.rentwear.customer;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.common.PageResponse;
import com.rentwear.customer.dto.CustomerDetail;
import com.rentwear.customer.dto.CustomerRow;
import com.rentwear.customer.dto.UpdateNoteRequest;
import com.rentwear.rental.staff.dto.StaffOrderRow;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền STAFF, ADMIN do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/customers")
@RequiredArgsConstructor
public class CustomerController {
    private final CustomerService service;

    @GetMapping
    public PageResponse<CustomerRow> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) List<CustomerRisk> risk,
            @RequestParam(defaultValue = "recent") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return service.list(q, risk, sort, page, limit);
    }

    @GetMapping("/{id}")
    public CustomerDetail get(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping("/{id}/orders")
    public PageResponse<StaffOrderRow> orders(@PathVariable Long id, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int limit) {
        return service.orders(id, page, limit);
    }

    @PutMapping("/{id}/note")
    public CustomerDetail updateNote(@PathVariable Long id, @Valid @RequestBody UpdateNoteRequest req) {
        return service.updateNote(id, req.note());
    }
}
