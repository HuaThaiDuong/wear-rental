package com.rentwear.media.dto;

public record SignatureResponse(String uploadUrl, String apiKey, long timestamp, String folder,
        String allowedFormats, String signature) {
}
