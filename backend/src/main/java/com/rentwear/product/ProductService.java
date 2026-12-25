package com.rentwear.product;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.category.CategoryRepository;
import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.common.PageResponse;
import com.rentwear.occasion.OccasionRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ProductService {
    static final int MAX_LIMIT = 50;
    static final int MAX_SEARCH_LIMIT = 48;

    private final ProductRepository productRepository;
    private final ProductItemRepository productItemRepository;
    private final ProductMediaRepository productMediaRepository;
    private final CategoryRepository categoryRepository;
    private final MediaUrls mediaUrls;

    // Không để trong constructor: test cũ tạo ProductService không có OccasionRepository
    @Autowired
    OccasionRepository occasionRepository;

    @Transactional(readOnly = true)
    public List<ProductCardDto> getCards(String sort, int limit) {
        return getCards(null, sort, limit);
    }

    @Transactional(readOnly = true)
    public List<ProductCardDto> getCards(String category, String sort, int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        Sort order = switch (sort) {
            case "popular" -> Sort.by(Sort.Order.desc("rentCount"), Sort.Order.asc("id"));
            case "newest" -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
            default -> throw ApiException.badRequest("sort chỉ nhận popular hoặc newest");
        };

        PageRequest page = PageRequest.of(0, limit, order);

        List<Product> products;
        if (category == null || category.isBlank()) {
            products = productRepository.findByStatus(ProductStatus.ACTIVE, page);
        } else {
            String slug = category.trim();
            if (!categoryRepository.existsBySlug(slug)) {
                throw ApiException.notFound("Không tìm thấy danh mục");
            }
            products = productRepository.findByStatusAndCategory_Slug(ProductStatus.ACTIVE, slug, page);
        }
        return toCards(products);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductCardDto> search(String category, String occasion, List<String> sizes,
            boolean available, Long minPrice, Long maxPrice, String q, String sort, int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_SEARCH_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_SEARCH_LIMIT);
        }
        Sort order = switch (sort) {
            case "popular" -> Sort.by(Sort.Order.desc("rentCount"), Sort.Order.asc("id"));
            case "newest" -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
            case "price_asc" -> Sort.by(Sort.Order.asc("pricePerDay"), Sort.Order.asc("id"));
            case "price_desc" -> Sort.by(Sort.Order.desc("pricePerDay"), Sort.Order.asc("id"));
            default -> throw ApiException.badRequest("sort chỉ nhận popular, newest, price_asc, price_desc");
        };
        List<ProductSize> sizeList = new ArrayList<>();
        for (String s : sizes == null ? List.<String>of() : sizes) {
            try {
                sizeList.add(ProductSize.valueOf(s.trim()));
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest("Size không hợp lệ: " + s);
            }
        }
        if ((minPrice != null && minPrice < 0) || (maxPrice != null && maxPrice < 0)) {
            throw ApiException.badRequest("Giá không được âm");
        }
        if (minPrice != null && maxPrice != null && minPrice > maxPrice) {
            throw ApiException.badRequest("minPrice không được lớn hơn maxPrice");
        }
        String text = q == null ? "" : q.trim();
        if (text.length() > 100) {
            throw ApiException.badRequest("Từ khóa tối đa 100 ký tự");
        }

        Specification<Product> spec = ProductSearchSpecs.active();
        if (category != null && !category.isBlank()) {
            spec = spec.and(ProductSearchSpecs.category(categoryRepository.findBySlug(category.trim())
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục"))));
        }
        if (occasion != null && !occasion.isBlank()) {
            spec = spec.and(ProductSearchSpecs.occasion(occasionRepository.findBySlug(occasion.trim())
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy dịp sử dụng"))));
        }
        if (!sizeList.isEmpty() || available) {
            spec = spec.and(ProductSearchSpecs.hasItem(sizeList, available));
        }
        if (minPrice != null) {
            spec = spec.and(ProductSearchSpecs.minPrice(minPrice));
        }
        if (maxPrice != null) {
            spec = spec.and(ProductSearchSpecs.maxPrice(maxPrice));
        }
        if (!text.isEmpty()) {
            spec = spec.and(ProductSearchSpecs.nameContains(text));
        }

        Page<Product> found = productRepository.findAll(spec, PageRequest.of(page - 1, limit, order));
        return PageResponse.of(new PageImpl<>(toCards(found.getContent()), found.getPageable(), found.getTotalElements()));
    }

    /** Dựng thẻ theo đúng thứ tự products. Gọi trong transaction. Trang yêu thích dùng lại. */
    public List<ProductCardDto> toCards(List<Product> products) {
        if (products.isEmpty()) {
            return List.of();
        }
        List<Long> ids = products.stream().map(Product::getId).toList();

        Map<Long, List<ProductItem>> itemsByProduct = productItemRepository
                .findByProductIdInAndStatusNot(ids, ProductItemStatus.RETIRED).stream()
                .collect(Collectors.groupingBy(i -> i.getProduct().getId()));

        Map<Long, String> imageByProduct = productMediaRepository
                .findByProductIdInAndTypeAndPrimaryTrue(ids, ProductMediaType.IMAGE).stream()
                .collect(Collectors.toMap(m -> m.getProduct().getId(), ProductMedia::getUrl, (a, b) -> a));

        return products.stream()
                .map(p -> ProductCardDto.from(p,
                        itemsByProduct.getOrDefault(p.getId(), List.of()),
                        mediaUrls.toPublic(imageByProduct.get(p.getId()))))
                .toList();
    }
}
