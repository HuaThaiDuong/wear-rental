package com.rentwear.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.data.jpa.domain.Specification;

import com.rentwear.category.Category;
import com.rentwear.common.MediaUrls;
import com.rentwear.config.TimeConfig;
import com.rentwear.occasion.Occasion;
import com.rentwear.product.dto.CalendarDto;
import com.rentwear.product.dto.ProductDetailDto;
import com.rentwear.product.dto.ProductDetailDto.Media;
import com.rentwear.product.dto.QuoteDto;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.DayFree;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.Variant;

class ProductDetailServiceTest {
    private static final LocalDate D20 = LocalDate.parse("2026-12-20");
    private static final LocalDate D22 = LocalDate.parse("2026-12-22");

    private final ProductRepository productRepository = mock();
    private final ProductMediaRepository mediaRepository = mock();
    private final ProductItemRepository itemRepository = mock();
    private final RentalPolicies policies = mock();
    private final OrderExpiryService expiry = mock();
    // 16/12/2026 10:00 giờ VN
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-16T03:00:00Z"), TimeConfig.VIETNAM);
    private final RentalDates rentalDates = new RentalDates(clock, policies);
    // Thật, trừ các hàm chạy SQL (calendar, freeCount)
    private final AvailabilityService availability = spy(new AvailabilityService(itemRepository, rentalDates));
    private final ProductDetailService service = new ProductDetailService(productRepository, mediaRepository,
            availability, rentalDates, policies, expiry, new MediaUrls("https://api.test"));
    private final Product product = new Product();

    @BeforeEach
    void setUp() {
        given(policies.minLeadDays()).willReturn(1);
        given(policies.bookingWindowDays()).willReturn(90);
        given(policies.minRentalDays()).willReturn(1);
        given(policies.maxRentalDays()).willReturn(14);

        Category category = new Category();
        category.setId(2L);
        category.setSlug("vest-suit");
        product.setId(4L);
        product.setSlug("vest");
        product.setCategory(category);
        product.setPricePerDay(300_000L);
        product.setDepositAmount(1_500_000L);
        given(productRepository.findOne(any(Specification.class))).willReturn(Optional.of(product));
    }

    private void items(ProductItem... items) {
        given(itemRepository.findByProductId(4L)).willReturn(List.of(items));
    }

    private static ProductItem item(ProductSize size, String color, ProductItemStatus status) {
        ProductItem i = new ProductItem();
        i.setSize(size);
        i.setColor(color);
        i.setStatus(status);
        return i;
    }

    private static Occasion occasion(long id, int sortOrder) {
        Occasion o = new Occasion();
        o.setId(id);
        o.setSortOrder(sortOrder);
        return o;
    }

    private static ProductMedia media(ProductMediaType type, String url, boolean primary) {
        ProductMedia m = new ProductMedia();
        m.setType(type);
        m.setUrl(url);
        m.setPrimary(primary);
        return m;
    }

    private static void assertError(Runnable call, String code, String message) {
        assertThatThrownBy(call::run).hasFieldOrPropertyWithValue("code", code).hasMessageContaining(message);
    }

    @Test
    void get_variants_skipRepairAndRetired_sizeOrderFreeLast() {
        items(item(ProductSize.FREE, null, ProductItemStatus.AVAILABLE),
                item(ProductSize.XXL, "Đen", ProductItemStatus.RENTED),
                item(ProductSize.M, "Trắng", ProductItemStatus.CLEANING),
                item(ProductSize.M, null, ProductItemStatus.AVAILABLE),
                item(ProductSize.M, "Trắng", ProductItemStatus.AVAILABLE),
                item(ProductSize.XS, "Đen", ProductItemStatus.AVAILABLE),
                item(ProductSize.XS, "Đen", ProductItemStatus.REPAIR),
                item(ProductSize.L, "Đen", ProductItemStatus.RETIRED));

        assertThat(service.get("vest").variants()).containsExactly(
                new Variant(ProductSize.XS, "Đen", 1),
                new Variant(ProductSize.M, null, 1),
                new Variant(ProductSize.M, "Trắng", 2),
                new Variant(ProductSize.XXL, "Đen", 1),
                new Variant(ProductSize.FREE, null, 1));
    }

    @Test
    void get_primaryImageFirst_videosLast_fullUrls_occasionsSorted() {
        product.setOccasions(Set.of(occasion(1, 2), occasion(8, 1), occasion(3, 2)));
        given(mediaRepository.findByProductIdAndTypeOrderBySortOrderAscIdAsc(4L, ProductMediaType.IMAGE)).willReturn(List.of(
                media(ProductMediaType.IMAGE, "/images/b.webp", false), media(ProductMediaType.IMAGE, "/images/a.webp", true)));
        given(mediaRepository.findByProductIdAndTypeOrderBySortOrderAscIdAsc(4L, ProductMediaType.VIDEO)).willReturn(List.of(
                media(ProductMediaType.VIDEO, "https://res.test/v.mp4", false)));

        ProductDetailDto detail = service.get("vest");

        assertThat(detail.media()).containsExactly(
                new Media(ProductMediaType.IMAGE, "https://api.test/images/a.webp"),
                new Media(ProductMediaType.IMAGE, "https://api.test/images/b.webp"),
                new Media(ProductMediaType.VIDEO, "https://res.test/v.mp4"));
        assertThat(detail.occasions()).extracting(ProductDetailDto.Ref::id).containsExactly(8L, 1L, 3L);
        assertThat(detail.variants()).isEmpty();
    }

