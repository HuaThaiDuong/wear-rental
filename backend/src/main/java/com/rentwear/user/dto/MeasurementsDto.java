package com.rentwear.user.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record MeasurementsDto(
        @Min(value = 100, message = "Chiều cao từ 100 đến 220 cm")
        @Max(value = 220, message = "Chiều cao từ 100 đến 220 cm")
        Integer heightCm,

        @Min(value = 30, message = "Cân nặng từ 30 đến 200 kg")
        @Max(value = 200, message = "Cân nặng từ 30 đến 200 kg")
        Integer weightKg,

        @Min(value = 50, message = "Vòng ngực từ 50 đến 160 cm")
        @Max(value = 160, message = "Vòng ngực từ 50 đến 160 cm")
        Integer bustCm,

        @Min(value = 40, message = "Vòng eo từ 40 đến 150 cm")
        @Max(value = 150, message = "Vòng eo từ 40 đến 150 cm")
        Integer waistCm,

        @Min(value = 50, message = "Vòng hông từ 50 đến 170 cm")
        @Max(value = 170, message = "Vòng hông từ 50 đến 170 cm")
        Integer hipCm) {
}
