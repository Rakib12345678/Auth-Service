package com.rocky.auth.features.otp.domain.model;

import com.rocky.auth.shared.infrastructure.config.AuthProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * One-way OTP hasher using configurable algorithm (default SHA-256).
 * OTPs are never stored in plain text.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OtpHasher {

    private final AuthProperties authProperties;

    public String hash(String otp) {
        try {
            MessageDigest digest = MessageDigest.getInstance(
                    authProperties.getOtp().getHashAlgorithm());
            byte[] hash = digest.digest(otp.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            log.error("Hash algorithm not found", e);
            throw new IllegalStateException("OTP hashing failed", e);
        }
    }

    public boolean matches(String rawOtp, String hashedOtp) {
        return hash(rawOtp).equals(hashedOtp);
    }
}