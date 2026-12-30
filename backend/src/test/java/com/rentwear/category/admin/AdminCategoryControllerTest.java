package com.rentwear.category.admin;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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

import com.rentwear.category.admin.dto.AdminCategoryDto;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

@WebMvcTest(value = AdminCategoryController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class AdminCategoryControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private AdminCategoryService service;

    private static JwtRequestPostProcessor as(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void noToken_is401_customerAndStaff_are403() throws Exception {
        mockMvc.perform(get("/api/admin/categories")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/categories").with(as("CUSTOMER"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/categories").with(as("STAFF"))).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/categories/9").with(as("STAFF"))).andExpect(status().isForbidden());
    }

    @Test
    void admin_list200() throws Exception {
        given(service.list()).willReturn(List.of(
                new AdminCategoryDto(2L, "Vest & suit", "vest-suit", null, null, 2, 9)));
        mockMvc.perform(get("/api/admin/categories").with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slug").value("vest-suit"))
                .andExpect(jsonPath("$[0].productCount").value(9));
    }

    @Test
    void admin_create201_delete204() throws Exception {
        given(service.create(any())).willReturn(new AdminCategoryDto(9L, "Đồ đôi", "do-doi", null, null, 9, 0));
        mockMvc.perform(post("/api/admin/categories").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Đồ đôi\",\"slug\":\"\",\"iconUrl\":null,\"sortOrder\":9}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("do-doi"));

        mockMvc.perform(delete("/api/admin/categories/9").with(as("ADMIN")))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    void invalidBody_is400ValidationError() throws Exception {
        mockMvc.perform(post("/api/admin/categories").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\" A \",\"slug\":\"Do Doi\",\"iconUrl\":\"ftp://x\",\"sortOrder\":1000}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
