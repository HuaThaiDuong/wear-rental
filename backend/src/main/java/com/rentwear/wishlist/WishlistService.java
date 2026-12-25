package com.rentwear.wishlist;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.product.Product;
import com.rentwear.product.ProductCardDto;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductService;
import com.rentwear.product.ProductStatus;

import lombok.RequiredArgsConstructor;

/** Sản phẩm yêu thích của khách (contract Iter4 3.11, 6.1). */
@Service
@RequiredArgsConstructor
public class WishlistService {
    static final int MAX_LIMIT = 48;

    private final WishlistRepository repository;
    private final ProductRepository productRepository;
    private final ProductService productService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<ProductCardDto> list(Long userId, int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        Page<Product> found = repository.findActiveProducts(userId, PageRequest.of(page - 1, limit));
        return PageResponse.of(new PageImpl<>(productService.toCards(found.getContent()), found.getPageable(),
                found.getTotalElements()));
    }

    @Transactional(readOnly = true)
    public List<Long> ids(Long userId) {
        return repository.findActiveProductIds(userId);
    }

    @Transactional
    public void add(Long userId, Long productId) {
        productRepository.findById(productId).filter(p -> p.getStatus() == ProductStatus.ACTIVE)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));
        repository.insertIfAbsent(userId, productId, Instant.now(clock));
    }

    @Transactional
    public void remove(Long userId, Long productId) {
        repository.remove(userId, productId);
    }
}
