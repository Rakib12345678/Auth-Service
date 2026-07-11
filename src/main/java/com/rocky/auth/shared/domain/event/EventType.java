package com.rocky.auth.shared.domain.event;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Enum of all domain event types in the AuthService.
 * Used in EventModel.eventType for consumer routing.
 */
@Getter
@RequiredArgsConstructor
public enum EventType {

    OTP_SEND("auth.otp.requested", 1),
    OTP_VERIFIED("auth.otp.verified", 1),
    USER_REGISTERED("auth.user.registered", 1),
    LOGIN_SUCCESS("auth.login.success", 1),
    LOGIN_FAILED("auth.login.failed", 1),
    REFRESH_TOKEN_CREATED("auth.token.refresh.created", 1),
    LOGOUT("auth.logout", 1);

    private final String topic;
    private final int version;
}