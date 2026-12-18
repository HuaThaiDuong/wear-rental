package com.rentwear.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * DB lưu ảnh của chính server dạng tương đối "/images/...", API trả link đầy đủ.
 * Domain lấy từ app.public-base-url (biến PUBLIC_BASE_URL), không lấy từ request.
 */
@Component
public class MediaUrls {
    private final String base;

    public MediaUrls(@Value("${app.public-base-url}") String baseUrl) {
        this.base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /** Đọc từ DB ra API: "/images/a.webp" → "https://api.../images/a.webp"; link ngoài giữ nguyên. */
    public String toPublic(String url) {
        return url != null && url.startsWith("/") ? base + url : url;
    }

    /** Từ request vào DB: link của chính server → "/images/..."; link ngoài giữ nguyên. */
    public String toStored(String url) {
        return url != null && url.startsWith(base + "/") ? url.substring(base.length()) : url;
    }
}
