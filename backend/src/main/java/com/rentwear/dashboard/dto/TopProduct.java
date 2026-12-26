package com.rentwear.dashboard.dto;

public record TopProduct(Long productId, String name, String thumbnailUrl, long itemsRented, long rentalRevenue) {
}
