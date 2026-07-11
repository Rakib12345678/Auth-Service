package com.rocky.auth.features.token.domain.model;

import lombok.Builder;

/**
 * Value object representing a pair of tokens returned after authentication.
 */
@Builder
public record TokenPair(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn
) {
    public TokenPair {
        if (accessToken == null || refreshToken == null) {
            throw new IllegalArgumentException("Both tokens are required");
        }
        if (tokenType == null || tokenType.isEmpty()) {
            tokenType = "Bearer";
        }
    }

    public static TokenPair of(String accessToken, String refreshToken, long expiresInSeconds) {
        return new TokenPair(accessToken, refreshToken, "Bearer", expiresInSeconds);
    }
}