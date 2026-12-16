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
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.security.SecurityConfig;

// Lọc theo q, status, size chạy bằng SQL của Postgres: kiểm ở state/h3/skills/check.sh
@WebMvcTest(value = InventoryController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class InventoryServiceTest {
    // 17h30 UTC ngày 15 = 0h30 ngày 16 giờ VN
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-15T17:30:00Z"), TimeConfig.VIETNAM);
    private static final LocalDate TODAY = LocalDate.parse("2026-12-16");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InventoryService mockService;

    private final InventoryItemRepository repository = mock();
    private final OrderExpiryService expiry = mock();
    private final OrderMapper orderMapper = mock();
    private final InventoryService service = new InventoryService(repository, expiry, orderMapper, CLOCK);

    private static ProductItem item(long id) {
        Product p = new Product();
        p.setId(4L);
        p.setName("Vest nam 6 cúc dáng ôm");
        ProductItem i = new ProductItem();
        i.setId(id);
        i.setProduct(p);
        i.setStatus(ProductItemStatus.AVAILABLE);
        return i;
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

        PageResponse<InventoryItemRow> res = service.list(null, null, null, 1, 20);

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
    void list_badParams_areBadRequest() {
        assertBadRequest(null, 0, 20);
        assertBadRequest(null, 1, 0);
        assertBadRequest(null, 1, 101);
        assertBadRequest("a".repeat(101), 1, 20);
        verifyNoInteractions(repository);
    }

    private void assertBadRequest(String q, int page, int limit) {
        assertThatThrownBy(() -> service.list(q, null, null, page, limit))
                .hasFieldOrPropertyWithValue("code", "BAD_REQUEST");
    }

    @Test
    void controller_parsesFilters_unknownValueIs400() throws Exception {
        given(mockService.list("VS-001", List.of(ProductItemStatus.AVAILABLE, ProductItemStatus.CLEANING),
                ProductSize.M, 1, 20)).willReturn(new PageResponse<>(List.of(), 1, 20, 0, 0));
        mockMvc.perform(get("/api/staff/items?q=VS-001&status=AVAILABLE,CLEANING&size=M").with(as("STAFF")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray());
        verify(mockService).list("VS-001", List.of(ProductItemStatus.AVAILABLE, ProductItemStatus.CLEANING),
                ProductSize.M, 1, 20);
        for (String bad : List.of("status=LOST", "size=ZZ")) {
            mockMvc.perform(get("/api/staff/items?" + bad).with(as("STAFF")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        }
    }

    @Test
    void controller_onlyStaffAndAdmin() throws Exception {
        mockMvc.perform(get("/api/staff/items")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/staff/items").with(as("CUSTOMER"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/staff/items").with(as("ADMIN"))).andExpect(status().isOk());
    }
}
