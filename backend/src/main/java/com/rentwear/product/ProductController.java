package com.rentwear.product;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rentwear.common.PageResponse;
import com.rentwear.product.dto.CalendarDto;
import com.rentwear.product.dto.ProductDetailDto;
import com.rentwear.product.dto.QuoteDto;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {
    private final ProductService productService;
    private final ProductDetailService productDetailService;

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

    @GetMapping("/{slug}")
    public ProductDetailDto get(@PathVariable String slug) {
        return productDetailService.get(slug);
    }

    // required = false: thiếu tham số thì service báo 400 (GlobalExceptionHandler chưa bắt lỗi thiếu tham số, sẽ ra 500)
    @GetMapping("/{slug}/calendar")
    public CalendarDto calendar(@PathVariable String slug,
            @RequestParam(required = false) ProductSize size,
            @RequestParam(required = false) String color,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        return productDetailService.calendar(slug, size, color, from, to);
    }

    @GetMapping("/{slug}/quote")
    public QuoteDto quote(@PathVariable String slug,
            @RequestParam(required = false) ProductSize size,
            @RequestParam(required = false) String color,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "1") int quantity) {
        return productDetailService.quote(slug, size, color, startDate, endDate, quantity);
    }
}
