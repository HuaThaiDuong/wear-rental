package com.rentwear.rental.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.rentwear.rental.ops.dto.WalkInRequest;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

@WebMvcTest(value = WalkInController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class WalkInControllerTest {
    private static final String BODY = """
            {"customer":{"name":" Nguyễn Văn B ","phone":"0987.654 321","email":" "},
             "startDate":"2026-12-22","endDate":"2026-12-24",
             "items":[{"productId":4,"size":"M","color":" Đen ","quantity":1,"itemIds":[]}],
             "payment":{"method":"CASH"}}""";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private WalkInService service;

    private static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject("2")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private ResultActions send(String role, String body) throws Exception {
        return mockMvc.perform(post("/api/staff/walk-in-orders").with(as(role))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void create_201_normalized_optionalFieldsMissing() throws Exception {
        send("STAFF", BODY).andExpect(status().isCreated());

        ArgumentCaptor<WalkInRequest> sent = ArgumentCaptor.forClass(WalkInRequest.class);
        verify(service).create(eq(2L), sent.capture());
        WalkInRequest r = sent.getValue();
        assertThat(r.customer()).isEqualTo(new WalkInRequest.Customer(null, "Nguyễn Văn B", "0987654321", null));
        assertThat(r.items().getFirst()).isEqualTo(new WalkInRequest.Line(4L, "M", "Đen", 1, null));
        assertThat(r.pickupNow()).isFalse();
        assertThat(r.identityChecked()).isFalse();
    }

    @Test
    void create_badFields_400() throws Exception {
        Map<String, String> bad = Map.of(
                "\"0987.654 321\"", "\"0123456789\"",
                " Nguyễn Văn B ", " B ",
                "\"email\":\" \"", "\"email\":\"abc\"",
                "\"quantity\":1", "\"quantity\":6",
                "\"size\":\"M\"", "\"size\":\"XXS\"",
                "\"CASH\"", "\"VNPAY\"",
                "[{\"productId\":4,\"size\":\"M\",\"color\":\" Đen \",\"quantity\":1,\"itemIds\":[]}]", "[]",
                "{\"method\":\"CASH\"}", "null",
                "\"itemIds\":[]", "\"itemIds\":[null]");
        for (Map.Entry<String, String> e : bad.entrySet()) {
            assertThat(BODY).contains(e.getKey());
            send("STAFF", BODY.replace(e.getKey(), e.getValue())).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        send("STAFF", BODY.replace("\"CASH\"", "\"PAYOS\""))
                .andExpect(jsonPath("$.message").value(containsString("Hình thức thanh toán không hợp lệ")));
        verify(service, never()).create(any(), any());
    }

    @Test
    void customers_phoneOptional_customerRole403() throws Exception {
        mockMvc.perform(get("/api/staff/walk-in/customers").with(as("STAFF"))).andExpect(status().isOk());
        verify(service).customers("");
        mockMvc.perform(get("/api/staff/walk-in/customers?phone=0912").with(as("CUSTOMER")))
                .andExpect(status().isForbidden());
        send("CUSTOMER", BODY).andExpect(status().isForbidden());
    }
}