    // HIDDEN bị loại trong câu truy vấn, kiểm bằng check.sh trên DB thật
    @Test
    void productNotFound_is404_everywhere() {
        given(productRepository.findOne(any(Specification.class))).willReturn(Optional.empty());

        assertError(() -> service.get("x"), "NOT_FOUND", "Không tìm thấy sản phẩm");
        assertError(() -> service.calendar("x", ProductSize.M, null, D20, D22), "NOT_FOUND", "Không tìm thấy sản phẩm");
        assertError(() -> service.quote("x", ProductSize.M, null, D20, D22, 1), "NOT_FOUND", "Không tìm thấy sản phẩm");
    }

    @Test
    void calendar_blankColorIsNull_expiresFirst() {
        items(item(ProductSize.M, null, ProductItemStatus.AVAILABLE));
        List<DayFree> days = List.of(new DayFree(D20, 1));
        willReturn(days).given(availability).calendar(4L, ProductSize.M, null, D20, D20);

        assertThat(service.calendar("vest", ProductSize.M, "  ", D20, D20)).isEqualTo(new CalendarDto(
                ProductSize.M, null, 1, LocalDate.parse("2026-12-17"), LocalDate.parse("2027-03-16"), 1, 14, days));
        InOrder order = inOrder(expiry, availability);
        order.verify(expiry).expireOverdue();
        order.verify(availability).calendar(4L, ProductSize.M, null, D20, D20);
    }

    @Test
    void calendar_badRange_is400_92DaysOk() {
        items(item(ProductSize.M, null, ProductItemStatus.AVAILABLE));
        willReturn(List.of()).given(availability).calendar(4L, ProductSize.M, null, D20, D20.plusDays(92));

        assertError(() -> service.calendar("vest", ProductSize.M, null, D22, D20), "BAD_REQUEST", "from");
        assertError(() -> service.calendar("vest", ProductSize.M, null, null, D20), "BAD_REQUEST", "from");
        assertError(() -> service.calendar("vest", ProductSize.M, null, D20, D20.plusDays(93)), "BAD_REQUEST", "92");
        assertError(() -> service.calendar("vest", null, null, D20, D22), "BAD_REQUEST", "Size");
        assertThat(service.calendar("vest", ProductSize.M, null, D20, D20.plusDays(92)).days()).isEmpty();
    }

    @Test
    void unknownVariant_is404() {
        items(item(ProductSize.M, "Đen", ProductItemStatus.REPAIR));

        assertError(() -> service.calendar("vest", ProductSize.M, " Đen ", D20, D22), "NOT_FOUND", "Không có bộ size M màu Đen");
        assertError(() -> service.quote("vest", ProductSize.M, "Đen", D20, D22, 1), "NOT_FOUND", "Không có bộ size M màu Đen");
    }

    @Test
    void quote_2itemsFor3days() {
        items(item(ProductSize.M, "Đen", ProductItemStatus.AVAILABLE), item(ProductSize.M, "Đen", ProductItemStatus.RENTED));
        willReturn(2).given(availability).freeCount(4L, ProductSize.M, "Đen", D20, D22);

        assertThat(service.quote("vest", ProductSize.M, "Đen", D20, D22, 2)).isEqualTo(
                new QuoteDto(true, 2, 2, 3, 300_000L, 1_800_000L, 3_000_000L, 4_800_000L));
    }

    @Test
    void quote_notEnough_isAvailableFalse() {
        items(item(ProductSize.M, "Đen", ProductItemStatus.AVAILABLE), item(ProductSize.M, "Đen", ProductItemStatus.RENTED));
        willReturn(1).given(availability).freeCount(4L, ProductSize.M, "Đen", D20, D22);

        QuoteDto quote = service.quote("vest", ProductSize.M, "Đen", D20, D22, 2);

        assertThat(quote.available()).isFalse();
        assertThat(quote.freeCount()).isEqualTo(1);
    }

    @Test
    void quote_badDatesOrQuantity_is400() {
        items(item(ProductSize.M, null, ProductItemStatus.AVAILABLE));
        LocalDate today = LocalDate.parse("2026-12-16");

        assertError(() -> service.quote("vest", ProductSize.M, null, today, D20, 1), "INVALID_DATES", "17/12/2026");
        assertError(() -> service.quote("vest", ProductSize.M, null, D20, null, 1), "INVALID_DATES", "");
        assertError(() -> service.quote("vest", ProductSize.M, null, D20, D22, 0), "BAD_REQUEST", "Số lượng");
        assertError(() -> service.quote("vest", ProductSize.M, null, D20, D22, 6), "BAD_REQUEST", "Số lượng");
    }
}
