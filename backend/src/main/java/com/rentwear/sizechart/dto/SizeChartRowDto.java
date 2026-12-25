package com.rentwear.sizechart.dto;

import java.util.StringJoiner;
import java.util.stream.Stream;

import com.rentwear.product.ProductSize;
import com.rentwear.sizechart.SizeChartRow;

/** Một size và 5 số đo, dạng "84" hoặc "84–87"; null: danh mục không dùng số đo này. */
public record SizeChartRowDto(ProductSize size, String heightCm, String weightKg, String bustCm, String waistCm,
        String hipCm) {

    public SizeChartRowDto {
        heightCm = normalize(heightCm);
        weightKg = normalize(weightKg);
        bustCm = normalize(bustCm);
        waistCm = normalize(waistCm);
        hipCm = normalize(hipCm);
    }

    public static SizeChartRowDto from(SizeChartRow r) {
        return new SizeChartRowDto(r.getSize(), r.getHeightCm(), r.getWeightKg(), r.getBustCm(), r.getWaistCm(),
                r.getHipCm());
    }

    /** Các số đo có nhập. */
    public Stream<String> measures() {
        return Stream.of(heightCm, weightKg, bustCm, waistCm, hipCm).filter(m -> m != null);
    }

    /** "cao 155–160, ngực 84–87" cho nhật ký thao tác. */
    public String describe() {
        StringJoiner s = new StringJoiner(", ");
        String[] labels = {"cao", "nặng", "ngực", "eo", "mông"};
        String[] values = {heightCm, weightKg, bustCm, waistCm, hipCm};
        for (int i = 0; i < labels.length; i++) {
            if (values[i] != null) {
                s.add(labels[i] + " " + values[i]);
            }
        }
        return s.toString();
    }

    // (?U): bỏ cả khoảng trắng không ngắt khi dán từ Word, Excel
    private static String normalize(String s) {
        String t = s == null ? "" : s.replaceAll("(?U)\\s", "").replace('-', '–');
        return t.isEmpty() ? null : t;
    }
}
