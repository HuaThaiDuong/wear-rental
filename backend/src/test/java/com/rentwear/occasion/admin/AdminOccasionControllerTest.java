package com.rentwear.occasion.admin;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

@WebMvcTest(value = AdminOccasionController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class AdminOccasionControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private AdminOccasionService service;

    private static JwtRequestPostProcessor as(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void onlyAdmin() throws Exception {
        mockMvc.perform(get("/api/admin/occasions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/occasions").with(as("STAFF"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/occasions").with(as("ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(delete("/api/admin/occasions/9").with(as("ADMIN"))).andExpect(status().isNoContent());
    }

    @Test
    void invalidBody_is400ValidationError() throws Exception {
        mockMvc.perform(put("/api/admin/occasions/1").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"description\":\"" + "x".repeat(256) + "\",\"sortOrder\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
