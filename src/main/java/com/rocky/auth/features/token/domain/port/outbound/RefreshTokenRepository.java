package com.rocky.auth.features.token.domain.port.outbound;

import com.rocky.auth.features.token.domain.model.RefreshToken;

import java.util.Optional;
import java.util.UUID;

/**
 * Outbound port — domain defines what refresh token persistence it needs.
 * Infrastructure layer provides JPA implementation.
 */
public interface RefreshTokenRepository {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    RefreshToken save(RefreshToken refreshToken);

    void revokeByFamilyId(UUID familyId);
}