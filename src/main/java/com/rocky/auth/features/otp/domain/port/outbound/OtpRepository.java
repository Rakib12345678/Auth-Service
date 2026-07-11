package com.rocky.auth.features.otp.domain.port.outbound;

import com.rocky.auth.features.otp.domain.model.OtpChallenge;

import java.util.Optional;

/**
 * Outbound port — domain defines what OTP persistence it needs.
 * Infrastructure layer provides Redis implementation.
 */
public interface OtpRepository {

    OtpChallenge create(String phoneNumber, String hashedOtp);

    void save(OtpChallenge challenge);

    Optional<OtpChallenge> findByPhoneNumber(String phoneNumber);

    void update(OtpChallenge challenge);

    void delete(String phoneNumber);
}