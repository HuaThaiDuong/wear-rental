package com.rentwear.auth.dto;

import com.rentwear.user.dto.UserResponse;

public record AuthResponse(String token, String tokenType, long expiresIn, UserResponse user) {
}
