package com.rentwear.fitting.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.rentwear.fitting.FittingStatus;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.CancelledBy;

/** Lịch thử đồ (contract Iter4 4.5). canCancel: khách còn tự hủy được. */
public record FittingDto(Long id, LocalDate date, int hour, String timeLabel, FittingStatus status,
        String customerName, String customerPhone, String note, FittingStore store, List<Item> items,
        boolean canCancel, CancelledBy cancelledBy, String cancelReason, Instant createdAt) {

    public record FittingStore(String name, String address, String phone) {
    }

    /** size null: thử nhiều size. */
    public record Item(Long productId, String productSlug, String productName, String thumbnailUrl, ProductSize size) {
    }
}
