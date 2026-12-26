package com.rentwear.mail;

import java.util.Locale;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Cấu hình gửi email qua Brevo (app.mail.*). Máy dev lấy từ secrets.local.properties, Render từ biến môi trường. */
@Component
public class MailProperties {
    /** Tên miền thử nghiệm (tài khoản mẫu dùng): gửi sẽ bị trả lại và làm giảm uy tín người gửi. */
    private static final Set<String> TEST_DOMAINS = Set.of("test", "example", "invalid", "localhost");

    private final String apiKey;
    private final String from;
    private final String fromName;
    private final String baseUrl;

    public MailProperties(
            @Value("${app.mail.api-key}") String apiKey,
            @Value("${app.mail.from}") String from,
            @Value("${app.mail.from-name}") String fromName,
            @Value("${app.mail.base-url}") String baseUrl) {
        // Dán khóa vào Render dễ dính dấu xuống dòng, header HTTP không nhận
        this.apiKey = apiKey.trim();
        this.from = from.trim();
        this.fromName = fromName;
        this.baseUrl = baseUrl;
    }

    /** Thiếu khóa hoặc địa chỉ gửi → app vẫn chạy, chỉ không gửi email. */
    public boolean isConfigured() {
        return !apiKey.isBlank() && !from.isBlank();
    }

    /** Đã cấu hình và địa chỉ không thuộc tên miền thử nghiệm. */
    public boolean canSendTo(String email) {
        if (!isConfigured() || email == null || email.isBlank()) {
            return false;
        }
        String domain = email.trim().toLowerCase(Locale.ROOT).substring(email.trim().lastIndexOf('@') + 1);
        return !TEST_DOMAINS.contains(domain.substring(domain.lastIndexOf('.') + 1));
    }

    String apiKey() {
        return apiKey;
    }

    String from() {
        return from;
    }

    String fromName() {
        return fromName;
    }

    String baseUrl() {
        return baseUrl;
    }
}
