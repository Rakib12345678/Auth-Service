package com.rocky.auth.features.auth.domain.exception;

import com.rocky.auth.shared.domain.exception.DomainException;

public class AuthenticationException extends DomainException {

    public AuthenticationException(String message) {
        super(message, "AUTH_FAILED");
    }

    public AuthenticationException(String message, String errorCode) {
        super(message, errorCode);
    }
}