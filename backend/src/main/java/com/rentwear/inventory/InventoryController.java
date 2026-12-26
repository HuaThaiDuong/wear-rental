package com.rentwear.inventory;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.common.PageResponse;
import com.rentwear.inventory.dto.InventoryItemRow;
import com.rentwear.inventory.dto.InventoryProductRow;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;

import lombok.RequiredArgsConstructor;

/** Quyền STAFF, ADMIN do luật /api/staff/** trong SecurityConfig. */
@RestController
@RequestMapping("/api/staff/items")
@RequiredArgsConstructor
public class InventoryController {
    private final InventoryService service;

    @GetMapping
    public PageResponse<InventoryItemRow> list(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) List<ProductItemStatus> status,
            @RequestParam(required = false) ProductSize size,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return service.list(productId, q, status, size, page, limit);
    }

    @GetMapping("/products")
    public PageResponse<InventoryProductRow> listProducts(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) List<ProductItemStatus> status,
            @RequestParam(required = false) ProductSize size,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return service.listProducts(q, status, size, page, limit);
    }
}
