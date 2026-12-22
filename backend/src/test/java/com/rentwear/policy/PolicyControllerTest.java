package com.rentwear.policy;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

@WebMvcTest(value = PolicyController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class PolicyControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private PolicyService policyService;

    @Test
    void getAll_withoutToken_returns200() throws Exception {
        given(policyService.getAll()).willReturn(List.of(new PolicyDto("LATE_FEE_PERCENT_PER_DAY",
                "Phí trả trễ mỗi ngày", 50L, "PERCENT", "Mỗi ngày trả trễ tính thêm...")));

        mockMvc.perform(get("/api/policies"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [{"code":"LATE_FEE_PERCENT_PER_DAY","name":"Phí trả trễ mỗi ngày","value":50,
                          "unit":"PERCENT","description":"Mỗi ngày trả trễ tính thêm..."}]
                        """, true));
    }
}
