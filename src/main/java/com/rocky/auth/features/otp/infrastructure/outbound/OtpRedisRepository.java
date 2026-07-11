package com.rocky.auth.features.otp.infrastructure.outbound;

import com.rocky.auth.features.otp.domain.model.OtpChallenge;
import com.rocky.auth.features.otp.domain.port.outbound.OtpRepository;
import com.rocky.auth.shared.infrastructure.config.AuthProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;

/**
 * Outbound adapter — Redis implementation of OTP persistence.
 * Implements the OtpRepository outbound port.
 */
@Repository
@RequiredArgsConstructor
public class OtpRedisRepository implements OtpRepository {

    private static final String KEY_PREFIX = "otp:challenge:";

    private final RedisTemplate<String, Object> redisTemplate;
    private final AuthProperties authProperties;

    public OtpChallenge create(String phoneNumber, String hashedOtp) {
        return OtpChallenge.builder()
                .phoneNumber(phoneNumber)
                .hashedOtp(hashedOtp)
                .ttlMinutes(authProperties.getOtp().getTtlMinutes())
                .maxAttempts(authProperties.getOtp().getMaxVerificationAttempts())
                .build();
    }

    public void save(OtpChallenge challenge) {
        String key = KEY_PREFIX + challenge.getPhoneNumber();
        Duration ttl = Duration.ofMinutes(challenge.getTtlMinutes());
        redisTemplate.opsForValue().set(key, challenge, ttl);
    }

    public Optional<OtpChallenge> findByPhoneNumber(String phoneNumber) {
        String key = KEY_PREFIX + phoneNumber;
        Object value = redisTemplate.opsForValue().get(key);
        if (value instanceof OtpChallenge challenge) {
            return Optional.of(challenge);
        }
        return Optional.empty();
    }

    public void update(OtpChallenge challenge) {
        save(challenge);
    }

    public void delete(String phoneNumber) {
        String key = KEY_PREFIX + phoneNumber;
        redisTemplate.delete(key);
    }
}