package com.rentwear.policy.admin.dto;

import java.time.Instant;

public record PolicyChangeDto(String code, String name, Long oldValue, Long newValue, String changedByName,
        Instant changedAt) {
}
