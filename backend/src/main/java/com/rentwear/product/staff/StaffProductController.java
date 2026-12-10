package com.rentwear.product.staff;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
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
import com.rentwear.product.staff.dto.CreateItemsRequest;
import com.rentwear.product.staff.dto.ItemDto;
import com.rentwear.product.staff.dto.ItemStatusRequest;
import com.rentwear.product.staff.dto.ProductRequest;
import com.rentwear.product.staff.dto.ProductStatusRequest;
import com.rentwear.product.staff.dto.StaffProductDetail;
import com.rentwear.product.staff.dto.StaffProductRow;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Quyền STAFF, ADMIN do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/products")
@RequiredArgsConstructor
public class StaffProductController {
    private final StaffProductService service;

    @GetMapping
    public PageResponse<StaffProductRow> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return service.list(q, category, status, page, limit);
    }

    @GetMapping("/{id}")
    public StaffProductDetail get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StaffProductDetail create(@Valid @RequestBody ProductRequest req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    public StaffProductDetail update(@PathVariable Long id, @Valid @RequestBody ProductRequest req) {
        return service.update(id, req);
    }

    @PatchMapping("/{id}/status")
    public Map<String, Object> changeStatus(@PathVariable Long id, @Valid @RequestBody ProductStatusRequest req) {
        return service.changeStatus(id, req.status());
    }

    @PostMapping("/{id}/items")
    @ResponseStatus(HttpStatus.CREATED)
    public List<ItemDto> addItems(@PathVariable Long id, @Valid @RequestBody CreateItemsRequest req) {
        return service.addItems(id, req);
    }

    @PatchMapping("/{id}/items/{itemId}")
    public ItemDto changeItemStatus(@PathVariable Long id, @PathVariable Long itemId,
            @Valid @RequestBody ItemStatusRequest req) {
        return service.changeItemStatus(id, itemId, req.status());
    }
}
