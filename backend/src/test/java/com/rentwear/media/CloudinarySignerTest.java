package com.rentwear.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.rentwear.media.dto.SignatureResponse;

class CloudinarySignerTest {
    private static final Clock CLOCK = Clock.fixed(Instant.ofEpochSecond(1765699200), ZoneOffset.UTC);

    private static CloudinarySigner signer(String secret) {
        return new CloudinarySigner("demo", "123", secret, "rentwear-dev", CLOCK);
    }

    // Chữ ký mẫu tính bằng sha1sum
    @Test
    void sign_image() {
        assertThat(signer("abcd").sign(1L, "image")).isEqualTo(new SignatureResponse(
                "https://api.cloudinary.com/v1_1/demo/image/upload", "123", 1765699200L,
                "rentwear-dev/products/1", "jpg,jpeg,png,webp", "99aa9713ecdd551f7fc6e22840d771cb65cfdbae"));
    }

    @Test
    void sign_video() {
        SignatureResponse response = signer("abcd").sign(1L, "video");

        assertThat(response.uploadUrl()).endsWith("/demo/video/upload");
        assertThat(response.signature()).isEqualTo("c4c8e931bc789c7565cc1b4bd1715ca45322e1f7");
    }

    @Test
    void missingSecret_isMediaUnavailable() {
        assertThatThrownBy(() -> signer("").sign(1L, "image"))
                .hasFieldOrPropertyWithValue("status", HttpStatus.SERVICE_UNAVAILABLE)
                .hasFieldOrPropertyWithValue("code", "MEDIA_UNAVAILABLE");
    }
}
