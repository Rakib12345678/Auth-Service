package com.rocky.auth.shared.infrastructure.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Centralized configuration properties for the Auth Service.
 * Binds to the 'auth' prefix in application.yml.
 */
@Data
@Validated
@ConfigurationProperties(prefix = "auth")
public class AuthProperties {

    private final Jwt jwt = new Jwt();
    private final Otp otp = new Otp();

    @Data
    public static class Jwt {
        @NotBlank
        private String secretKey = "change-me-in-production-use-at-least-256-bits";
        @Min(1)
        private int accessTokenExpirationMinutes = 15;
        @Min(1)
        private int refreshTokenExpirationDays = 30;
        private String issuer = "auth-service";
    }

    @Data
    public static class Otp {
        @Min(4)
        private int length = 6;
        @Min(1)
        private int ttlMinutes = 5;
        @Min(10)
        private int resendIntervalSeconds = 60;
        @Min(1)
        private int maxDailyRequests = 20;
        @Min(1)
        private int maxVerificationAttempts = 3;
        private String hashAlgorithm = "SHA-256";
    }
}