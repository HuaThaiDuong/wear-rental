package com.rentwear.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.account.dto.CreateAccountRequest;
import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.common.ApiException;
import com.rentwear.security.LoginThrottleService;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserStatus;

import jakarta.persistence.EntityManager;

// Lọc q/role/status và khóa dòng chạy bằng SQL của Postgres: kiểm ở state/h6/skills/check.sh
@WebMvcTest(value = AccountController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class AccountServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-22T03:00:00Z");
    private static final long ME = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private AccountService mockService;

    private final AccountRepository repository = mock();
    private final TokenVersionService tokens = mock();
    private final PasswordEncoder encoder = mock();
    private final LoginThrottleService throttles = mock();
    private final AuditService audit = mock();
    private final EntityManager em = mock();
    private final AccountService service = new AccountService(repository, tokens, encoder, throttles, audit, em,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private User user(long id, Role role, UserStatus status) {
        User u = new User();
        u.setId(id);
        u.setEmail("user" + id + "@rentwear.test");
        u.setRole(role);
        u.setStatus(status);
        given(repository.findWithLockById(id)).willReturn(Optional.of(u));
        return u;
    }

    private void assertLogged(AuditAction action, long id, String email, String detail) {
        verify(audit).log(action, AuditTarget.ACCOUNT, id, email, detail);
        verifyNoMoreInteractions(audit);
    }

    private static void assertCode(Runnable call, String code) {
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class).extracting("code").isEqualTo(code);
    }

    @Test
    void lockOrChangeOwnAccount_isSelfActionForbidden_nothingLocked() {
        assertCode(() -> service.lock(ME, "Nghỉ việc", ME), "SELF_ACTION_FORBIDDEN");
        assertCode(() -> service.changeRole(ME, Role.STAFF, ME), "SELF_ACTION_FORBIDDEN");
        verifyNoInteractions(repository, tokens, audit);
    }

    @Test
    void lastActiveAdmin_cannotBeLockedOrDemoted() {
        User other = user(2, Role.ADMIN, UserStatus.ACTIVE);
        given(repository.lockAndCountActiveAdmins()).willReturn(1L);
        assertCode(() -> service.lock(2L, "Nghỉ việc", ME), "LAST_ADMIN");
        assertCode(() -> service.changeRole(2L, Role.STAFF, ME), "LAST_ADMIN");
        assertThat(other.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(other.getRole()).isEqualTo(Role.ADMIN);
        verify(tokens, never()).bump(anyLong());
        verifyNoInteractions(audit);
    }

    @Test
    void lockAdmin_whenAnotherAdminActive_locksAndRevokesTokens() {
        User other = user(2, Role.ADMIN, UserStatus.ACTIVE);
        given(repository.lockAndCountActiveAdmins()).willReturn(2L);
        var d = service.lock(2L, "Nghỉ việc", ME);
        assertThat(d.status()).isEqualTo(UserStatus.LOCKED);
        assertThat(d.lockedReason()).isEqualTo("Nghỉ việc");
        assertThat(d.lockedAt()).isEqualTo(NOW);
        assertThat(other.getUpdatedAt()).isEqualTo(NOW);
        verify(tokens).bump(2L);
        assertLogged(AuditAction.ACCOUNT_LOCKED, 2, "user2@rentwear.test", "Lý do: Nghỉ việc");
    }

    @Test
    void lockStaff_withOneAdmin_isAllowed_lockedAdminCanBeDemoted() {
        user(3, Role.STAFF, UserStatus.ACTIVE);
        user(4, Role.ADMIN, UserStatus.LOCKED);
        given(repository.lockAndCountActiveAdmins()).willReturn(1L);
        assertThat(service.lock(3L, "Nghỉ việc", ME).status()).isEqualTo(UserStatus.LOCKED);
        assertThat(service.changeRole(4L, Role.STAFF, ME).role()).isEqualTo(Role.STAFF);
        verify(tokens).bump(3L);
        verify(tokens).bump(4L);
    }

    @Test
    void changeRole_bumps_sameRoleOrAlreadyLocked_doesNothing() {
        user(3, Role.CUSTOMER, UserStatus.ACTIVE);
        User locked = user(5, Role.STAFF, UserStatus.LOCKED);
        locked.setLockedReason("Cũ");
        assertThat(service.changeRole(3L, Role.STAFF, ME).role()).isEqualTo(Role.STAFF);
        verify(tokens).bump(3L);
        service.changeRole(3L, Role.STAFF, ME);
        assertThat(service.lock(5L, "Lý do mới", ME).lockedReason()).isEqualTo("Cũ");
        verify(tokens).bump(anyLong());
        assertLogged(AuditAction.ACCOUNT_ROLE_CHANGED, 3, "user3@rentwear.test", "Vai trò: CUSTOMER → STAFF");
    }

    @Test
    void unlock_clearsReasonAndTime_noBump() {
        User u = user(5, Role.STAFF, UserStatus.LOCKED);
        u.setLockedReason("Nghỉ việc");
        u.setLockedAt(NOW);
        var d = service.unlock(5L);
        assertThat(d.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(d.lockedReason()).isNull();
        assertThat(d.lockedAt()).isNull();
        verifyNoInteractions(tokens);
        service.unlock(5L); // đang mở sẵn: không thêm dòng nhật ký
        assertLogged(AuditAction.ACCOUNT_UNLOCKED, 5, "user5@rentwear.test", null);
    }

    @Test
    void resetPassword_setsTemporaryHash_mustChange_andRevokes() {
        User u = user(3, Role.STAFF, UserStatus.ACTIVE);
        u.setEmail("staff@rentwear.test");
        given(encoder.encode(any())).willAnswer(a -> "hash:" + a.getArgument(0));
        String temp = service.resetPassword(3L).temporaryPassword();
        assertThat(temp).hasSize(12);
        assertThat(u.getPasswordHash()).isEqualTo("hash:" + temp);
        assertThat(u.isMustChangePassword()).isTrue();
        verify(tokens).bump(3L);
        verify(throttles).clear("staff@rentwear.test");
        assertLogged(AuditAction.ACCOUNT_PASSWORD_ISSUED, 3, "staff@rentwear.test", null);
    }

    @Test
    void create_withoutPassword_givesTemporary_withPassword_usesIt() {
        given(encoder.encode(any())).willAnswer(a -> "hash:" + a.getArgument(0));
        var temp = service.create(new CreateAccountRequest(" New@RentWear.Test ", " Nhân viên ", "", "STAFF", ""));
        assertThat(temp.temporaryPassword()).hasSize(12);
        assertThat(temp.account().email()).isEqualTo("new@rentwear.test");
        assertThat(temp.account().fullName()).isEqualTo("Nhân viên");
        assertThat(temp.account().phone()).isNull();
        assertThat(temp.account().mustChangePassword()).isTrue();

        var own = service.create(new CreateAccountRequest("a@rentwear.test", "Quản trị", null, "ADMIN", "Admin@456"));
        assertThat(own.temporaryPassword()).isNull();
        assertThat(own.account().role()).isEqualTo(Role.ADMIN);
        assertThat(own.account().mustChangePassword()).isFalse();
        verify(encoder).encode("Admin@456");
        verify(audit).log(AuditAction.ACCOUNT_CREATED, AuditTarget.ACCOUNT, null, "new@rentwear.test", "Vai trò: STAFF");
        verify(audit).log(AuditAction.ACCOUNT_CREATED, AuditTarget.ACCOUNT, null, "a@rentwear.test", "Vai trò: ADMIN");
    }

    @Test
    void create_existingEmail_is409() {
        given(repository.existsByEmail("staff@rentwear.test")).willReturn(true);
        assertCode(() -> service.create(new CreateAccountRequest("Staff@rentwear.test", "Ai đó", null, "STAFF", null)),
                "EMAIL_EXISTS");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void listParams_outOfRange_is400() {
        assertCode(() -> service.list(null, null, null, 0, 20), "BAD_REQUEST");
        assertCode(() -> service.list(null, null, null, 1, 101), "BAD_REQUEST");
    }

    // ---------- Controller ----------

    private static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject(String.valueOf(ME))).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void onlyAdmin() throws Exception {
        mockMvc.perform(get("/api/admin/accounts")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/accounts").with(as("STAFF"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/accounts?role=STAFF,ADMIN&status=ACTIVE&q=an").with(as("ADMIN")))
                .andExpect(status().isOk());
        verify(mockService).list("an", List.of(Role.STAFF, Role.ADMIN), UserStatus.ACTIVE, 1, 20);
    }

    @Test
    void validation_roleAndLockReason() throws Exception {
        mockMvc.perform(post("/api/admin/accounts").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"a@b.vn\",\"fullName\":\"Ai đó\",\"role\":\"CUSTOMER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("role: Vai trò không hợp lệ"));
        mockMvc.perform(patch("/api/admin/accounts/2/role").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"BOSS\"}"))
                .andExpect(jsonPath("$.message").value("role: Vai trò không hợp lệ"));
        mockMvc.perform(post("/api/admin/accounts/2/lock").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"  ab  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("reason: Vui lòng ghi lý do khóa (3–255 ký tự)"));
        mockMvc.perform(post("/api/admin/accounts/2/lock").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"  Nghỉ việc \"}"))
                .andExpect(status().isOk());
        verify(mockService).lock(2L, "Nghỉ việc", ME);
        mockMvc.perform(patch("/api/admin/accounts/2/role").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"CUSTOMER\"}"))
                .andExpect(status().isOk());
        verify(mockService).changeRole(eq(2L), eq(Role.CUSTOMER), eq(ME));
    }
}
