package com.rentwear.audit;

import static java.util.stream.Collectors.joining;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Phần detail của nhật ký sửa: "Giá: 500.000đ → 550.000đ; Tên: ...". Chỉ liệt kê field đổi, không đổi gì thì rỗng. */
public final class AuditChanges {
    // Mô tả dài tới 2000 ký tự, detail chỉ có 1000: không để một field chiếm hết chỗ của field khác
    private static final int MAX_VALUE = 100;

    private AuditChanges() {
    }

    /** Hai map cùng bộ khóa, khóa là tên field. Giá trị là List (ảnh, video) thì ghi số lượng. */
    public static String between(Map<String, ?> before, Map<String, ?> after) {
        return after.entrySet().stream()
                .filter(e -> !Objects.equals(e.getValue(), before.get(e.getKey())))
                .map(e -> {
                    String from = show(before.get(e.getKey()));
                    String to = show(e.getValue());
                    // Đổi thứ tự ảnh, sửa đoạn sau của mô tả: hai vế hiện ra giống nhau
                    return e.getKey() + ": " + (from.equals(to) ? "đã sửa" : from + " → " + to);
                })
                .collect(joining("; "));
    }

    private static String show(Object value) {
        if (value instanceof List<?> list) {
            return String.valueOf(list.size());
        }
        String s = value == null ? "trống" : value.toString();
        return s.length() <= MAX_VALUE ? s : AuditService.cut(s, MAX_VALUE) + "…";
    }
}
