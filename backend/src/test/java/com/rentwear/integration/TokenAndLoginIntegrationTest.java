package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.util.ReflectionTestUtils;

import tools.jackson.databind.JsonNode;

/**
 * Token giả, token đã thu hồi, dò mật khẩu, link đặt lại mật khẩu. Khác SecurityConfigTest và TokenVersionTest: ở đây tài
 * khoản đăng ký, đăng nhập, đổi mật khẩu qua API thật, và số phiên bản token nằm trong PostgreSQL.
 */
@RecordApplicationEvents
class TokenAndLoginIntegrationTest extends PostgresIntegrationTest {
    private static final String PASSWORD = "MatKhau123";
    private static final Base64.Encoder URL = Base64.getUrlEncoder().withoutPadding();

    @Autowired
    private JwtEncoder jwtEncoder;
    @Autowired
    private ApplicationEvents events;

    // ---------- 6. Token ----------

    @Test
    void forgedOrExpiredToken_401() throws Exception {
        Account admin = admin();
        get("/api/admin/ping", admin).expect(200);
        String[] real = admin.token().split("\\.");

        // Khách lấy token của mình, sửa role thành ADMIN rồi giữ nguyên chữ ký
        String[] mine = customer().token().split("\\.");
        String claims = new String(Base64.getUrlDecoder().decode(mine[1]), StandardCharsets.UTF_8);
        assertThat(claims).contains("\"CUSTOMER\"");
        assertUnauthorized(mine[0] + "." + encode(claims.replace("CUSTOMER", "ADMIN")) + "." + mine[2]);

        // alg none: thân token là của admin thật, chỉ thiếu chữ ký
        for (String alg : new String[] {"none", "None", "NONE"}) {
            String header = encode("{\"alg\":\"" + alg + "\",\"typ\":\"JWT\"}");
            assertUnauthorized(header + "." + real[1] + ".");
            assertUnauthorized(header + "." + real[1] + "." + real[2]);
        }
        assertUnauthorized(real[0] + "." + real[1] + ".");

        // Đúng định dạng nhưng ký bằng khóa khác
        Instant now = Instant.now();
        JwtEncoder otherKey = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(
                "khoa-cua-ke-tan-cong-0123456789abcdef".getBytes(StandardCharsets.UTF_8), "HmacSHA256")).build();
        assertUnauthorized(token(otherKey, admin, now, now.plusSeconds(3600)));

