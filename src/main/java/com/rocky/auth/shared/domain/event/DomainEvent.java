package com.rocky.auth.shared.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Base interface for all domain events in the system.
 * Domain events represent something meaningful that happened in the domain.
 * They are used for:
 * - Communication between bounded contexts
 * - Event sourcing (future)
 * - Kafka publishing
 * - Outbox pattern (future)
 */
public interface DomainEvent {

    /** Unique identifier for this event instance */
    UUID eventId();

    /** The aggregate/entity ID this event is associated with */
    String aggregateId();

    /** When the event occurred */
    Instant occurredAt();

    /** The event type name used for Kafka topic routing */
    String eventType();

    /** The event version for schema evolution */
    default int version() {
        return 1;
    }
}