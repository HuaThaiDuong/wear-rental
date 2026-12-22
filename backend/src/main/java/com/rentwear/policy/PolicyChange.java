package com.rentwear.policy;

import java.time.Instant;

import com.rentwear.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Lịch sử sửa cài đặt (bảng policy_changes, V21). */
@Entity
@Table(name = "policy_changes")
@Getter
@Setter
public class PolicyChange {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // rental_policies.code
    @Column(nullable = false, length = 50)
    private String code;

    @Column(name = "old_value", nullable = false)
    private Long oldValue;

    @Column(name = "new_value", nullable = false)
    private Long newValue;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by")
    private User changedBy;

    // Service gán Instant.now(clock) khi thêm
    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;
}
