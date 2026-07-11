# ADR-001: Use Hexagonal Architecture (Ports & Adapters)

**Status:** Accepted
**Date:** 2026-07-11
**Decision Maker:** Principal Software Engineer

## Context

The Auth Service is designed to be used by multiple applications (Quick Commerce, Ride Sharing, Messaging, Job Portal, SaaS) requiring different authentication methods over time. The system must be:

- Extensible for new auth methods without modifying core logic
- Testable in isolation (domain logic separate from infrastructure)
- Replaceable adapters (Notification, User Service are external dependencies)
- Maintainable by teams working on different features

## Decision

We will use **Hexagonal Architecture (Ports & Adapters)** organized by feature, not by technical layer.

### Package Structure

```
features/
  auth/       → Authentication feature
    presentation/  → Controllers, DTOs
    application/   → Use Cases, Ports (inbound/outbound)
    domain/        → Entities, Repository interfaces, Domain exceptions
    infrastructure/ → Adapters, JPA implementations
  otp/        → OTP feature (Redis-backed)
  token/      → Token management (JWT + DB)
  ratelimit/  → Rate limiting (Redis)
  notification/ → Notification port + dummy adapter
  user/       → User service port + dummy adapter
shared/       → Cross-cutting: config, security, domain events
```

### Key Principles

1. **Domain layer has NO framework dependencies** - pure Java + JPA annotations
2. **Ports (interfaces) defined in application layer** - owned by the business
3. **Adapters in infrastructure layer** - can be swapped without changing business logic
4. **Dependency rule:** Presentation → Application → Domain ← Infrastructure

## Consequences

### Positive
- New auth methods added by implementing `AuthenticationMethod` interface
- Notification service can be swapped from dummy → Kafka → HTTP without changing auth logic
- Each feature is self-contained, reducing merge conflicts
- Domain logic is unit-testable without Spring context

### Negative
- More packages/files than traditional layered architecture
- Developers must understand the pattern before contributing
- Some boilerplate (mapper between layers)

## Alternatives Considered

| Alternative | Rejected Because |
|---|---|
| Controller-Service-Repository | Violates DDD, hard to extend, tight coupling |
| Clean Architecture (Uncle Bob) | Overly complex for a service of this size |
| Modulith (Spring Modulith) | Not mature enough, harder to extract microservices later |

## References

- Alistair Cockburn, "Hexagonal Architecture"
- Vaughn Vernon, "Implementing Domain-Driven Design"