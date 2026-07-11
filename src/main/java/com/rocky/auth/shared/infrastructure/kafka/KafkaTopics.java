package com.rocky.auth.shared.infrastructure.kafka;

import com.rocky.auth.shared.domain.event.EventType;
import lombok.experimental.UtilityClass;

/**
 * Centralized Kafka topic names — derived from {@link EventType} enum.
 * Topics must be manually created via Kafka admin or CI/CD pipeline
 * as auto-create is disabled for production safety.
 */
@UtilityClass
public class KafkaTopics {

    /** Fired when an OTP is requested for a phone number */
    public static final String OTP_REQUESTED = EventType.OTP_SEND.getTopic();

    /** Fired when an OTP is successfully verified */
    public static final String OTP_VERIFIED = EventType.OTP_VERIFIED.getTopic();

    /** Fired when a new user is registered */
    public static final String USER_REGISTERED = EventType.USER_REGISTERED.getTopic();

    /** Fired when a user logs in successfully */
    public static final String LOGIN_SUCCESS = EventType.LOGIN_SUCCESS.getTopic();

    /** Fired when a login attempt fails */
    public static final String LOGIN_FAILED = EventType.LOGIN_FAILED.getTopic();

    /** Fired when a refresh token is created */
    public static final String REFRESH_TOKEN_CREATED = EventType.REFRESH_TOKEN_CREATED.getTopic();

    /** Fired when a user logs out */
    public static final String LOGOUT = EventType.LOGOUT.getTopic();

    /**
     * Kafka topic creation command for local development:
     * Use the kafka-setup.sh script in scripts/ directory
     */
    public static String[] allTopics() {
        return new String[]{
            OTP_REQUESTED, OTP_VERIFIED, USER_REGISTERED,
            LOGIN_SUCCESS, LOGIN_FAILED, REFRESH_TOKEN_CREATED, LOGOUT
        };
    }
}