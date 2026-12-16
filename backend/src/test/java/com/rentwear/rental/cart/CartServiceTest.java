package com.rentwear.rental.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import com.rentwear.config.TimeConfig;
import com.rentwear.product.Product;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductSize;
import com.rentwear.product.ProductStatus;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.cart.dto.AddCartItemRequest;
import com.rentwear.rental.cart.dto.CartDto;
import com.rentwear.rental.cart.dto.CartItemDto;
import com.rentwear.rental.order.OrderMapper;

class CartServiceTest {
    private static final Long USER = 3L;
    private static final LocalDate START = LocalDate.parse("2026-12-20");
    private static final LocalDate END = LocalDate.parse("2026-12-22");

    private final CartItemRepository cartItemRepository = mock();
    private final ProductRepository productRepository = mock();
    private final AvailabilityService availability = mock();
    private final OrderExpiryService expiry = mock();
    private final OrderMapper mapper = mock(); // thumbnails() mặc định trả Map rỗng
    private final CartService service;
    private final Product vest = product(4L, ProductStatus.ACTIVE);

    CartServiceTest() {
        // Hôm nay 16/12/2026 giờ VN
        Clock clock = Clock.fixed(Instant.parse("2026-12-16T03:00:00Z"), TimeConfig.VIETNAM);
        RentalPolicies policies = mock();
        given(policies.minLeadDays()).willReturn(1);
        given(policies.bookingWindowDays()).willReturn(90);
        given(policies.minRentalDays()).willReturn(1);
        given(policies.maxRentalDays()).willReturn(14);
        service = new CartService(cartItemRepository, productRepository, availability,
                new RentalDates(clock, policies), expiry, mapper, clock);
    }

    @BeforeEach
    void setUp() {
        given(productRepository.findById(4L)).willReturn(Optional.of(vest));
        given(availability.countBookable(4L, ProductSize.M, "Đen")).willReturn(5);
        given(cartItemRepository.save(any())).willAnswer(inv -> inv.getArgument(0));
    }

    private static Product product(Long id, ProductStatus status) {
        Product p = new Product();
        p.setId(id);
        p.setName("Vest nam 6 cúc dáng ôm");
        p.setSlug("vest-nam-6-cuc-dang-om");
        p.setPricePerDay(300_000L);
        p.setDepositAmount(1_500_000L);
        p.setStatus(status);
        return p;
    }

    private static CartItem line(Long id, Product p, LocalDate start, LocalDate end, int qty) {
        CartItem c = new CartItem();
        c.setId(id);
        c.setUserId(USER);
        c.setProduct(p);
        c.setSize(ProductSize.M);
        c.setColor("Đen");
        c.setStartDate(start);
        c.setEndDate(end);
        c.setQuantity(qty);
        return c;
    }

    private void cartHas(CartItem... lines) {
        given(cartItemRepository.findByUserIdOrderByStartDateAscEndDateAscIdAsc(USER)).willReturn(List.of(lines));
    }

    private void freeCount(int free) {
        given(availability.freeCount(4L, ProductSize.M, "Đen", START, END)).willReturn(free);
    }

    private CartItemDto add(int qty) {
        return service.add(USER, new AddCartItemRequest(4L, "M", " Đen ", START, END, qty));
    }

    @Test
    void add_sameProductSizeColorDates_addsToExistingLine() {
        CartItem existing = line(7L, vest, START, END, 2);
        cartHas(existing);
        freeCount(5);

        CartItemDto dto = add(2);

        verify(expiry).expireOverdue();
        verify(cartItemRepository).save(existing);
        assertThat(dto.id()).isEqualTo(7L);
        assertThat(dto.quantity()).isEqualTo(4);
        assertThat(dto.rentalDays()).isEqualTo(3);
        assertThat(dto.rentalFee()).isEqualTo(300_000L * 3 * 4);
        assertThat(dto.depositAmount()).isEqualTo(1_500_000L * 4);
        assertThat(dto.totalAmount()).isEqualTo(300_000L * 3 * 4 + 1_500_000L * 4);
        assertThat(dto.freeCount()).isEqualTo(5);
        assertThat(dto.problem()).isNull();
    }

