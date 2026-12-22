package com.rentwear.occasion;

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

@WebMvcTest(value = OccasionController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class OccasionControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private OccasionService occasionService;

    @Test
    void getAll_withoutToken_returns200() throws Exception {
        given(occasionService.getAll()).willReturn(List.of(
                new OccasionDto(3L, "Chụp ảnh & kỷ yếu", "chup-anh", "Chụp ngoại cảnh, kỷ yếu, tốt nghiệp")));

        mockMvc.perform(get("/api/occasions"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [{"id":3,"name":"Chụp ảnh & kỷ yếu","slug":"chup-anh","description":"Chụp ngoại cảnh, kỷ yếu, tốt nghiệp"}]
                        """, true));
    }
}
