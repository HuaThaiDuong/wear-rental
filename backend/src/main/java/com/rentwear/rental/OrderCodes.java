package com.rentwear.rental;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Mã đơn = "RW" + id đệm 6 chữ số (contract 4). Không lưu cột riêng, tính từ id. */
public final class OrderCodes {

    // "RW000123", "rw123", "123"; tối đa 18 chữ số có nghĩa để không tràn Long
    private static final Pattern CODE = Pattern.compile("(?i)(?:RW)?0*(\\d{1,18})");

    private OrderCodes() {
    }

    public static String format(Long id) {
        return String.format(Locale.ROOT, "RW%06d", id);
    }

    public static Optional<Long> parse(String q) {
        if (q == null) {
            return Optional.empty();
        }
        Matcher m = CODE.matcher(q.trim());
        return m.matches() ? Optional.of(Long.parseLong(m.group(1))).filter(id -> id > 0) : Optional.empty();
    }
}
