package com.rocky.auth.features.otp.domain.model;

import lombok.Builder;
import lombok.Getter;

import java.io.Serializable;
import java.time.Instant;

/**
 * OTP challenge stored in Redis.
 * Contains the hashed OTP, attempt count, and expiry information.
 * Never stored in PostgreSQL.
 */
@Getter
@Builder
public class OtpChallenge implements Serializable {

    private final String phoneNumber;
    private final String hashedOtp;
    private final int attempts;
    private final Instant createdAt;
    private final Instant expiresAt;

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    public boolean hasExceededAttempts(int maxAttempts) {
        return attempts >= maxAttempts;
    }

    public OtpChallenge incrementAttempts() {
        return OtpChallenge.builder()
                .phoneNumber(this.phoneNumber)
                .hashedOtp(this.hashedOtp)
                .attempts(this.attempts + 1)
                .createdAt(this.createdAt)
                .expiresAt(this.expiresAt)
                .build();
    }

    public boolean matches(String rawOtp, OtpHasher hasher) {
        return hasher.matches(rawOtp, this.hashedOtp);
    }

    public long remainingSeconds() {
        return Math.max(0, expiresAt.getEpochSecond() - Instant.now().getEpochSecond());
    }
}