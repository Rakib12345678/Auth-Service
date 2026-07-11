package com.rocky.auth.shared.domain.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Generic event envelope for Kafka publishing.
 * All domain events are wrapped in this model with metadata
 * and a flexible key-value payload.
 * <p>
 * Consumers deserialize EventModel and branch on {@link EventType}.
 */
public record EventModel(
        String eventId,
        EventType eventType,
        String aggregateId,
        Instant occurredAt,
        int version,
        String source,
        Map<String, Object> payload
) {

    public static EventModel of(EventType eventType, String aggregateId,
                                String source, Map<String, Object> payload) {
        return new EventModel(
                UUID.randomUUID().toString(),
                eventType,
                aggregateId,
                Instant.now(),
                eventType.getVersion(),
                source,
                payload
        );
    }
}