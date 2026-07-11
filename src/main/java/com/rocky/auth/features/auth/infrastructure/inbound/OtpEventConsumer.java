package com.rocky.auth.features.auth.infrastructure.inbound;

import com.rocky.auth.features.auth.infrastructure.outbound.SmsProvider;
import com.rocky.auth.shared.domain.event.EventModel;
import com.rocky.auth.shared.domain.event.EventType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Inbound adapter — consumes OTP events from Kafka and dispatches to SMS provider.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OtpEventConsumer {

    private final SmsProvider smsProvider;

    @KafkaListener(topics = "#{T(com.rocky.auth.shared.domain.event.EventType).OTP_SEND.topic}")
    public void consume(EventModel event) {
        if (event.getType() != EventType.OTP_SEND) {
            log.warn("Received unexpected event type: {}", event.getType());
            return;
        }

        String phoneNumber = (String) event.getPayload().get("phoneNumber");
        String otp = (String) event.getPayload().get("otp");

        log.info("Dispatching OTP SMS to phone: {}", phoneNumber);
        smsProvider.send(phoneNumber, "Your OTP is: " + otp);
    }
}