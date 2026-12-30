package com.rentwear.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.rentwear.config.TimeConfig;
import com.rentwear.security.ClientIp;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

class AuditServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-24T03:00:00Z");

    private final AuditLogRepository repository = mock();
    private final UserRepository users = mock();
    private final AuditService service = new AuditService(repository, users, new ClientIp("CF-Connecting-IP"),
            Clock.fixed(NOW, TimeConfig.VIETNAM));
    private final User admin = new User();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    private void loggedIn() {
        given(users.getReferenceById(5L)).willReturn(admin);
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject("5")
                .claim("email", "admin@rentwear.test").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private void requestFrom(String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("CF-Connecting-IP", ip);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private AuditLog saved() {
        ArgumentCaptor<AuditLog> log = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(log.capture());
        return log.getValue();
    }

    @Test
    void log_actorFromToken_ipFromRequest() {
        loggedIn();
        requestFrom("113.22.4.10");

        service.log(AuditAction.ACCOUNT_LOCKED, AuditTarget.ACCOUNT, 12L, "staff2@rentwear.vn", "Lý do: Nghỉ việc");

        AuditLog a = saved();
        assertThat(a.getActor()).isSameAs(admin);
        assertThat(a.getActorEmail()).isEqualTo("admin@rentwear.test");
        assertThat(a.getAction()).isEqualTo(AuditAction.ACCOUNT_LOCKED);
        assertThat(a.getTargetType()).isEqualTo(AuditTarget.ACCOUNT);
        assertThat(a.getTargetId()).isEqualTo(12L);
        assertThat(a.getTargetLabel()).isEqualTo("staff2@rentwear.vn");
        assertThat(a.getDetail()).isEqualTo("Lý do: Nghỉ việc");
        assertThat(a.getIp()).isEqualTo("113.22.4.10");
        assertThat(a.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void logAs_noActor_noRequest_nullsKept() {
        service.logAs(null, null, AuditAction.LOGIN_LOCKED, AuditTarget.EMAIL, null, "la@example.com", null);

        AuditLog a = saved();
        assertThat(a.getActor()).isNull();
        assertThat(a.getActorEmail()).isNull();
        assertThat(a.getTargetId()).isNull();
        assertThat(a.getDetail()).isNull();
        assertThat(a.getIp()).isNull();
    }

    @Test
    void log_withoutLogin_actorIsNull() {
        service.log(AuditAction.PASSWORD_RESET, AuditTarget.ACCOUNT, 1L, "a", null);
        assertThat(saved().getActor()).isNull();
    }

    @Test
    void longTextCutToColumnSize_emojiNotSplit() {
        requestFrom("1".repeat(60));

        service.log(AuditAction.PRODUCT_UPDATED, AuditTarget.PRODUCT, 4L, "a".repeat(199) + "😀", "b".repeat(1001));

        AuditLog a = saved();
        assertThat(a.getTargetLabel()).isEqualTo("a".repeat(199));
        assertThat(a.getDetail()).hasSize(1000);
        assertThat(a.getIp()).hasSize(45);
    }

    /** Thao tác hỏng thì không có nhật ký: phải dùng chung transaction với người gọi. */
    @Test
    void joinsCallersTransaction() throws Exception {
        for (var m : AuditService.class.getMethods()) {
            if (m.getName().startsWith("log")) {
                assertThat(m.getAnnotation(Transactional.class).propagation()).isEqualTo(Propagation.REQUIRED);
            }
        }
    }
}
