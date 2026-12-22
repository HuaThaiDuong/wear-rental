package com.rentwear.rental.ops;

import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Component;

import com.rentwear.common.ApiException;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

/** Khóa bộ đồ cho giao, đổi, trả. Gọi trong transaction, sau khi đã khóa mọi đơn liên quan. */
@Component
@RequiredArgsConstructor
class ItemLocks {

    private final ProductItemRepository productItemRepository;
    private final EntityManager em;

    /** Khóa theo id tăng dần (hai transaction không chờ vòng nhau), trả về trạng thái mới nhất. */
    List<ProductItem> lock(Collection<Long> itemIds) {
        return itemIds.stream().distinct().sorted().map(id -> {
            ProductItem item = productItemRepository.findWithLockById(id)
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy bộ đồ"));
            // Bộ đã nạp trước đó trong transaction thì câu khóa ở trên vẫn giữ status cũ: phải đọc lại
            em.refresh(item);
            return item;
        }).toList();
    }
}
