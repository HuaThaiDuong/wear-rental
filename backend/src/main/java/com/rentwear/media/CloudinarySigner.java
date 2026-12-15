package com.rentwear.media;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.rentwear.common.ApiException;
import com.rentwear.media.dto.SignatureResponse;

/** Ký cho trình duyệt upload thẳng lên Cloudinary, file không đi qua server (contract iter2 10.1). */
@Component
public class CloudinarySigner {
    private final String cloudName;
    private final String apiKey;
    private final String apiSecret;
    private final String rootFolder;
    private final Clock clock;

    public CloudinarySigner(
            @Value("${app.cloudinary.cloud-name}") String cloudName,
            @Value("${app.cloudinary.api-key}") String apiKey,
            @Value("${app.cloudinary.api-secret}") String apiSecret,
            @Value("${app.cloudinary.folder}") String rootFolder,
            Clock clock) {
        this.cloudName = cloudName;
        this.apiKey = apiKey;
        this.apiSecret = apiSecret;
        this.rootFolder = rootFolder;
        this.clock = clock;
    }

    /** resourceType: image hoặc video. */
    public SignatureResponse sign(Long productId, String resourceType) {
        if (cloudName.isBlank() || apiKey.isBlank() || apiSecret.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "MEDIA_UNAVAILABLE",
                    "Chưa cấu hình nơi lưu ảnh, hãy dán link ảnh");
        }
        String formats = resourceType.equals("video") ? "mp4,webm,mov" : "jpg,jpeg,png,webp";
        String folder = rootFolder + "/products/" + productId;
        long timestamp = Instant.now(clock).getEpochSecond();
        // Cloudinary yêu cầu các tham số xếp theo chữ cái
        String signature = sha1Hex("allowed_formats=" + formats + "&folder=" + folder + "&timestamp=" + timestamp
                + apiSecret);
        return new SignatureResponse("https://api.cloudinary.com/v1_1/" + cloudName + "/" + resourceType + "/upload",
                apiKey, timestamp, folder, formats, signature);
    }

    private static String sha1Hex(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-1").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
