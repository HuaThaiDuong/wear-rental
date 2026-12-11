package com.rentwear.policy;

public record PolicyDto(String code, String name, Long value, String unit, String description) {

    public static PolicyDto from(RentalPolicy p) {
        return new PolicyDto(p.getCode(), p.getName(), p.getValue(), p.getUnit(), p.getDescription());
    }
}