    @Test
    void add_totalOverFive_cartLimit_lineUnchanged() {
        CartItem existing = line(7L, vest, START, END, 4);
        cartHas(existing);
        freeCount(5);

        assertThatThrownBy(() -> add(2))
                .hasFieldOrPropertyWithValue("code", "CART_LIMIT")
                .hasMessage("Mỗi món tối đa 5 bộ");
        assertThat(existing.getQuantity()).isEqualTo(4);
        verify(cartItemRepository, never()).save(any());
    }

    @Test
    void add_newLine_whenCartHas20Lines_cartFull() {
        List<CartItem> lines = new ArrayList<>();
        for (long i = 1; i <= 20; i++) {
            lines.add(line(i, vest, START.plusDays(i), END.plusDays(i), 1));
        }
        cartHas(lines.toArray(CartItem[]::new));
        freeCount(5);

        assertThatThrownBy(() -> add(1))
                .hasFieldOrPropertyWithValue("code", "CART_FULL")
                .hasMessage("Giỏ thuê tối đa 20 món");
    }

    @Test
    void add_notEnoughFreeItems_itemsUnavailable() {
        cartHas();
        freeCount(1);

        assertThatThrownBy(() -> add(2))
                .hasFieldOrPropertyWithValue("code", "ITEMS_UNAVAILABLE")
                .hasMessage("Chỉ còn 1 bộ trống từ 20/12 đến 22/12");
        verify(cartItemRepository, never()).save(any());
    }

    @Test
    void add_sameNewLineInsertedConcurrently_cartConflict() {
        cartHas();
        freeCount(5);
        given(cartItemRepository.save(any())).willThrow(new DataIntegrityViolationException("could not execute statement",
                new RuntimeException("ERROR: duplicate key value violates unique constraint \"uq_cart_items_line\"")));

        assertThatThrownBy(() -> add(1))
                .hasFieldOrPropertyWithValue("code", "CART_CONFLICT")
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
                .hasMessage("Món này vừa được thêm vào giỏ, vui lòng tải lại giỏ");
    }

    @Test
    void add_hiddenProduct_productUnavailable() {
        vest.setStatus(ProductStatus.HIDDEN);
        assertThatThrownBy(() -> add(1)).hasFieldOrPropertyWithValue("code", "PRODUCT_UNAVAILABLE");
    }

    @Test
    void add_variantWithoutItems_notFound() {
        given(availability.countBookable(4L, ProductSize.M, "Đen")).willReturn(0);
        assertThatThrownBy(() -> add(1))
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND")
                .hasMessage("Không có bộ size M màu Đen");
    }

    @Test
    void get_marksProblemPerLine() {
        Product hidden = product(5L, ProductStatus.HIDDEN);
        CartItem ok = line(1L, vest, START, END, 1);
        CartItem notEnough = line(2L, vest, START, END, 3);
        CartItem expired = line(3L, vest, LocalDate.parse("2026-12-16"), LocalDate.parse("2026-12-17"), 1);
        CartItem hiddenLine = line(4L, hidden, START, END, 1);
        cartHas(ok, notEnough, expired, hiddenLine);
        given(availability.freeCount(any(), any(), any(), any(), any())).willReturn(2);
        given(availability.freeCount(eq(5L), any(), any(), any(), any())).willReturn(0);

        CartDto cart = service.get(USER);

        verify(expiry).expireOverdue();
        assertThat(cart.count()).isEqualTo(4);
        assertThat(cart.items()).extracting(CartItemDto::problem)
                .containsExactly(null, "NOT_ENOUGH_ITEMS", "DATES_EXPIRED", "PRODUCT_HIDDEN");
        assertThat(cart.items().get(1).freeCount()).isEqualTo(2);
    }
}
