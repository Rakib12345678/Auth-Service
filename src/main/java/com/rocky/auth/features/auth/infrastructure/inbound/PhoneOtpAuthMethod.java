package com.rocky.auth.features.auth.infrastructure.inbound;

import com.rocky.auth.features.auth.domain.exception.AuthenticationException;
import com.rocky.auth.features.auth.domain.model.Identity;
import com.rocky.auth.features.auth.domain.port.inbound.AuthenticationMethod;
import com.rocky.auth.features.auth.domain.port.inbound.AuthenticationRequest;
import com.rocky.auth.features.auth.domain.port.outbound.IdentityRepository;
import com.rocky.auth.features.otp.domain.model.OtpChallenge;
import com.rocky.auth.features.otp.domain.model.OtpHasher;
import com.rocky.auth.features.otp.infrastructure.outbound.OtpRedisRepository;
import com.rocky.auth.features.token.domain.model.RefreshToken;
import com.rocky.auth.features.token.domain.model.TokenPair;
import com.rocky.auth.features.token.domain.port.outbound.RefreshTokenRepository;
import com.rocky.auth.features.token.domain.service.JwtProvider;
import com.rocky.auth.shared.infrastructure.config.AuthProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Inbound adapter — Phone OTP authentication strategy.
 * Implements the Strategy Pattern via AuthenticationMethod inbound port.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PhoneOtpAuthMethod implements AuthenticationMethod {

    private static final String METHOD_NAME = "PHONE_OTP";

    private final IdentityRepository identityRepository;
    private final OtpRedisRepository otpRedisRepository;
    private final OtpHasher otpHasher;
    private final JwtProvider jwtProvider;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthProperties authProperties;

    @Override
    public String methodName() {
        return METHOD_NAME;
    }

    @Override
    public int priority() {
        return 10;
    }

    @Override
    public TokenPair authenticate(AuthenticationRequest request) throws AuthenticationException {
        String phoneNumber = request.getPhoneNumber();
        String otp = request.getOtp();

        if (phoneNumber == null || otp == null) {
            throw new AuthenticationException("Phone number and OTP are required", "MISSING_CREDENTIALS");
        }

        Identity identity = identityRepository.findByPhoneNumber(phoneNumber)
                .orElseThrow(() -> new AuthenticationException("No account found", "ACCOUNT_NOT_FOUND"));

        if (identity.isBlocked()) {
            throw new AuthenticationException("Account is blocked", "ACCOUNT_BLOCKED");
        }

        OtpChallenge challenge = otpRedisRepository.findByPhoneNumber(phoneNumber)
                .orElseThrow(() -> new AuthenticationException("No OTP challenge found", "OTP_NOT_FOUND"));

        if (challenge.isExpired()) {
            otpRedisRepository.delete(phoneNumber);
            throw new AuthenticationException("OTP expired", "OTP_EXPIRED");
        }

        int maxAttempts = authProperties.getOtp().getMaxVerificationAttempts();
        if (challenge.hasExceededAttempts(maxAttempts)) {
            otpRedisRepository.delete(phoneNumber);
            throw new AuthenticationException("OTP attempts exceeded", "OTP_ATTEMPTS_EXCEEDED");
        }

        if (!challenge.matches(otp, otpHasher)) {
            OtpChallenge updated = challenge.incrementAttempts();
            otpRedisRepository.update(updated);
            throw new AuthenticationException("Invalid OTP", "INVALID_OTP");
        }

        otpRedisRepository.delete(phoneNumber);

        if (!identity.isPhoneVerified()) {
            identity.markPhoneVerified();
        }
        identity.recordLogin(request.getIpAddress());
        identityRepository.save(identity);

        String accessToken = jwtProvider.generateAccessToken(identity.getId(), identity.getPhoneNumber());
        String refreshTokenRaw = jwtProvider.generateRefreshToken();
        String refreshTokenHash = hashToken(refreshTokenRaw);

        RefreshToken rt = RefreshToken.builder()
                .identityId(identity.getId())
                .tokenHash(refreshTokenHash)
                .familyId(UUID.randomUUID())
                .deviceInfo(request.getDeviceInfo())
                .ipAddress(request.getIpAddress())
                .expiresAt(Instant.now().plusSeconds(jwtProvider.getRefreshTokenLifetimeSeconds()))
                .build();
        refreshTokenRepository.save(rt);

        return TokenPair.of(accessToken, refreshTokenRaw, jwtProvider.getAccessTokenLifetimeSeconds());
    }

    @Override
    public boolean supports(AuthenticationRequest request) {
        return METHOD_NAME.equals(request.getAuthMethod());
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}