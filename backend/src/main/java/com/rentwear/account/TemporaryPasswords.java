package com.rentwear.account;

import java.security.SecureRandom;

/** Mật khẩu tạm admin cấp (contract Iter3 3.9): 12 ký tự, có hoa, thường, số, không có 0 O 1 l I dễ đọc nhầm. */
final class TemporaryPasswords {
    static final int LENGTH = 12;
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String ALL = UPPER + LOWER + DIGITS;
    private static final SecureRandom RANDOM = new SecureRandom();

    private TemporaryPasswords() {
    }

    static String generate() {
        char[] c = new char[LENGTH];
        c[0] = pick(UPPER);
        c[1] = pick(LOWER);
        c[2] = pick(DIGITS);
        for (int i = 3; i < LENGTH; i++) {
            c[i] = pick(ALL);
        }
        // Xáo để ba ký tự bắt buộc không luôn nằm đầu
        for (int i = LENGTH - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            char t = c[i];
            c[i] = c[j];
            c[j] = t;
        }
        return new String(c);
    }

    private static char pick(String chars) {
        return chars.charAt(RANDOM.nextInt(chars.length()));
    }
}
