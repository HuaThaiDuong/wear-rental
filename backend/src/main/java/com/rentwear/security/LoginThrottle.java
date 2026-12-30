package com.rentwear.security;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Số lần sai mật khẩu theo email (bảng login_throttles, V24), kể cả email không có tài khoản nên không lộ email
 * nào đã đăng ký.
 */
@Entity
@Table(name = "login_throttles")
@Getter
@Setter
public class LoginThrottle {
    @Id
    @Column(length = 255)
    private String email;

    @Column(nullable = false)
    private int failures;

    @Column(name = "window_started_at", nullable = false)
    private Instant windowStartedAt;

    // NULL: chưa bị khóa
    @Column(name = "locked_until")
    private Instant lockedUntil;
}
