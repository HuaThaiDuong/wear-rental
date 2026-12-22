package com.rentwear.auth;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.rentwear.auth.dto.AuthResponse;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.User;
import com.rentwear.user.UserService;

@WebMvcTest(value = AuthController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class AuthControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private PasswordResetService passwordResetService;

    private ResultActions send(String path, String body) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions register(String fullName, String phone, String password) throws Exception {
        return send("/api/auth/register", """
                {"fullName": "%s", "email": "a@b.vn", "phone": "%s", "password": "%s"}
                """.formatted(fullName, phone, password));
    }

    @Test
    void register_returns201WithoutSecrets() throws Exception {
        given(authService.register(any()))
                .willReturn(new AuthResponse("jwt", "Bearer", 86400, UserService.toResponse(new User())));

        register("Minh Anh", "0912345678", "matkhau123")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("jwt"))
                .andExpect(jsonPath("$.expiresIn").value(86400))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.user.measurements").isMap())
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.user.status").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ngan1", "chicochu", "12345678", "mat khau 123", "mậtkhẩu123"})
    void register_weakPassword_returns400(String password) throws Exception {
        register("Minh Anh", "0912345678", password)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(containsString("password: Mật khẩu 8–64 ký tự")));
    }

    @Test
    void register_badNameAndPhone_returns400() throws Exception {
        register(" a ", "0212345678", "matkhau123")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("fullName: Họ tên từ 2 đến 100 ký tự")))
                .andExpect(jsonPath("$.message").value(containsString("phone: Số điện thoại không hợp lệ")));
        verifyNoInteractions(authService);
    }

    @Test
    void login_missingFields_returns400() throws Exception {
        send("/api/auth/login", "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("email: Email không hợp lệ")))
                .andExpect(jsonPath("$.message").value(containsString("password: Vui lòng nhập mật khẩu")));
    }

    @Test
    void forgotAndReset_return204WithoutBody() throws Exception {
        send("/api/auth/forgot-password", "{\"email\": \"a@b.vn\"}")
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        send("/api/auth/reset-password", "{\"token\": \"abc\", \"newPassword\": \"matkhaumoi456\"}")
                .andExpect(status().isNoContent()).andExpect(content().string(""));
    }
}
