package com.rentwear.job;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.job.dto.JobRunDto;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

@WebMvcTest(value = JobsController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class JobsControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private JobRunner jobRunner;

    private static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject("1")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void staff_403() throws Exception {
        mockMvc.perform(get("/api/admin/jobs").with(as("STAFF"))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/jobs/MARK_OVERDUE/run").with(as("STAFF"))).andExpect(status().isForbidden());
        verifyNoInteractions(jobRunner);
    }

    @Test
    void run_returnsOnlyContractFields() throws Exception {
        given(jobRunner.run("MARK_OVERDUE"))
                .willReturn(new JobRunDto(9L, JobTrigger.MANUAL, null, null, 2, JobRun.Status.OK, null));
        mockMvc.perform(post("/api/admin/jobs/MARK_OVERDUE/run").with(as("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"job":"MARK_OVERDUE","affected":2,"status":"OK","message":null}""",
                        JsonCompareMode.STRICT));
    }

    @Test
    void runs_limitDefault20_between1And100() throws Exception {
        given(jobRunner.runs("MARK_OVERDUE", 20)).willReturn(List.of());
        mockMvc.perform(get("/api/admin/jobs/MARK_OVERDUE/runs").with(as("ADMIN"))).andExpect(status().isOk());
        verify(jobRunner).runs("MARK_OVERDUE", 20);
        for (String limit : List.of("0", "101")) {
            mockMvc.perform(get("/api/admin/jobs/MARK_OVERDUE/runs?limit=" + limit).with(as("ADMIN")))
                    .andExpect(status().isBadRequest());
        }
    }
}
