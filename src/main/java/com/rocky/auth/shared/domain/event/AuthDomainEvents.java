package com.rocky.auth.shared.domain.event;

import com.rocky.auth.shared.domain.valueobject.PhoneNumber;
import lombok.Getter;
import lombok.ToString;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain event implementations for auth-related events.
 * These are published to Kafka for downstream consumers
 * (Notification Service, User Service, Analytics Service).
 * <p>
 * Future: Implement Outbox Pattern for reliable Kafka publishing.
 */
public final class AuthDomainEvents {

    private AuthDomainEvents() {}

    @Getter
    @ToString
    public static class OtpVerifiedEvent implements DomainEvent {
        private final UUID eventId = UUID.randomUUID();
        private final String aggregateId;
        private final Instant occurredAt = Instant.now();
        private final String phoneNumber;
        private final boolean newUser;

        public OtpVerifiedEvent(String phoneNumber, boolean newUser) {
            this.aggregateId = PhoneNumber.maskPhone(phoneNumber);
            this.phoneNumber = phoneNumber;
            this.newUser = newUser;
        }

        @Override public UUID eventId() { return eventId; }
        @Override public String aggregateId() { return aggregateId; }
        @Override public Instant occurredAt() { return occurredAt; }
        @Override public String eventType() { return "OTP_VERIFIED"; }
    }

    @Getter
    @ToString
    public static class UserRegisteredEvent implements DomainEvent {
        private final UUID eventId = UUID.randomUUID();
        private final String aggregateId;
        private final Instant occurredAt = Instant.now();
        private final String phoneNumber;
        private final UUID identityId;

        public UserRegisteredEvent(UUID identityId, String phoneNumber) {
            this.identityId = identityId;
            this.phoneNumber = phoneNumber;
            this.aggregateId = identityId.toString();
        }

        @Override public UUID eventId() { return eventId; }
        @Override public String aggregateId() { return aggregateId; }
        @Override public Instant occurredAt() { return occurredAt; }
        @Override public String eventType() { return "USER_REGISTERED"; }
    }

    @Getter
    @ToString
    public static class LoginSuccessEvent implements DomainEvent {
        private final UUID eventId = UUID.randomUUID();
        private final String aggregateId;
        private final Instant occurredAt = Instant.now();
        private final UUID identityId;
        private final String phoneNumber;
        private final String ipAddress;
        private final String deviceInfo;

        public LoginSuccessEvent(UUID identityId, String phoneNumber, String ipAddress, String deviceInfo) {
            this.identityId = identityId;
            this.phoneNumber = phoneNumber;
            this.ipAddress = ipAddress;
            this.deviceInfo = deviceInfo;
            this.aggregateId = identityId.toString();
        }

        @Override public UUID eventId() { return eventId; }
        @Override public String aggregateId() { return aggregateId; }
        @Override public Instant occurredAt() { return occurredAt; }
        @Override public String eventType() { return "LOGIN_SUCCESS"; }
    }

    @Getter
    @ToString
    public static class LoginFailedEvent implements DomainEvent {
        private final UUID eventId = UUID.randomUUID();
        private final String aggregateId;
        private final Instant occurredAt = Instant.now();
        private final String phoneNumber;
        private final String reason;
        private final String ipAddress;

        public LoginFailedEvent(String phoneNumber, String reason, String ipAddress) {
            this.phoneNumber = phoneNumber;
            this.reason = reason;
            this.ipAddress = ipAddress;
            this.aggregateId = PhoneNumber.maskPhone(phoneNumber);
        }

        @Override public UUID eventId() { return eventId; }
        @Override public String aggregateId() { return aggregateId; }
        @Override public Instant occurredAt() { return occurredAt; }
        @Override public String eventType() { return "LOGIN_FAILED"; }
    }
}