        // Khóa thật: còn hạn thì vào được, hết hạn thì không. Spring cho lệch đồng hồ 60 giây
        get("/api/admin/ping", with(admin, token(jwtEncoder, admin, now, now.plusSeconds(3600)))).expect(200);
        assertUnauthorized(token(jwtEncoder, admin, now.minusSeconds(3600), now.minusSeconds(61)));
    }

    private void assertUnauthorized(String token) throws Exception {
        Reply reply = get("/api/admin/ping", new Account(0L, "", "", token));
        assertThat(reply.status()).as(token).isEqualTo(401);
        assertThat(reply.code()).isEqualTo("UNAUTHORIZED");
    }

    private static String token(JwtEncoder encoder, Account as, Instant issuedAt, Instant expiresAt) {
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("rentwear").subject("" + as.id()).claim("role", "ADMIN")
                        .claim("ver", 0).issuedAt(issuedAt).expiresAt(expiresAt).build())).getTokenValue();
    }

    @Test
    void changePassword_oldTokenRevoked_newTokenWorks() throws Exception {
        User user = register();
        Account otherDevice = login(user, PASSWORD);

        JsonNode changed = call(HttpMethod.PUT, "/api/me/password", user.account(),
                Map.of("currentPassword", PASSWORD, "newPassword", "MatKhauMoi1")).expect(200).body();

        assertRevoked(user.account());
        assertRevoked(otherDevice);
        get("/api/me", with(otherDevice, changed.path("token").asString())).expect(200);
        tryLogin(user, PASSWORD).expect(401);
    }

    @Test
    void logoutEverywhere_everyTokenRevoked() throws Exception {
        User user = register();
        Account otherDevice = login(user, PASSWORD);

        post("/api/me/logout-all", user.account(), null).expect(204);

        assertRevoked(user.account());
        assertRevoked(otherDevice);
        login(user, PASSWORD);
    }

    @Test
    void lockedAccount_tokenRevokedAtOnce_cannotSignIn() throws Exception {
        User user = register();
        get("/api/me", user.account()).expect(200); // token vừa dùng nên đang nằm trong cache 10 giây

        post("/api/admin/accounts/" + user.account().id() + "/lock", admin(), Map.of("reason", "thử khóa"))
                .expect(200);

        assertRevoked(user.account());
        assertThat(tryLogin(user, PASSWORD).expect(403).code()).isEqualTo("ACCOUNT_LOCKED");
    }

    private void assertRevoked(Account account) throws Exception {
        assertThat(get("/api/me", account).expect(401).code()).isEqualTo("TOKEN_REVOKED");
        assertThat(get("/api/me/orders", account).expect(401).code()).isEqualTo("TOKEN_REVOKED");
    }

    // ---------- 7. Dò mật khẩu ----------

    /** Mỗi lần thử từ một IP khác: khóa theo email, đổi IP không thoát. */
    @Test
    void fiveWrongPasswords_thenCorrectOne_loginLocked_untilTimePasses() throws Exception {
        User user = register();
        User other = register();
        for (int i = 1; i <= 4; i++) {
            assertThat(tryLogin(user, "SaiMatKhau" + i).expect(401).code()).isEqualTo("INVALID_CREDENTIALS");
        }
        assertThat(tryLogin(user, "SaiMatKhau5").expect(429).code()).isEqualTo("LOGIN_LOCKED");

        Reply correct = tryLogin(user, PASSWORD).expect(429);
        assertThat(correct.code()).isEqualTo("LOGIN_LOCKED");
        assertThat(correct.body().path("retryAfterSeconds").asInt()).isBetween(1, 900);
        assertThat(correct.body().has("token")).isFalse();
        // Viết hoa email không phải là một tài khoản khác
        tryLogin(new User(user.account(), user.email().toUpperCase()), PASSWORD).expect(429);

        login(other, PASSWORD);
        clock.travel(Duration.ofMinutes(16));
        login(user, PASSWORD);
    }

    // ---------- 8. Đặt lại mật khẩu ----------

    @Test
    void resetLink_worksOnce_secondUseRejected() throws Exception {
        User user = register();
        postFromNewIp("/api/auth/forgot-password", Map.of("email", user.email())).expect(204);
        String link = resetToken();

        reset(link, "DatLaiLan1").expect(204);
        Reply second = reset(link, "KeTanCong2");

        assertThat(second.status()).isEqualTo(400);
        assertThat(second.code()).isEqualTo("INVALID_RESET_TOKEN");
        assertRevoked(user.account());
        tryLogin(user, "KeTanCong2").expect(401);
        tryLogin(user, PASSWORD).expect(401);
        login(user, "DatLaiLan1");
    }

    private Reply reset(String token, String newPassword) throws Exception {
        return postFromNewIp("/api/auth/reset-password", Map.of("token", token, "newPassword", newPassword));
    }

    /** Link chỉ có trong email (DB lưu bản băm), nên lấy từ sự kiện mà PasswordMailer gửi đi. */
    private String resetToken() {
        return events.stream(Object.class).filter(p -> p.getClass().getSimpleName().equals("PasswordMail"))
                .map(p -> (String) ReflectionTestUtils.getField(p, "token")).findFirst().orElseThrow();
    }

    // ---------- Tài khoản thật, có mật khẩu ----------

    private record User(Account account, String email) {
    }

    private User register() throws Exception {
        String email = "tk" + next() + "@rentwear.test";
        JsonNode session = postFromNewIp("/api/auth/register", Map.of("fullName", "Người Thử", "email", email,
                "phone", "0971234567", "password", PASSWORD)).expect(201).body();
        return new User(new Account(session.path("user").path("id").asLong(), "Người Thử", "0971234567",
                session.path("token").asString()), email);
    }

    private Reply tryLogin(User user, String password) throws Exception {
        return postFromNewIp("/api/auth/login", Map.of("email", user.email(), "password", password));
    }

    private Account login(User user, String password) throws Exception {
        Account session = with(user.account(), tryLogin(user, password).expect(200).body().path("token").asString());
        get("/api/me", session).expect(200);
        return session;
    }

    private static Account with(Account account, String token) {
        return new Account(account.id(), account.name(), account.phone(), token);
    }

    private static String encode(String json) {
        return URL.encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
