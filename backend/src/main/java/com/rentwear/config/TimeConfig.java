package com.rentwear.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * "Hôm nay" luôn theo giờ Việt Nam, không theo giờ máy chủ (Render chạy UTC).
 * Mọi chỗ cần ngày/giờ hiện tại dùng LocalDate.now(clock), Instant.now(clock) để test cố định được.
 */
@Configuration
public class TimeConfig {

    public static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    @Bean
    public Clock clock() {
        return Clock.system(VIETNAM);
    }
}
