package com.rentwear.media.dto;

import com.rentwear.product.ProductMediaType;

public record MediaDto(Long id, ProductMediaType type, String url, boolean primary, int sortOrder) {
}
