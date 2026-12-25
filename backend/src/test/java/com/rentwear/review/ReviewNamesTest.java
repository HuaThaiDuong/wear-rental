package com.rentwear.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReviewNamesTest {

    @ParameterizedTest
    @CsvSource({"Nguyễn Minh Anh,N. M. Anh", "Đặng Ánh,Đ. Ánh", "Ấu ông Ý,Ấ. Ô. Ý", "Linh,Linh",
            "'  Lê   Văn  Tám ',L. V. Tám", "đỗ hải nam,Đ. H. nam"})
    void keepsLastWord_initialsForTheRest(String name, String masked) {
        assertThat(ReviewNames.mask(name)).isEqualTo(masked);
        // Dấu gõ rời (NFD) cho cùng kết quả
        assertThat(ReviewNames.mask(Normalizer.normalize(name, Normalizer.Form.NFD))).isEqualTo(masked);
    }
}
