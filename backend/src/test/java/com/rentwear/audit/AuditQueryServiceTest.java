package com.rentwear.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.audit.dto.AuditLogRow;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.User;

// Bộ lọc chạy bằng SQL của Postgres: kiểm ở state/h13/skills/check.sh
@WebMvcTest(value = AdminAuditController.class,
        properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class AuditQueryServiceTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private AuditQueryService mockService;

    private final AuditLogRepository repository = mock();
    private final AuditQueryService service = new AuditQueryService(repository);

    private void assertBadRequest(String q, LocalDate from, LocalDate to, int page, int limit) {
        assertThatThrownBy(() -> service.list(null, q, from, to, page, limit))
                .hasFieldOrPropertyWithValue("code", "BAD_REQUEST");
    }

    @Test
    void list_newestFirst_nameFromAccount_nullWithoutActor() {
        User admin = new User();
        admin.setFullName("Hứa Thái Dương");
        AuditLog byAdmin = new AuditLog();
        byAdmin.setActor(admin);
        byAdmin.setAction(AuditAction.ACCOUNT_LOCKED);
        byAdmin.setCreatedAt(Instant.parse("2026-12-23T08:00:00Z"));
        given(repository.findAll(any(Specification.class), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(byAdmin, new AuditLog())));

        var page = service.list(null, " ", null, null, 2, 30);

        assertThat(page.items()).extracting(AuditLogRow::actorName).containsExactly("Hứa Thái Dương", null);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.captor();
        verify(repository).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getOffset()).isEqualTo(30);
        assertThat(pageable.getValue().getSort()).hasToString("createdAt: DESC,id: DESC");
    }

    @Test
    void badParams_areBadRequest() {
        LocalDate day = LocalDate.parse("2026-12-23");
        assertBadRequest(null, null, null, 0, 30);
        assertBadRequest(null, null, null, 1, 101);
        assertBadRequest(null, day, day.minusDays(1), 1, 30);
        assertBadRequest("a".repeat(101), null, null, 1, 30);
        verifyNoInteractions(repository);
    }

    private static JwtRequestPostProcessor as(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void onlyAdmin_actionsSeparatedByComma() throws Exception {
        mockMvc.perform(get("/api/admin/audit-logs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/audit-logs").with(as("STAFF"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/audit-logs?action=KHONG_CO").with(as("ADMIN")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mockMvc.perform(get("/api/admin/audit-logs?action=ACCOUNT_LOCKED,LOGIN_LOCKED&q=an&from=2026-12-01&to=2026-12-31")
                .with(as("ADMIN"))).andExpect(status().isOk());
        verify(mockService).list(List.of(AuditAction.ACCOUNT_LOCKED, AuditAction.LOGIN_LOCKED), "an",
                LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"), 1, 30);
        verifyNoMoreInteractions(mockService);
    }

    // ---------- AuditChanges ----------

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            m.put((String) pairs[i], pairs[i + 1]);
        }
        return m;
    }

    @Test
    void changes_onlyChangedFields_nullIsTrong_listIsCount() {
        assertThat(AuditChanges.between(map("Giá", "1đ", "Tên", "A", "Ảnh", List.of("a")),
                map("Giá", "1đ", "Tên", null, "Ảnh", List.of("a", "b")))).isEqualTo("Tên: A → trống; Ảnh: 1 → 2");
        assertThat(AuditChanges.between(map("Mô tả", null), map("Mô tả", null))).isEmpty();
    }

    @Test
    void changes_thatLookTheSame_areStillReported_longTextIsCut() {
        String prefix = "a".repeat(100);
        assertThat(AuditChanges.between(map("Mô tả", prefix + "b", "Ảnh", Arrays.asList("a", "b")),
                map("Mô tả", prefix + "c", "Ảnh", Arrays.asList("b", "a")))).isEqualTo("Mô tả: đã sửa; Ảnh: đã sửa");
        assertThat(AuditChanges.between(map("Mô tả", "x"), map("Mô tả", prefix + "b")))
                .isEqualTo("Mô tả: x → " + prefix + "…");
    }
}
