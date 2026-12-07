package com.rentwear.security;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API tạm để thử phân quyền (STAFF/ADMIN). Xóa khi Iter3 có API staff/admin thật.
 */
@RestController
public class PingController {

    private static final Map<String, String> OK = Map.of("status", "OK");

    @GetMapping("/api/staff/ping")
    public Map<String, String> staffPing() {
        return OK;
    }

    @GetMapping("/api/admin/ping")
    public Map<String, String> adminPing() {
        return OK;
    }
}
