package com.rentwear.user;

import java.time.Instant;

import org.hibernate.annotations.DynamicUpdate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

// DynamicUpdate: chỉ ghi cột thật sự đổi, để sửa hồ sơ không ghi đè status/token_version vừa bị admin đổi
// ở transaction khác
@Entity
@Table(name = "users")
@DynamicUpdate
@Getter
@Setter
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Luôn lưu chữ thường (DB có CHECK email = lower(email))
    @Column(nullable = false, length = 255, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(length = 20)
    private String phone;

    @Column(length = 255)
    private String address;

    // Khởi tạo sẵn: Hibernate chèn NULL nếu để trống, không dùng DEFAULT của DB
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.CUSTOMER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status = UserStatus.ACTIVE;

    @Column(name = "height_cm")
    private Integer heightCm;

    @Column(name = "weight_kg")
    private Integer weightKg;

    @Column(name = "bust_cm")
    private Integer bustCm;

    @Column(name = "waist_cm")
    private Integer waistCm;

    @Column(name = "hip_cm")
    private Integer hipCm;

    // Claim "ver" của JWT phải bằng số này; tăng lên là mọi token cũ hết hiệu lực. Chỉ đổi qua TokenVersionService.bump
    @Column(name = "token_version", nullable = false)
    private int tokenVersion = 0;

    // Đang dùng mật khẩu tạm do admin cấp
    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword = false;

    @Column(name = "locked_reason", length = 255)
    private String lockedReason;

    @Column(name = "locked_at")
    private Instant lockedAt;

    // Ghi chú nội bộ về khách, không trả ra API của khách
    @Column(name = "staff_note", length = 1000)
    private String staffNote;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    // DB tự điền lúc tạo; service gán Instant.now() khi sửa
    @Column(name = "updated_at", nullable = false, insertable = false)
    private Instant updatedAt;
}
