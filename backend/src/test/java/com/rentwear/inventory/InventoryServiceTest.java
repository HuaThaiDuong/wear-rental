package com.rentwear.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.common.PageResponse;
import com.rentwear.config.TimeConfig;
import com.rentwear.inventory.dto.BookingDto;
import com.rentwear.inventory.dto.InventoryItemRow;
import com.rentwear.inventory.dto.InventoryProductRow;
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductSize;
import com.rentwear.product.ProductStatus;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

// Lọc theo q, status, size, productId chạy bằng SQL của Postgres: kiểm ở state/h3/skills/check.sh, state/h5/skills/check.sh
@WebMvcTest(value = InventoryController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class InventoryServiceTest {
    // 17h30 UTC ngày 15 = 0h30 ngày 16 giờ VN
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-15T17:30:00Z"), TimeConfig.VIETNAM);
    private static final LocalDate TODAY = LocalDate.parse("2026-12-16");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private InventoryService mockService;

    private final InventoryItemRepository repository = mock();
    private final ProductRepository productRepository = mock();
    private final OrderExpiryService expiry = mock();
    private final OrderMapper orderMapper = mock();
    private final InventoryService service = new InventoryService(repository, productRepository, expiry,
            orderMapper, CLOCK);

    private static Product product(long id, String name) {
        Product p = new Product();
        p.setId(id);
        p.setName(name);
        return p;
    }

    private static ProductItem item(long id, Product p, ProductItemStatus status) {
        ProductItem i = new ProductItem();
        i.setId(id);
        i.setProduct(p);
        i.setStatus(status);
        return i;
    }

    private static ProductItem item(long id) {
        return item(id, product(4L, "Vest nam 6 cúc dáng ôm"), ProductItemStatus.AVAILABLE);
    }

    private static RentalOrderItem booking(ProductItem item, long orderId, String start, String end) {
        RentalOrder o = new RentalOrder();
        o.setId(orderId);
        o.setStatus(RentalOrderStatus.CONFIRMED);
        RentalOrderItem r = new RentalOrderItem();
        r.setOrder(o);
        r.setProductItem(item);
        r.setStartDate(LocalDate.parse(start));
        r.setEndDate(LocalDate.parse(end));
        return r;
    }

    private static JwtRequestPostProcessor as(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void list_bookingIsNearest_upcomingCountPerItem_thumbnail() {
        ProductItem booked = item(13L);
        ProductItem free = item(14L);
        PageRequest page = PageRequest.of(0, 20, Sort.by("code"));
        given(repository.findAll(any(Specification.class), any(PageRequest.class)))
                .willReturn(new PageImpl<>(List.of(booked, free), page, 2));
        given(repository.findUpcoming(List.of(13L, 14L), TODAY)).willReturn(List.of(
                booking(booked, 123L, "2026-12-20", "2026-12-22"), booking(booked, 99L, "2026-12-25", "2026-12-26")));
        given(orderMapper.thumbnails(Set.of(4L))).willReturn(Map.of(4L, "http://img.test/a.webp"));

        PageResponse<InventoryItemRow> res = service.list(null, null, null, null, 1, 20);

        assertThat(res.totalItems()).isEqualTo(2);
        InventoryItemRow first = res.items().getFirst();
        assertThat(first.booking()).isEqualTo(new BookingDto(123L, "RW000123", RentalOrderStatus.CONFIRMED,
                LocalDate.parse("2026-12-20"), LocalDate.parse("2026-12-22")));
        assertThat(first.upcomingCount()).isEqualTo(2);
        assertThat(first.thumbnailUrl()).isEqualTo("http://img.test/a.webp");
        assertThat(res.items().get(1).booking()).isNull();
        assertThat(res.items().get(1).upcomingCount()).isZero();
        // Nhả lịch đơn quá hạn trước khi đọc lịch
        var order = inOrder(expiry, repository);
        order.verify(expiry).expireOverdue();
        order.verify(repository).findUpcoming(any(), any());
    }

    @Test
    void listProducts_matchedFollowsFilter_otherCountsCoverAllItems() {
        Product vest = product(4L, "Vest nam 6 cúc dáng ôm");
        Product dress = product(9L, "Váy cưới");
        ProductItem cleaning = item(13L, vest, ProductItemStatus.CLEANING);
        ProductItem free = item(14L, vest, ProductItemStatus.AVAILABLE);
        ProductItem retired = item(15L, vest, ProductItemStatus.RETIRED);
        ProductItem other = item(20L, dress, ProductItemStatus.CLEANING);
        given(productRepository.findAll(any(Specification.class), any(PageRequest.class)))
                .willReturn(new PageImpl<>(List.of(vest, dress), PageRequest.of(1, 2), 5));
        // Lần 1: mọi bộ của trang; lần 2: các bộ khớp status=CLEANING
        given(repository.findAll(any(Specification.class)))
                .willReturn(List.of(cleaning, free, retired, other)).willReturn(List.of(cleaning, other));
        // Bộ 14 có 2 lịch giữ vẫn chỉ là 1 bộ
        given(repository.findUpcoming(List.of(13L, 14L, 15L, 20L), TODAY)).willReturn(List.of(
                booking(free, 1L, "2026-12-16", "2026-12-16"), booking(free, 2L, "2026-12-20", "2026-12-21")));
        given(orderMapper.thumbnails(List.of(4L, 9L))).willReturn(Map.of(4L, "http://img.test/a.webp"));

        PageResponse<InventoryProductRow> res =
                service.listProducts(null, List.of(ProductItemStatus.CLEANING), null, 2, 2);

        assertThat(res.totalItems()).isEqualTo(5);
        assertThat(res.page()).isEqualTo(2);
        assertThat(res.items()).extracting(InventoryProductRow::productId).containsExactly(4L, 9L);
        InventoryProductRow first = res.items().getFirst();
        assertThat(first.totalItems()).isEqualTo(3);
        assertThat(first.matchedItems()).isEqualTo(1);
        assertThat(first.bookedItems()).isEqualTo(1);
        assertThat(first.thumbnailUrl()).isEqualTo("http://img.test/a.webp");
        assertThat(first.statusCounts()).isEqualTo(Map.of(ProductItemStatus.AVAILABLE, 1, ProductItemStatus.CLEANING, 1,
                ProductItemStatus.RENTED, 0, ProductItemStatus.REPAIR, 0, ProductItemStatus.RETIRED, 1));
        InventoryProductRow second = res.items().get(1);
        assertThat(second.totalItems()).isEqualTo(1);
        assertThat(second.matchedItems()).isEqualTo(1);
        assertThat(second.bookedItems()).isZero();
        var order = inOrder(expiry, productRepository);
        order.verify(expiry).expireOverdue();
        order.verify(productRepository).findAll(any(Specification.class), any(PageRequest.class));
    }

    @Test
    void list_badParams_areBadRequest() {
        assertBadRequest(null, 0, 20);
        assertBadRequest(null, 1, 0);
        assertBadRequest(null, 1, 101);
        assertBadRequest("a".repeat(101), 1, 20);
        verifyNoInteractions(repository, productRepository);
    }

    private void assertBadRequest(String q, int page, int limit) {
        assertThatThrownBy(() -> service.list(null, q, null, null, page, limit))
                .hasFieldOrPropertyWithValue("code", "BAD_REQUEST");
        assertThatThrownBy(() -> service.listProducts(q, null, null, page, limit))
                .hasFieldOrPropertyWithValue("code", "BAD_REQUEST");
    }

    @Test
    void controller_parsesFilters_unknownValueIs400() throws Exception {
        given(mockService.list(null, "VS-001", List.of(ProductItemStatus.AVAILABLE, ProductItemStatus.CLEANING),
                ProductSize.M, 1, 20)).willReturn(new PageResponse<>(List.of(), 1, 20, 0, 0));
        mockMvc.perform(get("/api/staff/items?q=VS-001&status=AVAILABLE,CLEANING&size=M").with(as("STAFF")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray());
        verify(mockService).list(null, "VS-001", List.of(ProductItemStatus.AVAILABLE, ProductItemStatus.CLEANING),
                ProductSize.M, 1, 20);
        for (String bad : List.of("?status=LOST", "?size=ZZ", "?productId=abc", "/products?status=LOST")) {
            mockMvc.perform(get("/api/staff/items" + bad).with(as("STAFF")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        }
        mockMvc.perform(get("/api/staff/items?productId=4&limit=100").with(as("STAFF"))).andExpect(status().isOk());
        verify(mockService).list(4L, null, null, null, 1, 100);
    }

    @Test
    void controller_products_parsesFilters() throws Exception {
        given(mockService.listProducts("VS-001", List.of(ProductItemStatus.AVAILABLE, ProductItemStatus.CLEANING),
                ProductSize.M, 2, 5)).willReturn(new PageResponse<>(List.of(new InventoryProductRow(4L, "Vest", "vest",
                        ProductStatus.ACTIVE, null, 3, 1, Map.of(ProductItemStatus.RENTED, 0), 1)), 2, 5, 6, 2));
        mockMvc.perform(get("/api/staff/items/products?q=VS-001&status=AVAILABLE,CLEANING&size=M&page=2&limit=5")
                .with(as("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(6))
                .andExpect(jsonPath("$.items[0].productId").value(4))
                .andExpect(jsonPath("$.items[0].matchedItems").value(1))
                .andExpect(jsonPath("$.items[0].statusCounts.RENTED").value(0));
    }

    @Test
    void controller_onlyStaffAndAdmin() throws Exception {
        for (String url : List.of("/api/staff/items", "/api/staff/items/products")) {
            mockMvc.perform(get(url)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(url).with(as("CUSTOMER"))).andExpect(status().isForbidden());
            mockMvc.perform(get(url).with(as("ADMIN"))).andExpect(status().isOk());
        }
    }
}
