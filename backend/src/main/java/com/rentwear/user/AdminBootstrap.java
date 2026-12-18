package com.rentwear.user;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Tạo tài khoản ADMIN đầu tiên từ biến môi trường ADMIN_EMAIL / ADMIN_PASSWORD (DB prod không có V6).
 * Email đã có thì không đụng tới (không đổi mật khẩu, không đổi role). Không log mật khẩu.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {
    static final int MIN_PASSWORD = 8;
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;
    private final String fullName;

    public AdminBootstrap(UserRepository userRepository, PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap-admin.email:}") String email,
            @Value("${app.bootstrap-admin.password:}") String password,
            @Value("${app.bootstrap-admin.full-name:Quản trị RentWear}") String fullName) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT); // DB: CHECK email = lower(email)
        this.password = password == null ? "" : password;
        this.fullName = fullName;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isEmpty() || password.isEmpty()) {
            log.info("Bỏ qua tạo admin: chưa đặt ADMIN_EMAIL hoặc ADMIN_PASSWORD");
            return;
        }
        // Kiểm tra trước cả khi email đã có: cấu hình sai thì deploy fail rõ ràng
        if (password.length() < MIN_PASSWORD) {
            throw new IllegalStateException("ADMIN_PASSWORD phải có ít nhất " + MIN_PASSWORD + " ký tự");
        }
        if (userRepository.existsByEmail(email)) {
            log.info("Admin {} đã tồn tại, không thay đổi", email);
            return;
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setFullName(fullName);
        user.setRole(Role.ADMIN);
        user.setStatus(UserStatus.ACTIVE);
        userRepository.save(user);
        log.info("Đã tạo tài khoản ADMIN {}", email);
    }
}
