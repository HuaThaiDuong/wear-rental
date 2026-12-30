package com.rentwear.wishlist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.common.ApiException;
import com.rentwear.product.Product;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductService;
import com.rentwear.product.ProductStatus;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

// Thêm trùng, bấm đúp, thứ tự và sản phẩm ẩn chạy bằng SQL của Postgres, test này không kiểm
@WebMvcTest(value = WishlistController.class,
        properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class WishlistServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-25T03:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private WishlistService mockService;

    private final WishlistRepository repository = mock();
    private final ProductRepository productRepository = mock();
    private final ProductService productService = mock();
    private final WishlistService service = new WishlistService(repository, productRepository, productService,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private void productIs(ProductStatus status) {
        Product p = new Product();
        p.setStatus(status);
        given(productRepository.findById(4L)).willReturn(Optional.of(p));
    }

    @Test
    void add_activeProductOnly() {
        productIs(ProductStatus.ACTIVE);
        service.add(3L, 4L);
        verify(repository).insertIfAbsent(3L, 4L, NOW);
    }

    @Test
    void add_hiddenOrUnknown_isNotFound() {
        productIs(ProductStatus.HIDDEN);
        for (long id : new long[] {4, 99}) {
            assertThatThrownBy(() -> service.add(3L, id)).isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo("NOT_FOUND");
        }
        verify(repository, never()).insertIfAbsent(any(), any(), any());
    }

    @Test
    void removeMissing_isFine() {
        service.remove(3L, 99L);
        verify(repository).remove(3L, 99L);
    }

    @Test
    void list_reusesProductCards_keepsTotal() {
        List<Product> found = List.of(new Product());
        given(repository.findActiveProducts(3L, PageRequest.of(1, 1)))
                .willReturn(new PageImpl<>(found, PageRequest.of(1, 1), 5));
        given(productService.toCards(found)).willReturn(List.of());
        var page = service.list(3L, 2, 1);
        assertThat(page.page()).isEqualTo(2);
        assertThat(page.totalItems()).isEqualTo(5);
        assertThatThrownBy(() -> service.list(3L, 0, 12)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list(3L, 1, 49)).isInstanceOf(ApiException.class);
    }

    private static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject("3")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void controller_customerOnly() throws Exception {
        mockMvc.perform(get("/api/me/wishlist")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/wishlist").with(as("STAFF"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/me/wishlist").with(as("CUSTOMER"))).andExpect(status().isOk());
        verify(mockService).list(3L, 1, 12);
        mockMvc.perform(put("/api/me/wishlist/4").with(as("CUSTOMER"))).andExpect(status().isNoContent());
        verify(mockService).add(3L, 4L);
        mockMvc.perform(delete("/api/me/wishlist/4").with(as("CUSTOMER"))).andExpect(status().isNoContent());
        verify(mockService).remove(3L, 4L);
    }
}
