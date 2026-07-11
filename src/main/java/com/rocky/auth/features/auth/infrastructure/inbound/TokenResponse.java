package com.rocky.auth.features.auth.infrastructure.inbound;

import com.rocky.auth.features.token.domain.model.TokenPair;

public record TokenResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        String identityId
) {
    public static TokenResponse from(TokenPair tokenPair) {
        return new TokenResponse(
                tokenPair.accessToken(),
                tokenPair.refreshToken(),
                tokenPair.tokenType(),
                tokenPair.expiresIn(),
                tokenPair.identityId()
        );
    }
}