package com.rentwear.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SlugsTest {

    @Test
    void vietnameseWithAccents() {
        assertThat(Slugs.slugify("Áo dài lụa xanh ngọc")).isEqualTo("ao-dai-lua-xanh-ngoc");
        assertThat(Slugs.slugify("Vest nam 6 cúc dáng ôm")).isEqualTo("vest-nam-6-cuc-dang-om");
    }

    @Test
    void dStroke_becomesD() {
        assertThat(Slugs.slugify("Đầm đỏ ĐÍNH đá")).isEqualTo("dam-do-dinh-da");
    }

    @Test
    void specialCharacters_collapseToSingleDash_andTrimmed() {
        assertThat(Slugs.slugify("  --Vest & suit!! (2025)__  ")).isEqualTo("vest-suit-2025");
        assertThat(Slugs.slugify("Chụp ảnh & kỷ yếu")).isEqualTo("chup-anh-ky-yeu");
    }

    @Test
    void longInput_cutTo150_withoutTrailingDash() {
        String slug = Slugs.slugify("a".repeat(149) + " bcd");
        assertThat(slug).hasSize(149).isEqualTo("a".repeat(149));
        assertThat(Slugs.slugify("x".repeat(300))).hasSize(150);
        assertThat(Slugs.isValid(slug)).isTrue();
    }

    @Test
    void emptyOrOnlySpecial_fallsBack() {
        assertThat(Slugs.slugify("")).isEqualTo("san-pham");
        assertThat(Slugs.slugify("!!! ### ???")).isEqualTo("san-pham");
        assertThat(Slugs.slugify(null)).isEqualTo("san-pham");
    }

    @Test
    void isValid() {
        assertThat(Slugs.isValid("ao-dai-2")).isTrue();
        assertThat(Slugs.isValid("a")).isTrue();
        assertThat(Slugs.isValid("")).isFalse();
        assertThat(Slugs.isValid(null)).isFalse();
        assertThat(Slugs.isValid("-ao")).isFalse();
        assertThat(Slugs.isValid("ao-")).isFalse();
        assertThat(Slugs.isValid("ao--dai")).isFalse();
        assertThat(Slugs.isValid("Ao-dai")).isFalse();
        assertThat(Slugs.isValid("áo")).isFalse();
        assertThat(Slugs.isValid("ao dai")).isFalse();
    }
}
