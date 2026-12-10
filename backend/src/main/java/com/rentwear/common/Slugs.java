package com.rentwear.common;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Sinh và kiểm tra slug: "Áo dài lụa xanh ngọc" → "ao-dai-lua-xanh-ngoc". */
public final class Slugs {

    private static final Pattern VALID = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final int MAX_LENGTH = 150;
    private static final String FALLBACK = "san-pham";

    private Slugs() {
    }

    public static String slugify(String input) {
        if (input == null) {
            return FALLBACK;
        }
        // NFD tách dấu ra khỏi chữ (á → a + ´), \p{M} là các dấu đó. "đ" không tách được nên đổi tay
        String s = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'd')
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (s.length() > MAX_LENGTH) {
            s = s.substring(0, MAX_LENGTH).replaceAll("-$", "");
        }
        return s.isEmpty() ? FALLBACK : s;
    }

    public static boolean isValid(String slug) {
        return slug != null && VALID.matcher(slug).matches();
    }
}
