package com.rentwear.common;

import java.util.List;

import org.springframework.data.domain.Page;

/**
 * Dạng phân trang dùng chung (contract products mục 0). page bắt đầu từ 1.
 * Tạo Page bằng PageRequest.of(page - 1, limit, ...) rồi gọi PageResponse.of(...).
 */
public record PageResponse<T>(List<T> items, int page, int limit, long totalItems, int totalPages) {

    public static <T> PageResponse<T> of(Page<T> p) {
        return new PageResponse<>(p.getContent(), p.getNumber() + 1, p.getSize(), p.getTotalElements(),
                p.getTotalPages());
    }
}
