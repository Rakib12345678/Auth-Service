package com.rocky.auth.features.auth.domain.port.outbound;

import com.rocky.auth.features.auth.domain.model.Identity;

import java.util.Optional;
import java.util.UUID;

/**
 * Outbound port — domain defines what persistence it needs.
 * Infrastructure layer provides JPA implementation.
 */
public interface IdentityRepository {

    Optional<Identity> findById(UUID id);

    Optional<Identity> findByPhoneNumber(String phoneNumber);

    Identity save(Identity identity);
}