package com.rentwear.product;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.category.CategoryRepository;
import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

@WebMvcTest(value = ProductController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class ProductCategoryFilterTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private ProductDetailService productDetailService;

    private final ProductRepository productRepository = mock();
    private final CategoryRepository categoryRepository = mock();
    private final ProductService service = new ProductService(productRepository, null, null, categoryRepository,
            new MediaUrls("http://localhost:8080"));

    @Test
    void controller_categoryWithoutToken_returns200() throws Exception {
        given(productService.getCards("ao-dai", "popular", 12)).willReturn(List.of(
                new ProductCardDto(6L, "ao-dai-do", "Áo dài đỏ", "M", 600000L, 180000L, "Thuê theo ngày", 0, 1, "Còn 1 bộ", null)));

        mockMvc.perform(get("/api/products").param("category", "ao-dai"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(6));
    }

    @Test
    void controller_unknownCategory_returns404() throws Exception {
        given(productService.getCards("khong-co", "popular", 12))
                .willThrow(ApiException.notFound("Không tìm thấy danh mục"));

        mockMvc.perform(get("/api/products").param("category", "khong-co"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void service_unknownCategory_isNotFound() {
        assertThatThrownBy(() -> service.getCards("khong-co", "popular", 12))
                .isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }

    @Test
    void service_trimsSlugAndFiltersActive() {
        given(categoryRepository.existsBySlug("ao-dai")).willReturn(true);

        service.getCards(" ao-dai ", "popular", 12);

        verify(productRepository).findByStatusAndCategory_Slug(eq(ProductStatus.ACTIVE), eq("ao-dai"), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void service_blankCategory_isNotFiltered(String category) {
        service.getCards(category, "popular", 12);

        verify(productRepository).findByStatus(eq(ProductStatus.ACTIVE), any());
        verifyNoInteractions(categoryRepository);
    }
}
