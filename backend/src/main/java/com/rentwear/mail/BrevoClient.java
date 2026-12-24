package com.rentwear.mail;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Gửi một email qua API HTTP của Brevo (Render Free chặn cổng SMTP). Không gọi khi đang mở transaction. */
@Component
public class BrevoClient {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);
    // Brevo trả 400 nếu tên dài hơn, trong khi tên khách tới 100 ký tự
    private static final int MAX_NAME = 70;

    private final MailProperties mail;
    private final RestClient http;

    public BrevoClient(MailProperties mail) {
        this.mail = mail;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1).connectTimeout(CONNECT_TIMEOUT).build());
        factory.setReadTimeout(READ_TIMEOUT);
        this.http = RestClient.builder().requestFactory(factory).baseUrl(mail.baseUrl()).build();
    }

    /**
     * Không gửi được thì ném RestClientException: HttpClientErrorException.BadRequest (400) là gửi lại cũng vô ích,
     * lỗi khác và lỗi mạng thì thử lại được.
     */
    public void send(String toEmail, String toName, String subject, String html) {
        ResponseEntity<Void> response = http.post().uri("/v3/smtp/email")
                .header("api-key", mail.apiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "sender", address(mail.from(), mail.fromName()),
                        "to", List.of(address(toEmail, toName)),
                        "subject", subject,
                        "htmlContent", html))
                .retrieve()
                .toBodilessEntity();
        // retrieve() chỉ ném lỗi với 4xx, 5xx; chuyển hướng (3xx) nghĩa là thư chưa được nhận
        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new IllegalStateException("Brevo trả HTTP " + response.getStatusCode().value());
        }
    }

    private static Map<String, String> address(String email, String name) {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("email", email);
        if (name != null && !name.isBlank()) {
            result.put("name", name.length() <= MAX_NAME ? name : name.substring(0, MAX_NAME));
        }
        return result;
    }
}
