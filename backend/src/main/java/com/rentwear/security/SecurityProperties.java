package com.rentwear.security;

import java.time.Duration;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Các ngưỡng chống dò mật khẩu và gọi API quá nhanh (app.security.*, contract Iter4 3.12). */
@ConfigurationProperties("app.security")
public record SecurityProperties(String clientIpHeader, int loginMaxFailures, Duration loginLock,
        int resetEmailsPerHour, Map<String, Limit> rateLimits) {

    public record Limit(int max, Duration window) {
    }
}
