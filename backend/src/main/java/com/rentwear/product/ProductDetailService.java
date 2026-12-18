package com.rentwear.product;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.category.Category;
import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.occasion.Occasion;
import com.rentwear.product.dto.CalendarDto;
import com.rentwear.product.dto.ProductDetailDto;
import com.rentwear.product.dto.ProductDetailDto.Media;
import com.rentwear.product.dto.ProductDetailDto.Ref;
import com.rentwear.product.dto.QuoteDto;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalPolicies;

import lombok.RequiredArgsConstructor;

/** Chi tiết sản phẩm, lịch trống, báo giá cho khách (contract iter2 mục 5). */
@Service
@RequiredArgsConstructor
public class ProductDetailService {
    static final int MAX_CALENDAR_DAYS = 92;
    static final int MAX_QUANTITY = 5;

    private final ProductRepository productRepository;
    private final ProductMediaRepository productMediaRepository;
    private final AvailabilityService availability;
    private final RentalDates rentalDates;
    private final RentalPolicies policies;
    private final OrderExpiryService expiry;
    private final MediaUrls mediaUrls;

    @Transactional(readOnly = true)
    public ProductDetailDto get(String slug) {
        Product p = findActive(slug);
        Category c = p.getCategory();
        List<Ref> occasions = p.getOccasions().stream()
                .sorted(Comparator.comparing(Occasion::getSortOrder).thenComparing(Occasion::getId))
                .map(o -> new Ref(o.getId(), o.getName(), o.getSlug())).toList();
        List<Media> media = Stream.of(ProductMediaType.IMAGE, ProductMediaType.VIDEO)
                .flatMap(type -> productMediaRepository
                        .findByProductIdAndTypeOrderBySortOrderAscIdAsc(p.getId(), type).stream())
                // Ảnh chính lên đầu; sorted giữ nguyên thứ tự của phần còn lại
                .sorted(Comparator.comparing(m -> !m.getPrimary()))
                .map(m -> new Media(m.getType(), mediaUrls.toPublic(m.getUrl()))).toList();
        return new ProductDetailDto(p.getId(), p.getSlug(), p.getName(), p.getDescription(),
                new Ref(c.getId(), c.getName(), c.getSlug()), occasions,
                p.getPricePerDay(), p.getDepositAmount(), p.getRentCount(),
                media, availability.variants(p.getId()));
    }

    // calendar, quote không có @Transactional: expireOverdue() cần kết nối DB riêng, gọi khi đang giữ một kết nối
    // thì nhiều khách xem lịch cùng lúc sẽ chờ nhau tới hết pool.
    public CalendarDto calendar(String slug, ProductSize size, String color, LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)
                || ChronoUnit.DAYS.between(from, to) > MAX_CALENDAR_DAYS) {
            throw ApiException.badRequest("Cần from, to với from ≤ to, cách nhau tối đa " + MAX_CALENDAR_DAYS + " ngày");
        }
        expiry.expireOverdue();
        Product p = findActive(slug);
        String variantColor = normalize(color);
        int total = requireVariant(p, size, variantColor);
        return new CalendarDto(size, variantColor, total,
                rentalDates.firstStartDate(), rentalDates.lastStartDate(),
                policies.minRentalDays(), policies.maxRentalDays(),
                availability.calendar(p.getId(), size, variantColor, from, to));
    }

    public QuoteDto quote(String slug, ProductSize size, String color, LocalDate start, LocalDate end, int quantity) {
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw ApiException.badRequest("Số lượng từ 1 đến " + MAX_QUANTITY);
        }
        expiry.expireOverdue();
        Product p = findActive(slug);
        String variantColor = normalize(color);
        requireVariant(p, size, variantColor);
        int days = rentalDates.validate(start, end);
        int free = availability.freeCount(p.getId(), size, variantColor, start, end);
        long rentalFee = p.getPricePerDay() * days * quantity;
        long deposit = p.getDepositAmount() * quantity;
        return new QuoteDto(free >= quantity, free, quantity, days, p.getPricePerDay(),
                rentalFee, deposit, rentalFee + deposit);
    }

    private Product findActive(String slug) {
        return productRepository.findOne((root, query, cb) -> cb.and(
                        cb.equal(root.get("slug"), slug), cb.equal(root.get("status"), ProductStatus.ACTIVE)))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));
    }

    private int requireVariant(Product p, ProductSize size, String color) {
        if (size == null) {
            throw ApiException.badRequest("Size không hợp lệ");
        }
        int total = availability.countBookable(p.getId(), size, color);
        if (total == 0) {
            throw ApiException.notFound("Không có bộ size " + size + (color == null ? "" : " màu " + color));
        }
        return total;
    }

    private static String normalize(String color) {
        return color == null || color.isBlank() ? null : color.trim();
    }
}
