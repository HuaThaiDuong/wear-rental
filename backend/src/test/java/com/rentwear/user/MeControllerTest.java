package com.rentwear.user;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.rentwear.auth.dto.AuthResponse;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.dto.ChangePasswordRequest;

@WebMvcTest(value = MeController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class MeControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private UserService userService;

    private static RequestPostProcessor loggedIn() {
        return jwt().jwt(token -> token.subject("3"));
    }

    @Test
    void getMe_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void getMe_usesIdFromToken() throws Exception {
        User user = new User();
        user.setId(3L);
        given(userService.getMe(3L)).willReturn(UserService.toResponse(user));

        mockMvc.perform(get("/api/me").with(loggedIn()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3));
    }

    @Test
    void updateProfile_measurementOutOfRange_returns400() throws Exception {
        mockMvc.perform(put("/api/me").with(loggedIn()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName": "Minh Anh", "phone": "0912345678", "measurements": {"heightCm": 16}}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(containsString("Chiều cao từ 100 đến 220 cm")));
    }

    @Test
    void changePassword_returnsNewToken() throws Exception {
        given(userService.changePassword(3L, new ChangePasswordRequest("Customer@123", "matkhaumoi456")))
                .willReturn(new AuthResponse("jwt-moi", "Bearer", 86400, UserService.toResponse(new User())));

        mockMvc.perform(put("/api/me/password").with(loggedIn()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"currentPassword": "Customer@123", "newPassword": "matkhaumoi456"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-moi"))
                .andExpect(jsonPath("$.user.mustChangePassword").value(false));
    }

    @Test
    void logoutAll_returns204() throws Exception {
        mockMvc.perform(post("/api/me/logout-all").with(loggedIn())).andExpect(status().isNoContent());
        verify(userService).logoutAll(3L);

        mockMvc.perform(post("/api/me/logout-all")).andExpect(status().isUnauthorized());
    }
}
