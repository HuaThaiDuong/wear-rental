package com.rentwear.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new Demo())
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void missingRequiredParam_is400() throws Exception {
        mockMvc.perform(get("/demo"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void only429_hasRetryAfter() throws Exception {
        mockMvc.perform(get("/demo?kind=limit"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "705"))
                .andExpect(jsonPath("$.message").value("Chậm lại, thử lại sau 12 phút"))
                .andExpect(jsonPath("$.retryAfterSeconds").value(705));
        mockMvc.perform(get("/demo?kind=other"))
                .andExpect(status().isNotFound())
                .andExpect(header().doesNotExist("Retry-After"))
                .andExpect(jsonPath("$.retryAfterSeconds").doesNotExist());
    }

    @RestController
    static class Demo {
        @GetMapping("/demo")
        void demo(@RequestParam String kind) {
            throw kind.equals("limit") ? ApiException.tooManyRequests("X", "Chậm lại", 705) : ApiException.notFound("X");
        }
    }
}
