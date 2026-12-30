package com.rentwear.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.category.CategoryRepository;
import com.rentwear.common.MediaUrls;
import com.rentwear.common.PageResponse;
import com.rentwear.occasion.OccasionRepository;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

@WebMvcTest(value = ProductController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class ProductSearchTest {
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
    private final OccasionRepository occasionRepository = mock();
    private final ProductService service = new ProductService(productRepository, null, null, categoryRepository,
            new MediaUrls("http://localhost:8080"));

    @BeforeEach
    void setUp() {
        service.occasionRepository = occasionRepository;
    }

    @SuppressWarnings("unchecked")
    private void stubEmptyPage() {
        given(productRepository.findAll(any(Specification.class), any(Pageable.class)))
                .willAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(1), 0));
    }

    private void assertBadRequest(List<String> sizes, Long min, Long max, String q, String sort, int page, int limit) {
        assertThatThrownBy(() -> service.search(null, null, sizes, false, min, max, q, sort, page, limit))
                .hasFieldOrPropertyWithValue("code", "BAD_REQUEST");
        verifyNoInteractions(productRepository);
    }

    @Test
    void badParams_areBadRequest() {
        assertBadRequest(null, null, null, null, "abc", 1, 24);
        assertBadRequest(List.of("M", "ZZ"), null, null, null, "popular", 1, 24);
        assertBadRequest(null, 5L, 1L, null, "popular", 1, 24);
        assertBadRequest(null, -1L, null, null, "popular", 1, 24);
        assertBadRequest(null, null, null, "a".repeat(101), "popular", 1, 24);
        assertBadRequest(null, null, null, null, "popular", 0, 24);
        assertBadRequest(null, null, null, null, "popular", 1, 49);
    }

    @Test
    void badParamsCheckedBeforeUnknownCategory() {
        assertThatThrownBy(() -> service.search("khong-co", null, null, false, null, null, null, "abc", 1, 24))
                .hasFieldOrPropertyWithValue("code", "BAD_REQUEST");
    }

    @Test
    void unknownCategoryOrOccasion_isNotFound() {
        assertThatThrownBy(() -> service.search("khong-co", null, null, false, null, null, null, "popular", 1, 24))
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND").hasMessage("Không tìm thấy danh mục");
        given(occasionRepository.findBySlug("khong-co")).willReturn(Optional.empty());
        assertThatThrownBy(() -> service.search(" ", "khong-co", null, false, null, null, null, "popular", 1, 24))
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND").hasMessage("Không tìm thấy dịp sử dụng");
    }

    @Test
    void noFilters_firstPageOf24ByPopular() {
        stubEmptyPage();

        PageResponse<ProductCardDto> result = service.search(null, null, null, false, null, null, "  ", "popular", 1, 24);

        ArgumentCaptor<Pageable> page = ArgumentCaptor.captor();
        verify(productRepository).findAll(any(Specification.class), page.capture());
        assertThat(page.getValue()).isEqualTo(PageRequest.of(0, 24,
                Sort.by(Sort.Order.desc("rentCount"), Sort.Order.asc("id"))));
        assertThat(result).isEqualTo(new PageResponse<>(List.of(), 1, 24, 0, 0));
        verifyNoInteractions(categoryRepository, occasionRepository);
    }

    @Test
    void controller_withoutToken_returnsPageResponse() throws Exception {
        given(productService.search(null, null, List.of("M", "L"), true, null, null, null, "price_asc", 2, 24))
                .willReturn(new PageResponse<>(List.of(), 2, 24, 30, 2));

        mockMvc.perform(get("/api/products/search")
                        .param("sizes", "M,L").param("available", "true").param("sort", "price_asc").param("page", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.limit").value(24))
                .andExpect(jsonPath("$.totalItems").value(30))
                .andExpect(jsonPath("$.totalPages").value(2));
    }
}
