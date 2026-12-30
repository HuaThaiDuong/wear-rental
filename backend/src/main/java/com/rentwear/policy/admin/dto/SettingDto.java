package com.rentwear.policy.admin.dto;

import java.time.Instant;

import com.rentwear.policy.RentalPolicy;

public record SettingDto(String code, String name, Long value, String unit, String description, Long minValue,
        Long maxValue, Instant updatedAt, String updatedByName, Integer sortOrder) {

    /** Gọi trong transaction: updatedBy là LAZY. */
    public static SettingDto from(RentalPolicy p) {
        return new SettingDto(p.getCode(), p.getName(), p.getValue(), p.getUnit(), p.getDescription(),
                p.getMinValue(), p.getMaxValue(), p.getUpdatedAt(),
                p.getUpdatedBy() == null ? null : p.getUpdatedBy().getFullName(), p.getSortOrder());
    }
}
