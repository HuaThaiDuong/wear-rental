package com.rentwear.product.staff;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.common.PageResponse;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

@WebMvcTest(value = StaffProductController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class StaffProductControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private StaffProductService service;

    private static JwtRequestPostProcessor as(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private void emptyList() {
        given(service.list(null, null, null, 1, 20)).willReturn(new PageResponse<>(List.of(), 1, 20, 0, 0));
    }

    @Test
    void noToken_is401() throws Exception {
        mockMvc.perform(get("/api/staff/products")).andExpect(status().isUnauthorized());
    }

    @Test
    void customer_is403() throws Exception {
        mockMvc.perform(get("/api/staff/products").with(as("CUSTOMER"))).andExpect(status().isForbidden());
    }

    @Test
    void staffAndAdmin_get200WithPageResponse() throws Exception {
        emptyList();
        for (String role : List.of("STAFF", "ADMIN")) {
            mockMvc.perform(get("/api/staff/products").with(as(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items").isArray())
                    .andExpect(jsonPath("$.page").value(1))
                    .andExpect(jsonPath("$.totalPages").value(0));
        }
    }

    @Test
    void staff_cannotUseAdminCategories() throws Exception {
        mockMvc.perform(get("/api/admin/categories").with(as("STAFF"))).andExpect(status().isForbidden());
    }

    @Test
    void invalidBody_is400ValidationError() throws Exception {
        mockMvc.perform(post("/api/staff/products").with(as("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Ao","categoryId":3,"pricePerDay":5000,"depositAmount":0,
                                 "status":"DELETED","imageUrls":["ftp://x"]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/staff/products/4/items").with(as("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"size\":\"XXXL\",\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(patch("/api/staff/products/4/status").with(as("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELETED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void addItems_is201() throws Exception {
        given(service.addItems(any(), any())).willReturn(List.of());
        mockMvc.perform(post("/api/staff/products/4/items").with(as("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"size\":\"M\",\"color\":\"Đen\",\"quantity\":2}"))
                .andExpect(status().isCreated());
    }
}
