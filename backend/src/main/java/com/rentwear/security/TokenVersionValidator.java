package com.rentwear.security;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import lombok.RequiredArgsConstructor;

/** Từ chối token đã bị thu hồi hoặc của tài khoản không còn dùng được. Chạy sau khi chữ ký đã đúng. */
@RequiredArgsConstructor
class TokenVersionValidator implements OAuth2TokenValidator<Jwt> {
    static final String TOKEN_REVOKED = "token_revoked";

    private final TokenVersionService tokenVersions;

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        // Token cấp trước Iter3 không có "ver": coi như 0
        Number version = jwt.getClaim("ver");
        return tokenVersions.isCurrent(Long.valueOf(jwt.getSubject()), version == null ? 0 : version.intValue())
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error(TOKEN_REVOKED));
    }
}
