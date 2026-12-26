package com.rentwear.rental.staff;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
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
import com.rentwear.rental.ops.PickupService;
import com.rentwear.rental.ops.ReturnService;
import com.rentwear.rental.ops.SwapService;
import com.rentwear.rental.ops.dto.PickupRequest;
import com.rentwear.rental.ops.dto.ReturnLineRequest;
import com.rentwear.rental.ops.dto.ReturnRequest;
import com.rentwear.rental.ops.dto.SettleNowRequest;
import com.rentwear.rental.staff.dto.ConfirmPaymentRequest;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

@WebMvcTest(value = StaffOrderController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class StaffOrderControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private StaffOrderService service;

    @MockitoBean
    private PickupService pickupService;

    @MockitoBean
    private SwapService swapService;

    @MockitoBean
    private ReturnService returnService;

    private static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject("2")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void staffAndAdmin_list200_withFilters() throws Exception {
        given(service.list("rw123", "PENDING_PAYMENT,CONFIRMED", LocalDate.parse("2026-12-15"),
                LocalDate.parse("2026-12-31"), "pickup", 1, 20)).willReturn(new PageResponse<>(List.of(), 1, 20, 0, 0));
        for (String role : List.of("STAFF", "ADMIN")) {
            mockMvc.perform(get("/api/staff/orders?q=rw123&status=PENDING_PAYMENT,CONFIRMED"
                            + "&from=2026-12-15&to=2026-12-31&sort=pickup").with(as(role)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items").isArray());
        }
    }

    @Test
    void customer_403() throws Exception {
        mockMvc.perform(get("/api/staff/orders").with(as("CUSTOMER"))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/staff/orders/1/cancel").with(as("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"abc\"}"))
                .andExpect(status().isForbidden());
    }

    private void send(String path, String body, int status, String message) throws Exception {
        var result = mockMvc.perform(post("/api/staff/orders/5" + path).with(as("STAFF"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().is(status));
        if (message != null) {
            result.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.message").value(containsString(message)));
        }
    }

    @Test
    void pickup_identityMustBeChecked() throws Exception {
        for (String body : List.of("{}", "{\"identityChecked\":false}")) {
            send("/pickup", body, 400, "Vui lòng kiểm tra giấy tờ của khách");
        }
        send("/pickup", "{\"identityChecked\":true,\"payment\":{\"method\":\"VNPAY\"}}", 400,
                "Hình thức thanh toán không hợp lệ");
        send("/pickup", "{\"identityChecked\":true,\"note\":\"" + "a".repeat(501) + "\"}", 400,
                "Ghi chú tối đa 500 ký tự");
        verify(pickupService, never()).pickup(any(), any(), any());

        send("/pickup", "{\"identityChecked\":true,\"payment\":{\"method\":\"CASH\"},\"note\":\" ok \"}", 200, null);
        verify(pickupService).pickup(5L, 2L,
                new PickupRequest(true, new ConfirmPaymentRequest("CASH", null, null), "ok"));
    }

    @Test
    void swap_bodyOptional() throws Exception {
        mockMvc.perform(get("/api/staff/orders/5/items/501/swap-options").with(as("STAFF"))).andExpect(status().isOk());
        verify(swapService).options(5L, 501L);
        mockMvc.perform(post("/api/staff/orders/5/items/501/swap").with(as("ADMIN"))).andExpect(status().isOk());
        verify(swapService).swap(5L, 501L, 2L, null);
        send("/items/501/swap", "{\"itemId\":14}", 200, null);
        verify(swapService).swap(5L, 501L, 2L, 14L);
    }

    @Test
    void return_validation_andBody() throws Exception {
        for (String path : List.of("/return", "/return/preview")) {
            send(path, "{\"items\":[]}", 400, "Chọn ít nhất 1 bộ để trả");
            send(path, "{\"items\":[{\"lineId\":501,\"condition\":\"OK\"}]}", 400, "Tình trạng không hợp lệ");
            send(path, "{\"items\":[{\"lineId\":501}]}", 400, "Tình trạng không hợp lệ");
            send(path, "{\"items\":[{\"lineId\":501,\"condition\":\"GOOD\"}],\"settleNow\":{\"method\":\"PAYOS\"}}",
                    400, "Hình thức thanh toán không hợp lệ");
        }
        String body = "{\"items\":[{\"lineId\":501,\"condition\":\"DAMAGED\",\"damageFee\":300000,\"note\":\"Rách\"}],"
                + "\"settleNow\":{\"method\":\"CASH\"}}";
        ReturnRequest req = new ReturnRequest(List.of(new ReturnLineRequest(501L, "DAMAGED", 300_000L, "Rách")), null,
                new SettleNowRequest("CASH", null));
        send("/return/preview", body, 200, null);
        verify(returnService).preview(5L, req);
        send("/return", body, 200, null);
        verify(returnService).returnItems(5L, 2L, req);
    }

    @Test
    void noToken_401() throws Exception {
        mockMvc.perform(get("/api/staff/orders/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void confirmPayment_staffIdFromToken() throws Exception {
        mockMvc.perform(post("/api/staff/orders/5/confirm-payment").with(as("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"BANK_TRANSFER\",\"reference\":\" FT1 \"}"))
                .andExpect(status().isOk());
        verify(service).confirmPayment(5L, 2L, new ConfirmPaymentRequest("BANK_TRANSFER", "FT1", null));
    }

    @Test
    void confirmPayment_payosMethod_400ValidationError() throws Exception {
        mockMvc.perform(post("/api/staff/orders/5/confirm-payment").with(as("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"PAYOS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(containsString("Hình thức thanh toán không hợp lệ")));
        verify(service, never()).confirmPayment(anyLong(), anyLong(), any());
    }

    @Test
    void cancel_shortReason_400() throws Exception {
        mockMvc.perform(post("/api/staff/orders/5/cancel").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"  ab \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Vui lòng ghi lý do hủy (3–255 ký tự)")));
        mockMvc.perform(post("/api/staff/orders/5/cancel").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\" Khách báo hủy \"}"))
                .andExpect(status().isOk());
        verify(service).cancel(5L, 2L, "Khách báo hủy");
    }
}
