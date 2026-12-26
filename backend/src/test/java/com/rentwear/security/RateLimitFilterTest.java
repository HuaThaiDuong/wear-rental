package com.rentwear.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.rentwear.auth.AuthController;
import com.rentwear.auth.AuthService;
import com.rentwear.auth.PasswordResetService;

/** Bộ lọc giới hạn IP trong chuỗi bảo mật thật, và các header bảo mật. Mỗi test dùng một IP riêng. */
@WebMvcTest(value = AuthController.class, properties = {
        "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef",
        "app.security.client-ip-header=CF-Connecting-IP",
        "app.security.rate-limits.login.max=2"})
@Import(SecurityConfig.class)
class RateLimitFilterTest {
    private static final String ORIGIN = "http://localhost:5173";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private PasswordResetService passwordResetService;

    private ResultActions send(MockHttpServletRequestBuilder request, String ip) throws Exception {
        return mockMvc.perform(request.header("Origin", ORIGIN).header("CF-Connecting-IP", ip)
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\": \"a@b.vn\", \"password\": \"x\"}"));
    }

    private ResultActions login(String ip) throws Exception {
        return send(post("/api/auth/login"), ip);
    }

    @Test
    void overLimit_is429_withCorsHeader_andRetryAfter() throws Exception {
        login("1.1.1.1").andExpect(status().isOk());
        login("1.1.1.1").andExpect(status().isOk());

        login("1.1.1.1").andExpect(status().isTooManyRequests())
                .andExpect(header().string("Access-Control-Allow-Origin", ORIGIN))
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"))
                .andExpect(jsonPath("$.message").value("Bạn thao tác quá nhanh, thử lại sau 5 phút"))
                .andExpect(jsonPath("$.retryAfterSeconds").isNumber());
        login("1.1.1.2").andExpect(status().isOk());
        // API khác đếm riêng
        send(post("/api/auth/forgot-password"), "1.1.1.1").andExpect(status().isNoContent());
    }

    @Test
    void fakeForwardedFor_orEncodedPath_doesNotEscapeTheLimit() throws Exception {
        login("2.2.2.2");
        login("2.2.2.2");

        send(post("/api/auth/login").header("X-Forwarded-For", "9.9.9.9"), "2.2.2.2")
                .andExpect(status().isTooManyRequests());
        send(post(URI.create("/api/auth/%6Cogin")), "2.2.2.2").andExpect(status().isTooManyRequests());
    }

    @Test
    void preflight_isNeverCounted() throws Exception {
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(options("/api/auth/login").header("Origin", ORIGIN).header("CF-Connecting-IP", "3.3.3.3")
                    .header("Access-Control-Request-Method", "POST")).andExpect(status().isOk());
        }
        login("3.3.3.3").andExpect(status().isOk());
    }

    @Test
    void securityHeaders_onEveryApi_swaggerWithoutCsp() throws Exception {
        login("4.4.4.4")
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
                .andExpect(header().string("Strict-Transport-Security", containsString("max-age=31536000")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy", "camera=(), microphone=(), geolocation=()"));

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(header().doesNotExist("Content-Security-Policy"))
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }
}
