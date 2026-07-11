package com.rocky.auth.features.auth.domain.service;

import com.rocky.auth.features.auth.domain.model.Identity;
import com.rocky.auth.features.auth.domain.port.outbound.IdentityRepository;
import com.rocky.auth.features.otp.domain.model.OtpChallenge;
import com.rocky.auth.features.otp.domain.model.OtpHasher;
import com.rocky.auth.features.otp.domain.port.outbound.OtpRepository;
import com.rocky.auth.shared.domain.event.EventModel;
import com.rocky.auth.shared.domain.event.EventType;
import com.rocky.auth.shared.domain.valueobject.PhoneNumber;
import com.rocky.auth.shared.infrastructure.config.AuthProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SendOtpUseCase {

    private static final String SOURCE = "auth-service";

    private final IdentityRepository identityRepository;
    private final OtpRepository otpRepository;
    private final OtpHasher otpHasher;
    private final KafkaTemplate<String, EventModel> kafkaTemplate;
    private final AuthProperties authProperties;

    private static final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public void sendOtp(String phoneNumber, String ipAddress) {
        Identity identity = identityRepository.findByPhoneNumber(phoneNumber)
                .orElseGet(() -> {
                    Identity newIdentity = Identity.builder()
                            .phoneNumber(phoneNumber)
                            .build();
                    return identityRepository.save(newIdentity);
                });

        if (identity.isBlocked()) {
            log.warn("OTP request blocked for phone: {}", PhoneNumber.maskPhone(phoneNumber));
            throw new IllegalStateException("Account is blocked");
        }

        String otp = generateOtp();
        String hashedOtp = otpHasher.hash(otp);

        OtpChallenge challenge = otpRepository.create(phoneNumber, hashedOtp);
        otpRepository.save(challenge);

        EventModel event = EventModel.of(
                EventType.OTP_SEND,
                PhoneNumber.maskPhone(phoneNumber),
                SOURCE,
                Map.of(
                        "phoneNumber", phoneNumber,
                        "otp", otp,
                        "ipAddress", ipAddress,
                        "ttlMinutes", authProperties.getOtp().getTtlMinutes()
                )
        );

        kafkaTemplate.send(EventType.OTP_SEND.getTopic(), event);

        log.info("OTP generated and event published for phone: {}", PhoneNumber.maskPhone(phoneNumber));
    }

    private String generateOtp() {
        int length = authProperties.getOtp().getLength();
        int min = (int) Math.pow(10, length - 1);
        int max = (int) Math.pow(10, length) - 1;
        int otp = min + secureRandom.nextInt(max - min + 1);
        return String.format("%0" + length + "d", otp);
    }
}