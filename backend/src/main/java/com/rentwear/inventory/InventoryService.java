package com.rentwear.inventory;

import static java.util.stream.Collectors.groupingBy;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.inventory.dto.BookingDto;
import com.rentwear.inventory.dto.InventoryItemRow;
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.order.OrderMapper;

import lombok.RequiredArgsConstructor;

/** API kho đồ cho nhân viên (contract iter2 10.2). */
@Service
@RequiredArgsConstructor
public class InventoryService {
    static final int MAX_LIMIT = 100;
    static final int MAX_Q = 100;

    private final InventoryItemRepository inventoryItemRepository;
    private final OrderExpiryService expiry;
    private final OrderMapper orderMapper;
    private final Clock clock;

    // Không có @Transactional: expireOverdue() cần kết nối DB riêng, gọi khi đang giữ một kết nối dễ làm cạn pool
    public PageResponse<InventoryItemRow> list(String q, List<ProductItemStatus> statuses, ProductSize size,
            int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        List<Specification<ProductItem>> specs = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            if (q.trim().length() > MAX_Q) {
                throw ApiException.badRequest("Từ khóa tối đa " + MAX_Q + " ký tự");
            }
            specs.add(InventorySpecs.codeOrNameContains(q.trim()));
        }
        if (statuses != null && !statuses.isEmpty()) {
            specs.add(InventorySpecs.statusIn(statuses));
        }
        if (size != null) {
            specs.add(InventorySpecs.size(size));
        }
        expiry.expireOverdue();

        Page<ProductItem> items = inventoryItemRepository.findAll(Specification.allOf(specs),
                PageRequest.of(page - 1, limit, Sort.by("code")));
        // Cả trang: một truy vấn lịch giữ, một truy vấn ảnh chính
        Map<Long, List<RentalOrderItem>> bookings = inventoryItemRepository
                .findUpcoming(items.map(ProductItem::getId).getContent(), LocalDate.now(clock)).stream()
                .collect(groupingBy(r -> r.getProductItem().getId()));
        Map<Long, String> thumbnails = orderMapper.thumbnails(items.map(i -> i.getProduct().getId()).toSet());

        return PageResponse.of(items.map(i -> {
            Product p = i.getProduct();
            List<RentalOrderItem> own = bookings.getOrDefault(i.getId(), List.of());
            return new InventoryItemRow(i.getId(), i.getCode(), i.getSize(), i.getColor(), i.getStatus(),
                    p.getId(), p.getName(), p.getSlug(), p.getStatus(), thumbnails.get(p.getId()),
                    own.isEmpty() ? null : BookingDto.from(own.getFirst()), own.size());
        }));
    }
}
