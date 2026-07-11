package com.rocky.auth.features.auth.infrastructure.outbound;

/**
 * Outbound port — domain defines what SMS capability it needs.
 * Infrastructure provides the actual implementation (Twilio, Dummy, etc.).
 */
public interface SmsProvider {

    void send(String phoneNumber, String message);
}