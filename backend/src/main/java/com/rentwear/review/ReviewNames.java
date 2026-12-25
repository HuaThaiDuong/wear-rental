package com.rentwear.review;

import java.text.Normalizer;
import java.util.Locale;

/** Rút gọn tên người viết đánh giá (contract Iter4 3.10): "Nguyễn Minh Anh" → "N. M. Anh". */
final class ReviewNames {

    private ReviewNames() {
    }

    static String mask(String fullName) {
        // NFC: "Ánh" gõ bằng bàn phím Mac có thể là chữ A cộng dấu rời, cắt chữ đầu sẽ mất dấu
        String[] words = Normalizer.normalize(fullName, Normalizer.Form.NFC).trim().split("(?U)\\s+");
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < words.length - 1; i++) {
            s.append(words[i].substring(0, words[i].offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT)).append(". ");
        }
        return s.append(words[words.length - 1]).toString();
    }
}
