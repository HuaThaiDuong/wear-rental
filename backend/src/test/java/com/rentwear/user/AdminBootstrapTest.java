package com.rentwear.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminBootstrapTest {
    private final UserRepository userRepository = mock();
    private final PasswordEncoder passwordEncoder = mock();

    private AdminBootstrap bootstrap(String email, String password) {
        return new AdminBootstrap(userRepository, passwordEncoder, email, password, "Quản trị RentWear");
    }

    @Test
    void blankEmailOrPassword_skips() {
        bootstrap("", "Admin@12345").run(null);
        bootstrap("admin@rentwear.test", "").run(null);
        verify(userRepository, never()).existsByEmail(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void shortPassword_failsStartup() {
        assertThatThrownBy(() -> bootstrap("admin@rentwear.test", "12345").run(null))
                .isInstanceOf(IllegalStateException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void existingEmail_untouched() {
        given(userRepository.existsByEmail("admin@rentwear.test")).willReturn(true);
        bootstrap(" Admin@RentWear.test ", "Admin@12345").run(null);
        verify(userRepository, never()).save(any());
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void newEmail_createsActiveAdmin_withHashedPassword() {
        given(passwordEncoder.encode("Admin@12345")).willReturn("{hash}");
        bootstrap(" Admin@RentWear.test ", "Admin@12345").run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        User u = saved.getValue();
        assertThat(u.getEmail()).isEqualTo("admin@rentwear.test");
        assertThat(u.getPasswordHash()).isEqualTo("{hash}");
        assertThat(u.getRole()).isEqualTo(Role.ADMIN);
        assertThat(u.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(u.getFullName()).isEqualTo("Quản trị RentWear");
    }
}
