package com.rentwear.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.rentwear.user.Role;
import com.rentwear.user.User;

@WebMvcTest(value = PingController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import({SecurityConfig.class, TokenService.class})
class SecurityConfigTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenService tokenService;

    private String tokenFor(Role role) {
        User user = new User();
        user.setId(3L);
        user.setEmail(role.name().toLowerCase() + "@rentwear.test");
        user.setRole(role);
        return tokenService.createToken(user);
    }

    private ResultActions call(String path, String token) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + token));
    }

    @Test
    void noToken_returns401Json() throws Exception {
        mockMvc.perform(get("/api/staff/ping"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Vui lòng đăng nhập"));
    }

    @Test
    void tamperedToken_returns401() throws Exception {
        String token = tokenFor(Role.ADMIN);
        int i = token.indexOf('.') + 5; // sửa 1 ký tự trong phần payload → sai chữ ký
        String tampered = token.substring(0, i) + (token.charAt(i) == 'A' ? 'B' : 'A') + token.substring(i + 1);

        call("/api/staff/ping", tampered)
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Phiên đăng nhập đã hết hạn hoặc không hợp lệ"));
    }

    @Test
    void customer_staffPing_returns403() throws Exception {
        call("/api/staff/ping", tokenFor(Role.CUSTOMER))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("Bạn không có quyền thực hiện thao tác này"));
    }

    @Test
    void staff_canStaffPing_notAdminPing() throws Exception {
        String token = tokenFor(Role.STAFF);
        call("/api/staff/ping", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"));
        call("/api/admin/ping", token)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void admin_canBothPings() throws Exception {
        String token = tokenFor(Role.ADMIN);
        call("/api/staff/ping", token).andExpect(status().isOk());
        call("/api/admin/ping", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"));
    }
}
