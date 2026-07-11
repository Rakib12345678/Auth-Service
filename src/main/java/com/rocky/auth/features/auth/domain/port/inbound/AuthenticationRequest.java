package com.rocky.auth.features.auth.domain.port.inbound;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class AuthenticationRequest {

    private final String authMethod;
    private final String phoneNumber;
    private final String otp;
    private final String deviceInfo;
    private final String ipAddress;
    private final String userAgent;
}