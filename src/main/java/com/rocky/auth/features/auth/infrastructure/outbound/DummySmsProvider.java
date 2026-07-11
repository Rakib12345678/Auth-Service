package com.rocky.auth.features.auth.infrastructure.outbound;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Outbound adapter — dummy SMS provider for development/testing.
 * Replace with Twilio/real provider in production.
 */
@Slf4j
@Component
public class DummySmsProvider implements SmsProvider {

    @Override
    public void send(String phoneNumber, String message) {
        log.info("📱 SMS to {}: {}", phoneNumber, message);
    }
}