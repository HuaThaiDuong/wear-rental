package com.rentwear.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;

import com.rentwear.user.Role;
import com.rentwear.user.User;

@WebMvcTest(value = PingController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import({SecurityConfig.class, TokenService.class})
class SecurityConfigTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenService tokenService;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @BeforeEach
    void tokenIsCurrent() {
        given(tokenVersionService.isCurrent(3L, 0)).willReturn(true);
    }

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

    // Chưa có controller giỏ/đơn trong test này: qua được tầng bảo mật thì ra 404, không phải 401/403
    private static ResultMatcher passedSecurity() {
        return result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403);
    }

    @Test
    void customer_passesCartAndOrdersRules() throws Exception {
        String token = tokenFor(Role.CUSTOMER);
        for (String path : new String[] {"/api/me/cart", "/api/me/cart/7", "/api/me/orders", "/api/me/orders/1"}) {
            call(path, token).andExpect(passedSecurity());
        }
    }

    @Test
    void staffAndAdmin_cartAndOrders_return403() throws Exception {
        for (Role role : new Role[] {Role.STAFF, Role.ADMIN}) {
            String token = tokenFor(role);
            for (String path : new String[] {"/api/me/cart", "/api/me/orders/1"}) {
                call(path, token)
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
            }
        }
    }

    @Test
    void chat_customerAndStoreHaveSeparatePaths() throws Exception {
        call("/api/me/chat", tokenFor(Role.CUSTOMER)).andExpect(passedSecurity());
        call("/api/me/chat/unread-count", tokenFor(Role.CUSTOMER)).andExpect(passedSecurity());
        call("/api/staff/chats", tokenFor(Role.CUSTOMER)).andExpect(status().isForbidden());
        for (Role role : new Role[] {Role.STAFF, Role.ADMIN}) {
            call("/api/me/chat", tokenFor(role)).andExpect(status().isForbidden());
            call("/api/staff/chats", tokenFor(role)).andExpect(passedSecurity());
        }
        mockMvc.perform(get("/api/me/chat")).andExpect(status().isUnauthorized());
    }

    @Test
    void staff_canStillReachOwnProfileRules() throws Exception {
        // Luật giỏ/đơn đứng trước /api/me/** nhưng không chặn /api/me/password của nhân viên
        call("/api/me/password", tokenFor(Role.STAFF)).andExpect(passedSecurity());
    }

    @Test
    void vnpayIpnAndReturn_withoutToken_notRejected() throws Exception {
        mockMvc.perform(get("/api/payments/vnpay/ipn?vnp_TxnRef=1")).andExpect(passedSecurity());
        mockMvc.perform(get("/api/payments/vnpay/return?vnp_TxnRef=1")).andExpect(passedSecurity());
    }

    @Test
    void oldPayosWebhook_withoutToken_401() throws Exception {
        mockMvc.perform(post("/api/payments/payos/webhook").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customer_passesPaymentRules_staff403() throws Exception {
        mockMvc.perform(post("/api/me/orders/1/payment").header("Authorization", "Bearer " + tokenFor(Role.CUSTOMER)))
                .andExpect(passedSecurity());
        mockMvc.perform(post("/api/me/orders/1/payment").header("Authorization", "Bearer " + tokenFor(Role.STAFF)))
                .andExpect(status().isForbidden());
    }
}
