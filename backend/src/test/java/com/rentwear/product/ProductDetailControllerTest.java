package com.rentwear.product;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.product.dto.CalendarDto;
import com.rentwear.product.dto.ProductDetailDto;
import com.rentwear.product.dto.QuoteDto;
import com.rentwear.rental.DayFree;
import com.rentwear.rental.Variant;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

// Các request đều không kèm token: kiểm luôn 3 API này là public
@WebMvcTest(value = ProductController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class ProductDetailControllerTest {
    private static final LocalDate D20 = LocalDate.parse("2026-12-20");
    private static final LocalDate D22 = LocalDate.parse("2026-12-22");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private ProductDetailService service;

    @Test
    void detail_is200_searchStillGoesToSearch() throws Exception {
        given(service.get("vest")).willReturn(new ProductDetailDto(4L, "vest", "Vest", null,
                new ProductDetailDto.Ref(2L, "Vest & suit", "vest-suit"), List.of(), 300_000L, 1_500_000L, 142,
                List.of(new ProductDetailDto.Media(ProductMediaType.IMAGE, "https://api.test/a.webp")),
                List.of(new Variant(ProductSize.M, null, 1))));

        mockMvc.perform(get("/api/products/vest")).andExpect(status().isOk())
                .andExpect(jsonPath("$.category.slug").value("vest-suit"))
                .andExpect(jsonPath("$.media[0].type").value("IMAGE"))
                .andExpect(jsonPath("$.variants[0].size").value("M"))
                .andExpect(jsonPath("$.variants[0].itemCount").value(1));

        mockMvc.perform(get("/api/products/search")).andExpect(status().isOk());
        verify(productService).search(any(), any(), any(), anyBoolean(),
                any(), any(), any(), any(), anyInt(), anyInt());
    }

    @Test
    void calendar_readsAndWritesIsoDates() throws Exception {
        given(service.calendar("vest", ProductSize.M, "Đen", D20, D22)).willReturn(new CalendarDto(
                ProductSize.M, "Đen", 1, D20, D22, 1, 14, List.of(new DayFree(D20, 0))));

        mockMvc.perform(get("/api/products/vest/calendar").param("size", "M").param("color", "Đen")
                        .param("from", "2026-12-20").param("to", "2026-12-22"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstStartDate").value("2026-12-20"))
                .andExpect(jsonPath("$.days[0].date").value("2026-12-20"))
                .andExpect(jsonPath("$.days[0].freeCount").value(0));
    }

    @Test
    void quote_quantityDefaultsTo1() throws Exception {
        given(service.quote("vest", ProductSize.M, null, D20, D22, 1)).willReturn(
                new QuoteDto(false, 0, 1, 3, 300_000L, 900_000L, 1_500_000L, 2_400_000L));

        mockMvc.perform(get("/api/products/vest/quote").param("size", "M")
                        .param("startDate", "2026-12-20").param("endDate", "2026-12-22"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.totalAmount").value(2_400_000));
    }

    @Test
    void unreadableParams_are400() throws Exception {
        for (String query : List.of("size=XXXL", "size=M&from=20/12/2026", "size=M&from=2026-02-30")) {
            mockMvc.perform(get("/api/products/vest/calendar?" + query))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        }
    }
}
