package com.rentwear.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MediaUrlsTest {
    private final MediaUrls urls = new MediaUrls("https://api.example.test/"); // "/" cuối bị bỏ

    @Test
    void toPublic_relativeGetsBase_othersUnchanged() {
        assertThat(urls.toPublic(null)).isNull();
        assertThat(urls.toPublic("/images/products/a.webp")).isEqualTo("https://api.example.test/images/products/a.webp");
        assertThat(urls.toPublic("https://cdn.test/a.jpg")).isEqualTo("https://cdn.test/a.jpg");
    }

    @Test
    void toStored_ownBaseCut_othersUnchanged() {
        assertThat(urls.toStored(null)).isNull();
        assertThat(urls.toStored("https://api.example.test/images/a.webp")).isEqualTo("/images/a.webp");
        assertThat(urls.toStored("https://api.example.test.evil.com/images/a.webp"))
                .isEqualTo("https://api.example.test.evil.com/images/a.webp");
        assertThat(urls.toStored("https://cdn.test/a.jpg")).isEqualTo("https://cdn.test/a.jpg");
    }

    @Test
    void roundTrip() {
        String full = "https://api.example.test/images/a.webp";
        assertThat(urls.toPublic(urls.toStored(full))).isEqualTo(full);
    }
}
