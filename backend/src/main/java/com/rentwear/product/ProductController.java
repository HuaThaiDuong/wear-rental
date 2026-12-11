package com.rentwear.product;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.common.PageResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {
    private final ProductService productService;

    @GetMapping
    public List<ProductCardDto> getCards(
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "popular") String sort,
            @RequestParam(defaultValue = "12") int limit) {
        if (category == null || category.isBlank()) {
            return productService.getCards(sort, limit);
        }
        return productService.getCards(category, sort, limit);
    }

    @GetMapping("/search")
    public PageResponse<ProductCardDto> search(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String occasion,
            @RequestParam(required = false) List<String> sizes,
            @RequestParam(defaultValue = "false") boolean available,
            @RequestParam(required = false) Long minPrice,
            @RequestParam(required = false) Long maxPrice,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "popular") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "24") int limit) {
        return productService.search(category, occasion, sizes, available, minPrice, maxPrice, q, sort, page, limit);
    }
}
