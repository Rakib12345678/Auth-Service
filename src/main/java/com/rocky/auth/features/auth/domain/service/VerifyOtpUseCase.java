package com.rocky.auth.features.auth.domain.service;

import com.rocky.auth.features.auth.domain.exception.AuthenticationException;
import com.rocky.auth.features.auth.domain.model.Identity;
import com.rocky.auth.features.auth.domain.port.outbound.IdentityRepository;
import com.rocky.auth.features.otp.domain.model.OtpChallenge;
import com.rocky.auth.features.otp.domain.model.OtpHasher;
import com.rocky.auth.features.otp.domain.port.outbound.OtpRepository;
import com.rocky.auth.features.token.domain.model.RefreshToken;
import com.rocky.auth.features.token.domain.model.TokenPair;
import com.rocky.auth.features.token.domain.port.outbound.RefreshTokenRepository;
import com.rocky.auth.features.token.domain.service.JwtProvider;
import com.rocky.auth.shared.domain.valueobject.PhoneNumber;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class VerifyOtpUseCase {

    private final IdentityRepository identityRepository;
    private final OtpRepository otpRepository;
    private final OtpHasher otpHasher;
    private final JwtProvider jwtProvider;
    private final RefreshTokenRepository refreshTokenRepository;

    @Transactional
    public TokenPair verifyOtp(String phoneNumber, String rawOtp,
                                String deviceInfo, String ipAddress, String userAgent) {
        Identity identity = identityRepository.findByPhoneNumber(phoneNumber)
                .orElseThrow(() -> new AuthenticationException("ACCOUNT_NOT_FOUND"));

        if (identity.isBlocked()) {
            throw new AuthenticationException("ACCOUNT_BLOCKED");
        }

        OtpChallenge challenge = otpRepository.findByPhoneNumber(phoneNumber)
                .orElseThrow(() -> new AuthenticationException("OTP_NOT_FOUND"));

        if (challenge.isExpired()) {
            otpRepository.delete(phoneNumber);
            throw new AuthenticationException("OTP_EXPIRED");
        }

        if (challenge.isAttemptsExceeded()) {
            otpRepository.delete(phoneNumber);
            throw new AuthenticationException("OTP_ATTEMPTS_EXCEEDED");
        }

        if (!challenge.matches(rawOtp, otpHasher)) {
            challenge.incrementAttempts();
            otpRepository.save(challenge);
            throw new AuthenticationException("INVALID_OTP");
        }

        otpRepository.delete(phoneNumber);

        identity.markPhoneVerified();
        identity.recordLogin(ipAddress);
        identityRepository.save(identity);

        String accessToken = jwtProvider.generateAccessToken(identity.getId(), identity.getPhoneNumber());
        String refreshTokenRaw = jwtProvider.generateRefreshToken();
        String refreshTokenHash = jwtProvider.hashToken(refreshTokenRaw);

        RefreshToken rt = RefreshToken.builder()
                .identityId(identity.getId())
                .tokenHash(refreshTokenHash)
                .familyId(UUID.randomUUID())
                .deviceInfo(deviceInfo)
                .ipAddress(ipAddress)
                .expiresAt(Instant.now().plusSeconds(jwtProvider.getRefreshTokenExpirationSeconds()))
                .build();
        refreshTokenRepository.save(rt);

        log.info("OTP verified for phone: {}", PhoneNumber.maskPhone(phoneNumber));
        return new TokenPair(accessToken, refreshTokenRaw, "Bearer", jwtProvider.getAccessTokenExpirationSeconds());
    }
}