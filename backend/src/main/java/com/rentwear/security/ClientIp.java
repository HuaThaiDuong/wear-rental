package com.rentwear.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;

/**
 * IP thật của khách. Prod đứng sau Cloudflare: đặt CLIENT_IP_HEADER = CF-Connecting-IP. Để trống (máy dev) thì dùng
 * remoteAddr. Không đọc X-Forwarded-For: khách tự thêm được.
 */
@Component
public class ClientIp {
    private final String header;

    public ClientIp(@Value("${app.security.client-ip-header:}") String header) {
        this.header = header.trim();
    }

    public String of(HttpServletRequest request) {
        String ip = header.isEmpty() ? null : request.getHeader(header);
        return ip == null || ip.isBlank() ? request.getRemoteAddr() : ip.trim();
    }
}
