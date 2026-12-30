package com.rentwear.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;
import com.rentwear.user.UserRepository.TokenState;
import com.rentwear.user.UserStatus;

import jakarta.persistence.EntityManager;

/** Token thật đi qua SecurityConfig, validator và TokenVersionService thật; chỉ DB và đồng hồ là giả. */
@WebMvcTest(value = PingController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import({SecurityConfig.class, TokenService.class, TokenVersionService.class})
class TokenVersionTest {
    // Mỗi test một user: TokenVersionService (và cache) sống qua các test
    private static long nextUserId = 100;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private TokenVersionService tokenVersions;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private EntityManager em;

    @MockitoBean
    private Clock clock;

    private final User user = new User();
    private Instant now = Instant.now();

    @BeforeEach
    void setUp() {
        user.setId(nextUserId++);
        user.setEmail("staff@rentwear.test");
        user.setRole(Role.STAFF);
        given(clock.instant()).willAnswer(inv -> now);
        dbHas(UserStatus.ACTIVE, 0);
    }

    private void dbHas(UserStatus status, int version) {
        given(userRepository.findTokenStateById(user.getId())).willReturn(Optional.of(new TokenState() {
            @Override
            public UserStatus getStatus() {
                return status;
            }

            @Override
            public int getTokenVersion() {
                return version;
            }
        }));
    }

    private String token(int version) {
        user.setTokenVersion(version);
        return tokenService.createToken(user);
    }

    private void assertOk(String token) throws Exception {
        mockMvc.perform(get("/api/staff/ping").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
    }

    private void assert401(String token, String code, String message) throws Exception {
        mockMvc.perform(get("/api/staff/ping").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value(message));
    }

    private void assertRevoked(String token) throws Exception {
        assert401(token, "TOKEN_REVOKED", "Phiên đăng nhập đã hết hiệu lực, vui lòng đăng nhập lại");
    }

    /** Như một transaction: chạy afterCommit khi xong. */
    private void bumpAndCommit() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            tokenVersions.bump(user.getId());
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private String rawToken(Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("rentwear").subject(String.valueOf(user.getId()))
                .claim("role", "STAFF").issuedAt(issuedAt).expiresAt(expiresAt).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    @Test
    void wrongVersion_revoked() throws Exception {
        dbHas(UserStatus.ACTIVE, 2);

        assertRevoked(token(1));
        assertOk(token(2));
    }

    @Test
    void tokenWithoutVer_countsAsZero() throws Exception {
        String old = rawToken(now, now.plusSeconds(3600));
        assertOk(old);

        dbHas(UserStatus.ACTIVE, 1);
        now = now.plusSeconds(10);
        assertRevoked(old);
    }

    @Test
    void lockedOrDeletedUser_revoked_evenIfTokenNotExpired() throws Exception {
        String token = token(0);
        dbHas(UserStatus.LOCKED, 0);
        assertRevoked(token);

        given(userRepository.findTokenStateById(user.getId())).willReturn(Optional.empty());
        now = now.plusSeconds(10);
        assertRevoked(token);
    }

    @Test
    void expiredToken_stillUnauthorized() throws Exception {
        String expired = rawToken(now.minusSeconds(7200), now.minusSeconds(3600));

        assert401(expired, "UNAUTHORIZED", "Phiên đăng nhập đã hết hạn hoặc không hợp lệ");
    }

    @Test
    void badSignature_stillUnauthorized_dbNotAsked() throws Exception {
        String token = token(0);
        int i = token.lastIndexOf('.') + 5; // sửa 1 ký tự trong chữ ký
        String tampered = token.substring(0, i) + (token.charAt(i) == 'A' ? 'B' : 'A') + token.substring(i + 1);

        assert401(tampered, "UNAUTHORIZED", "Phiên đăng nhập đã hết hạn hoặc không hợp lệ");
        verify(userRepository, never()).findTokenStateById(any());
    }

    @Test
    void cachedFor10Seconds() throws Exception {
        String token = token(0);
        assertOk(token);
        dbHas(UserStatus.LOCKED, 0);

        now = now.plusSeconds(9);
        assertOk(token);
        verify(userRepository, times(1)).findTokenStateById(user.getId());

        now = now.plusSeconds(1);
        assertRevoked(token);
    }

    @Test
    void bump_afterCommitClearsCache_oldTokenRevokedAtOnce_newTokenWorks() throws Exception {
        String old = token(0);
        assertOk(old);

        dbHas(UserStatus.ACTIVE, 1);
        bumpAndCommit();

        verify(userRepository).incrementTokenVersion(user.getId());
        assertRevoked(old);
        assertOk(token(1));
    }

    @Test
    void newTokenBeforeCacheCleared_rereadsDbInsteadOf401() throws Exception {
        assertOk(token(0));
        dbHas(UserStatus.ACTIVE, 1); // token_version đổi ở tiến trình khác hoặc cache nạp lại đúng lúc commit

        assertOk(token(1));
    }

    @Test
    void bump_cacheKeptUntilCommit() {
        assertThat(tokenVersions.isCurrent(user.getId(), 0)).isTrue();
        clearInvocations(userRepository);
        TransactionSynchronizationManager.initSynchronization();
        try {
            tokenVersions.bump(user.getId());
            assertThat(tokenVersions.isCurrent(user.getId(), 0)).isTrue();
            verify(userRepository, never()).findTokenStateById(any());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void bump_refreshesManagedUserAfterUpdate() {
        given(em.find(User.class, user.getId())).willReturn(user);

        bumpAndCommit();

        InOrder order = inOrder(userRepository, em);
        order.verify(userRepository).incrementTokenVersion(user.getId());
        order.verify(em).refresh(user);
    }
}
