package com.rentwear.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Khóa VNPay (app.vnpay.*). Máy dev lấy từ secrets.local.properties, Render từ biến môi trường. */
@Component
public class VnPayProperties {
    private final String tmnCode;
    private final String hashSecret;
    private final String payUrl;

    public VnPayProperties(
            @Value("${app.vnpay.tmn-code}") String tmnCode,
            @Value("${app.vnpay.hash-secret}") String hashSecret,
            @Value("${app.vnpay.pay-url}") String payUrl) {
        this.tmnCode = tmnCode;
        this.hashSecret = hashSecret;
        this.payUrl = payUrl;
    }

    /** Thiếu mã website hoặc khóa bí mật → thanh toán online báo 503 PAYMENT_UNAVAILABLE. */
    public boolean isConfigured() {
        return !tmnCode.isBlank() && !hashSecret.isBlank();
    }

    public boolean isSandbox() {
        return payUrl.contains("sandbox");
    }

    public String tmnCode() {
        return tmnCode;
    }

    String hashSecret() {
        return hashSecret;
    }

    public String payUrl() {
        return payUrl;
    }
}
