package com.rocky.auth.features.auth.domain.port.inbound;

import com.rocky.auth.features.auth.domain.exception.AuthenticationException;
import com.rocky.auth.features.token.domain.model.TokenPair;

/**
 * Inbound port — Strategy Pattern interface for extensible authentication methods.
 * Each authentication method (Phone OTP, Google, GitHub, Apple, Passkey, etc.)
 * implements this interface.
 * <p>
 * New authentication methods can be added without modifying existing code,
 * following the Open/Closed Principle.
 */
public interface AuthenticationMethod {

    String methodName();

    TokenPair authenticate(AuthenticationRequest request) throws AuthenticationException;

    default boolean supports(AuthenticationRequest request) {
        return methodName().equals(request.authMethod());
    }

    default int priority() {
        return 100;
    }
}