package com.rentwear.inventory;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toSet;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.inventory.dto.BookingDto;
import com.rentwear.inventory.dto.InventoryItemRow;
import com.rentwear.inventory.dto.InventoryProductRow;
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductRepository;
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
    private final ProductRepository productRepository;
    private final OrderExpiryService expiry;
    private final OrderMapper orderMapper;
    private final Clock clock;

    // Không có @Transactional: expireOverdue() cần kết nối DB riêng, gọi khi đang giữ một kết nối dễ làm cạn pool
    public PageResponse<InventoryItemRow> list(Long productId, String q, List<ProductItemStatus> statuses,
            ProductSize size, int page, int limit) {
        Specification<ProductItem> filter = filter(q, statuses, size, page, limit);
        if (productId != null) {
            filter = filter.and(InventorySpecs.productIn(List.of(productId)));
        }
        expiry.expireOverdue();

        Page<ProductItem> items = inventoryItemRepository.findAll(filter,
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

    /** Kho đồ gom theo sản phẩm: chỉ sản phẩm có ít nhất một bộ khớp bộ lọc. */
    public PageResponse<InventoryProductRow> listProducts(String q, List<ProductItemStatus> statuses,
            ProductSize size, int page, int limit) {
        Specification<ProductItem> filter = filter(q, statuses, size, page, limit);
        expiry.expireOverdue();

        Page<Product> products = productRepository.findAll(InventorySpecs.productHasItem(filter),
                PageRequest.of(page - 1, limit));
        List<Long> productIds = products.map(Product::getId).getContent();
        // Cả trang, mỗi thứ một truy vấn: mọi bộ, các bộ khớp bộ lọc, lịch giữ, ảnh chính
        Specification<ProductItem> ofPage = InventorySpecs.productIn(productIds);
        List<ProductItem> items = inventoryItemRepository.findAll(ofPage);
        Set<Long> matched = inventoryItemRepository.findAll(ofPage.and(filter)).stream()
                .map(ProductItem::getId).collect(toSet());
        Set<Long> booked = inventoryItemRepository
                .findUpcoming(items.stream().map(ProductItem::getId).toList(), LocalDate.now(clock)).stream()
                .map(r -> r.getProductItem().getId()).collect(toSet());
        Map<Long, List<ProductItem>> byProduct = items.stream().collect(groupingBy(i -> i.getProduct().getId()));
        Map<Long, String> thumbnails = orderMapper.thumbnails(productIds);

        return PageResponse.of(products.map(p -> {
            List<ProductItem> own = byProduct.getOrDefault(p.getId(), List.of());
            Map<ProductItemStatus, Integer> counts = new EnumMap<>(ProductItemStatus.class);
            for (ProductItemStatus s : ProductItemStatus.values()) {
                counts.put(s, 0);
            }
            own.forEach(i -> counts.merge(i.getStatus(), 1, Integer::sum));
            return new InventoryProductRow(p.getId(), p.getName(), p.getSlug(), p.getStatus(),
                    thumbnails.get(p.getId()), own.size(), countIn(matched, own), counts, countIn(booked, own));
        }));
    }

    private static int countIn(Set<Long> itemIds, List<ProductItem> items) {
        return (int) items.stream().filter(i -> itemIds.contains(i.getId())).count();
    }

    /** Kiểm tham số rồi dựng điều kiện lọc từng bộ đồ, dùng chung cho cả hai API. */
    private static Specification<ProductItem> filter(String q, List<ProductItemStatus> statuses, ProductSize size,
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
        return Specification.allOf(specs);
    }
}
