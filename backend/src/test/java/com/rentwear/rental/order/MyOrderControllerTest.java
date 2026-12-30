package com.rentwear.rental.order;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

@WebMvcTest(value = MyOrderController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class MyOrderControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private OrderService orderService;

    private static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject("3")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void customer_listsOrders200() throws Exception {
        given(orderService.list(3L, "CANCELLED,EXPIRED", 1, 10)).willReturn(new PageResponse<>(List.of(), 1, 10, 0, 0));
        mockMvc.perform(get("/api/me/orders?status=CANCELLED,EXPIRED").with(as("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.page").value(1));
    }

    @Test
    void staffAndAdmin_403() throws Exception {
        for (String role : List.of("STAFF", "ADMIN")) {
            mockMvc.perform(get("/api/me/orders").with(as(role))).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/me/orders/1/cancel").with(as(role))).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/me/orders/1/pay-on-pickup").with(as(role))).andExpect(status().isForbidden());
        }
    }

    @Test
    void noToken_401() throws Exception {
        mockMvc.perform(get("/api/me/orders/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void checkout_badPhoneAndEmptyItems_400ValidationError() throws Exception {
        mockMvc.perform(post("/api/me/orders").with(as("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cartItemIds":[],"customerName":"Nguyễn Văn A","customerPhone":"0123"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verify(orderService, never()).checkout(any(), anyString(), any());
    }

    @Test
    void payOnPickup_ok_tooManyIs409WithCode() throws Exception {
        mockMvc.perform(post("/api/me/orders/5/pay-on-pickup").with(as("CUSTOMER"))).andExpect(status().isOk());
        verify(orderService).payOnPickup(3L, 5L);

        given(orderService.payOnPickup(3L, 6L)).willThrow(
                new ApiException(HttpStatus.CONFLICT, "TOO_MANY_PAY_ON_PICKUP", "Bạn đang có 2 đơn chưa thanh toán"));
        mockMvc.perform(post("/api/me/orders/6/pay-on-pickup").with(as("CUSTOMER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TOO_MANY_PAY_ON_PICKUP"));
    }

    @Test
    void cancel_withoutBody_ok() throws Exception {
        mockMvc.perform(post("/api/me/orders/5/cancel").with(as("CUSTOMER"))).andExpect(status().isOk());
        verify(orderService).cancelMine(3L, 5L, null);
    }
}
