package com.rentwear.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.rentwear.user.dto.ChangePasswordRequest;
import com.rentwear.user.dto.MeasurementsDto;
import com.rentwear.user.dto.UpdateProfileRequest;
import com.rentwear.user.dto.UserResponse;

class UserServiceTest {
    private final UserRepository userRepository = mock();
    private final PasswordEncoder passwordEncoder = mock();
    private final UserService service = new UserService(userRepository, passwordEncoder);
    private final User user = new User();

    @BeforeEach
    void setUp() {
        user.setId(3L);
        user.setPasswordHash("old");
        user.setAddress("Hà Nội");
        user.setHeightCm(160);
        given(userRepository.findById(3L)).willReturn(Optional.of(user));
        given(passwordEncoder.matches("hientai1", "old")).willReturn(true);
    }

    @Test
    void getMe_userDeleted_isUnauthorized() {
        assertThatThrownBy(() -> service.getMe(99L))
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED)
                .hasFieldOrPropertyWithValue("code", "UNAUTHORIZED");
    }

    @Test
    void updateProfile_missingFieldsBecomeNull() {
        UserResponse response = service.updateProfile(3L,
                new UpdateProfileRequest(" Minh Anh ", "0912345678", null, null));

        assertThat(response.fullName()).isEqualTo("Minh Anh");
        assertThat(response.address()).isNull();
        assertThat(response.measurements()).isEqualTo(new MeasurementsDto(null, null, null, null, null));
        assertThat(user.getUpdatedAt()).isNotNull();
    }

    @Test
    void changePassword_wrongCurrent_is400NotAuthError() {
        assertThatThrownBy(() -> service.changePassword(3L, new ChangePasswordRequest("sai", "matkhaumoi456")))
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasFieldOrPropertyWithValue("code", "WRONG_PASSWORD");
    }

    @Test
    void changePassword_sameAsCurrent_isSamePassword() {
        assertThatThrownBy(() -> service.changePassword(3L, new ChangePasswordRequest("hientai1", "hientai1")))
                .hasFieldOrPropertyWithValue("code", "SAME_PASSWORD");
    }

    @Test
    void changePassword_savesNewHash() {
        given(passwordEncoder.encode("matkhaumoi456")).willReturn("new");

        service.changePassword(3L, new ChangePasswordRequest("hientai1", "matkhaumoi456"));

        assertThat(user.getPasswordHash()).isEqualTo("new");
        assertThat(user.getUpdatedAt()).isNotNull();
    }
}
