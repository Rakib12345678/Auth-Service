# Authentication Flow — End-to-End Documentation

**Service:** AuthService  
**Base Path:** `/api/v1/auth`  
**Architecture:** Hexagonal (Ports & Adapters)  
**Current Auth Method:** Phone + OTP  
**Last Updated:** 2026-07-11

---

## Table of Contents

1. [Architecture Overview](#architecture-overview)
2. [Two-Phase Authentication](#two-phase-authentication)
3. [Phase 1: Send OTP](#phase-1-send-otp)
4. [Phase 2: Verify OTP](#phase-2-verify-otp)
5. [JWT Token Model](#jwt-token-model)
6. [Token Lifecycle & Refresh](#token-lifecycle--refresh)
7. [Rate Limiting](#rate-limiting)
8. [Infrastructure & Storage](#infrastructure--storage)
9. [Security Considerations](#security-considerations)
10. [Error Codes](#error-codes)
11. [Extensibility — Adding New Auth Methods](#extensibility--adding-new-auth-methods)
12. [References](#references)

---

## Architecture Overview

The AuthService uses **Hexagonal Architecture (Ports & Adapters)** organized by feature, not by technical layer. This enables:

- Swappable adapters (SmsProvider, Persistence)
- Independent testing of domain logic (no framework dependencies)
- Adding new authentication methods without modifying existing code (Open/Closed Principle)

```
┌──────────────────────────────────────────────────────┐
│                   Presentation Layer                  │
│  AuthController   TokenResponse   SendOtpRequest     │
├──────────────────────────────────────────────────────┤
│                   Application Layer                   │
│  SendOtpUseCase   VerifyOtpUseCase                   │
│  Ports: AuthenticationMethod, KafkaTemplate          │
├──────────────────────────────────────────────────────┤
│                     Domain Layer                      │
│  Identity (Aggregate Root)   OtpChallenge   TokenPair│
│  IdentityRepository (interface)                      │
├──────────────────────────────────────────────────────┤
│                  Infrastructure Layer                 │
│  PhoneOtpAuthMethod   JwtProvider   OtpRedisRepository│
│  RedisRateLimiter    OtpEventConsumer  SmsProvider    │
│  PostgreSQL (JPA)    Redis          Kafka              │
└──────────────────────────────────────────────────────┘
```

**Key ADR decisions:**

| ADR | Decision | Rationale |
|-----|----------|-----------|
| [ADR-001](adr/0001-use-hexagonal-architecture.md) | Hexagonal Architecture | Extensible, testable, swappable adapters |
| [ADR-002](adr/0002-redis-for-otp-not-postgres.md) | OTPs in Redis only | Ephemeral data, auto-expiry via TTL, never in PG backups |
| [ADR-003](adr/0003-strategy-pattern-for-auth-methods.md) | Strategy Pattern for auth methods | Open/Closed, no `if/else` chains |
| (implied) | EventType enum + EventModel envelope | All events use typed EventType enum (OTP_SEND, OTP_VERIFIED, etc.) wrapped in EventModel with Map<String,Object> payload; topic names derived from enum |
| (implied) | In-process Kafka consumer for OTP | OtpEventConsumer listens to auth.otp.requested, dispatches SMS via SmsProvider (DummySmsProvider in dev, Twilio in prod) |

---

## Two-Phase Authentication

Authentication follows a **two-phase OTP flow**:

```
Client                    AuthService
  │                           │
  │  ① POST /otp/send        │  ── Rate Limit Check (Redis)
  │       {phoneNumber}       │  ── Find or create Identity (PostgreSQL)
  │                           │  ── Generate OTP → Hash → Store (Redis, TTL=5min)
  │                           │  ── Publish OtpRequestedEvent to Kafka
  │  ② 200 {message, retry}  │
  │                           │
  │           ┌──────────────────────┐
  │           │ Kafka Consumer       │
  │           │ (Notification Svc)   │
  │           │  ── Consume event    │
  │           │  ── Send OTP via     │
  │           │    3rd-party SMS API │
  │           └──────────────────────┘
  │                           │
  │  ③ POST /otp/verify      │  ── Rate Limit Check (Redis)
  │       {phoneNumber,otp}   │  ── Validate Identity (PostgreSQL)
  │                           │  ── Find OTP challenge (Redis)
  │                           │  ── Compare hashed OTP
  │                           │  ── Delete OTP from Redis (one-time use)
  │                           │  ── Mark phone verified + Record login (PostgreSQL)
  │                           │  ── Generate access token (JWT, 15 min)
  │                           │  ── Generate refresh token (opaque UUID, 30 days)
  │                           │  ── Store hashed refresh token (PostgreSQL)
  │  ④ 200 {accessToken,     │
  │          refreshToken}    │
  │                           │
  │  ⑤ Use access token for  │
  │     API authentication    │
```

---

## Phase 1: Send OTP

**Endpoint:** `POST /api/v1/auth/otp/send`  
**Request Body:**
```json
{
  "phoneNumber": "+919876543210"
}
```
**Success Response (200):**
```json
{
  "message": "OTP sent successfully",
  "phoneNumber": "+91******3210",
  "retryAfterSeconds": "60"
}
```

### Step-by-step Execution

#### Step 1: Input Normalization
`AuthController.sendOtp()` normalizes the phone number via `PhoneNumber.normalize()` to ensure consistent formatting (e.g., `+919876543210`).

#### Step 2: Per-Minute Rate Limit
```java
rateLimiter.isAllowed("otp:send:minute", phone, 1, Duration.ofSeconds(resendInterval))
```
- **Redis key:** `ratelimit:otp:send:minute:{phone}`
- **Limit:** 1 request per configured interval (default 60 seconds)
- **On exceed:** `429` with `RateLimitExceededException` — client told how many seconds to wait

#### Step 3: Daily Rate Limit
```java
rateLimiter.isAllowed("otp:send:daily", phone, maxDailyRequests, Duration.ofDays(1))
```
- **Redis key:** `ratelimit:otp:send:daily:{phone}`
- **Limit:** Configurable (default 20 per day)
- **On exceed:** `429` with `RateLimitExceededException`

#### Step 4: Find or Create Identity
`SendOtpUseCase.sendOtp()` queries `IdentityRepository.findByPhoneNumber()`:

- **Found:** Uses existing `Identity`
- **Not found:** Creates a new `Identity` with `phoneNumber`, saves to PostgreSQL

| Database | Table | Operation |
|----------|-------|-----------|
| PostgreSQL | `identities` | `SELECT` or `INSERT` |

If the identity is blocked (`status = BLOCKED`), an `IllegalStateException` is thrown.

#### Step 5: Generate & Hash OTP
```java
String otp = generateOtp();               // e.g., "184629"
String hashedOtp = otpHasher.hash(otp);   // SHA-256
```
- OTP length: Configurable, default 6 digits  
- Uses `SecureRandom` for cryptographically secure generation  
- OTP is **never logged or persisted in plaintext**

#### Step 6: Store OTP Challenge in Redis
```java
OtpChallenge challenge = otpRedisRepository.create(phoneNumber, hashedOtp);
otpRedisRepository.save(challenge);
```

| Redis Key | Value | TTL |
|-----------|-------|-----|
| `otp:{phoneNumber}` | `OtpChallenge` (JSON with `hashedOtp`, `attempts=0`, `createdAt`, `expiresAt`) | Configurable (default 300s / 5 min) |

The `OtpChallenge` is a serialized Java object containing:
- `phoneNumber` — the phone being verified
- `hashedOtp` — SHA-256 hash of the generated OTP
- `attempts` — verification attempt counter (starts at 0)
- `createdAt` — creation timestamp
- `expiresAt` — expiry timestamp (createdAt + TTL)

#### Step 7: Publish EventModel to Kafka

```java
EventModel event = EventModel.of(
    EventType.OTP_SEND,
    PhoneNumber.maskPhone(phoneNumber),
    "auth-service",
    Map.of(
        "phoneNumber", phoneNumber,
        "otp", otp,
        "ipAddress", ipAddress,
        "ttlMinutes", authProperties.getOtp().getTtlMinutes()
    )
);
kafkaTemplate.send(EventType.OTP_SEND.getTopic(), event);
```

| EventType | Kafka Topic | Payload Keys |
|-----------|-------------|--------------|
| `OTP_SEND` | `auth.otp.requested` | `phoneNumber`, `otp`, `ipAddress`, `ttlMinutes` |

All events use the generic `EventModel` envelope with a typed `EventType` enum:
```json
{
  "eventId": "uuid",
  "eventType": "OTP_SEND",
  "aggregateId": "+91******3210",
  "occurredAt": "2026-07-11T01:30:00Z",
  "version": 1,
  "source": "auth-service",
  "payload": {
    "phoneNumber": "+919876543210",
    "otp": "184629",
    "ipAddress": "192.168.1.1",
    "ttlMinutes": 5
  }
}
```

The `SendOtpUseCase` publishes an `OtpRequestedEvent` to Kafka and returns `200` immediately — it does **not** wait for SMS delivery. A separate Kafka consumer in the notification service picks up the event and dispatches the OTP via a third-party SMS API (e.g., Twilio, Sinch, AWS SNS).

**Async notification flow:**

```
SendOtpUseCase  ──→  Kafka (auth.otp.requested)  ──→  Notification Consumer
                                                           │
                                                     ┌─────┴─────┐
                                                     │ 3rd-party │
                                                     │ SMS API   │
                                                     └───────────┘
```

**Why Kafka for OTP delivery, not direct HTTP call:**
- **Decoupling:** AuthService doesn't need to know about SMS providers — the consumer handles all third-party integration
- **Resilience:** If the SMS provider is down, the event stays in Kafka and is retried (no OTP loss)
- **Observability:** Events can be replayed, dead-letter queued, and monitored independently
- **Back-pressure:** Kafka buffers events during traffic spikes — SMS gateway is not overwhelmed
- **Zero changes to `SendOtpUseCase`:** Swapping SMS providers or adding new notification channels (push, email) requires no code change in the auth flow

#### Step 8: Response
Returns `200` with a masked phone number and the resend interval so the client can show a countdown timer.

### Sequence Diagram

Refer to: [docs/diagrams/sequence-send-otp.puml](diagrams/sequence-send-otp.puml)

---

## Phase 2: Verify OTP

**Endpoint:** `POST /api/v1/auth/otp/verify`  
**Request Body:**
```json
{
  "phoneNumber": "+919876543210",
  "otp": "184629",
  "deviceInfo": "iPhone 15 - iOS 18.1"
}
```
**Success Response (200):**
```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "refreshToken": "a1b2c3d4-e5f6-7890-abcd-ef1234567890-x9y8z7...",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "identityId": "550e8400-e29b-41d4-a716-446655440000"
}
```

### Step-by-step Execution

#### Step 1: Verification Rate Limit
```java
rateLimiter.isAllowed("otp:verify", phone, maxVerificationAttempts, Duration.ofMinutes(ttlMinutes))
```
- **Redis key:** `ratelimit:otp:verify:{phone}`
- **Limit:** 3 failed attempts per OTP window (configurable)
- **On exceed:** `429` — client must request a new OTP

#### Step 2: Find Identity
`VerifyOtpUseCase.verifyOtp()` queries `IdentityRepository.findByPhoneNumber()`.

| Condition | Result |
|-----------|--------|
| Not found | `AuthenticationException("ACCOUNT_NOT_FOUND")` |
| Blocked (`status = BLOCKED`) | `AuthenticationException("ACCOUNT_BLOCKED")` |

#### Step 3: Find OTP Challenge in Redis
```java
OtpChallenge challenge = otpRedisRepository.findByPhoneNumber(phoneNumber)
```

| Condition | Result |
|-----------|--------|
| Not found | `AuthenticationException("OTP_NOT_FOUND")` |
| Expired (`now > expiresAt`) | Delete from Redis, `AuthenticationException("OTP_EXPIRED")` |
| Attempts >= 3 | Delete from Redis, `AuthenticationException("OTP_ATTEMPTS_EXCEEDED")` |

#### Step 4: Verify OTP Hash
```java
challenge.matches(rawOtp, otpHasher)
```

- The raw OTP from the request is hashed with SHA-256
- The hash is compared to the stored `hashedOtp` using constant-time comparison
- **OTP is never compared in plaintext**

| Match | Action |
|-------|--------|
| ✅ Success | Proceed to token issuance |
| ❌ Failure | Increment `attempts` in Redis, update with remaining TTL. Return `AuthenticationException("INVALID_OTP")` with remaining attempts count |

#### Step 5: OTP One-Time Use — Delete from Redis
```java
otpRedisRepository.delete(phoneNumber);
```
The OTP is **immediately deleted** after successful verification, ensuring it can never be replayed.

#### Step 6: Update Identity
```java
identity.markPhoneVerified();    // Sets phoneVerified = true (if not already)
identity.recordLogin(ipAddress); // Sets lastLoginAt, lastLoginIp
identityRepository.save(identity);
```
Both operations are in a single `@Transactional` block. The `Identity` entity has a `@Version` field for optimistic locking.

#### Step 7: Generate Access Token (JWT)
```java
String accessToken = jwtProvider.generateAccessToken(identity.getId(), identity.getPhoneNumber());
```

**JWT Claims:**
```json
{
  "jti": "unique-token-id",
  "iss": "rocky-auth-service",
  "sub": "550e8400-e29b-41d4-a716-446655440000",
  "phone": "+919876543210",
  "type": "ACCESS",
  "iat": 1720656000,
  "exp": 1720656900
}
```

- Signed with **HMAC-SHA256** using a Base64-encoded secret from `application.yml`
- **Lifetime:** 15 minutes (configurable via `auth.jwt.access-token-expiration-minutes`)
- The secret key is loaded once at startup and never exposed

#### Step 8: Generate Refresh Token
```java
String refreshTokenRaw = jwtProvider.generateRefreshToken();     // UUID-UUID format
String refreshTokenHash = hashToken(refreshTokenRaw);            // SHA-256 hash
```

- Refresh tokens are **opaque strings** (not JWTs)
- Format: `{UUID}-{UUID}` (e.g., `a1b2c3d4-e5f6-7890-abcd-ef1234567890-x9y8z7w6-v5u4-t3s2-r1q0-p09876543210`)
- Only the **SHA-256 hash** is stored in PostgreSQL — the raw token is returned to the client and never stored
- **Token rotation** is supported via `familyId` (a UUID grouping all tokens in a device session)

#### Step 9: Store Refresh Token
```java
RefreshToken rt = RefreshToken.builder()
    .identityId(identity.getId())
    .tokenHash(refreshTokenHash)
    .familyId(UUID.randomUUID())
    .deviceInfo(deviceInfo)
    .ipAddress(ipAddress)
    .expiresAt(now + 30 days)
    .build();
refreshTokenRepository.save(rt);
```

| Database | Table | Columns |
|----------|-------|---------|
| PostgreSQL | `refresh_tokens` | `token_hash`, `identity_id`, `family_id`, `device_info`, `ip_address`, `created_at`, `expires_at`, `revoked` |

#### Step 10: Reset Rate Limits & Return
```java
rateLimiter.reset("otp:verify", phone);
```
Returns `TokenPair` with `accessToken`, `refreshToken`, token type (`Bearer`), and expiry in seconds.

### Sequence Diagram

Refer to: [docs/diagrams/sequence-verify-otp.puml](diagrams/sequence-verify-otp.puml)

---

## JWT Token Model

### Access Token (JWT)

| Property | Value |
|----------|-------|
| Type | JWT (JSON Web Token) |
| Algorithm | HMAC-SHA256 (HS256) |
| Lifetime | 15 minutes (configurable) |
| Claims | `sub` (identity UUID), `phone`, `type=ACCESS`, `iss`, `iat`, `exp`, `jti` |
| Storage | **Client-side only** (stateless) |
| Validation | Signature + expiry check on each request |

### Refresh Token

| Property | Value |
|----------|-------|
| Type | Opaque string (UUID-UUID) |
| Lifetime | 30 days (configurable) |
| Storage | SHA-256 hash stored in PostgreSQL `refresh_tokens` |
| Rotation | Supported via `family_id` (all old tokens in family revoked on rotation) |

### Why JWT Access + Opaque Refresh?

- **Access tokens** are short-lived (15 min) and stateless — no DB lookup needed for API authorization
- **Refresh tokens** are long-lived (30 days) and stored server-side — can be revoked, rotated, and tracked per device
- If a refresh token is leaked, it can be revoked without affecting access tokens

---

## Kafka Event Flow

The auth service publishes domain events to Kafka. A separate notification service consumes these events and handles third-party integrations.

### OtpRequestedEvent (Send OTP)

```
AuthService                          Kafka                    Notification Service
     │                                 │                             │
     │  publish(OtpRequestedEvent)     │                             │
     │  ──────────────────────────────→                             │
     │     topic: auth.otp.requested   │                             │
     │                                 │  consume event              │
     │                                 │  ─────────────────────────→ │
     │                                 │                             │  ── Look up OTP from Redis
     │                                 │                             │  ── Call 3rd-party SMS API
     │                                 │                             │  ── (Twilio / Sinch / AWS SNS)
     │                                 │                             │
     │  200 OK (immediate)            │                             │  ── SMS delivered
     │  ← ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─   │                             │
```

### OtpVerifiedEvent (Verify OTP)

| Kafka Topic | Event | When Published |
|-------------|-------|----------------|
| `auth.otp.verified` | `OtpVerifiedEvent` | After successful OTP verification |
| `auth.login.success` | `LoginSuccessEvent` | After token pair is issued |

### All Kafka Topics

| Topic | Purpose | Consumer |
|-------|---------|----------|
| `auth.otp.requested` | OTP requested — consumer sends SMS | Notification Service |
| `auth.otp.verified` | OTP verified successfully | Analytics / Audit Service |
| `auth.user.registered` | New identity created (first login) | User Service |
| `auth.login.success` | Successful authentication | Analytics / Audit Service |
| `auth.login.failed` | Failed authentication attempt | Security / Fraud Detection |
| `auth.token.refresh.created` | Refresh token created/rotated | Session Management |
| `auth.logout` | User logged out | Session Management |

---

## Token Lifecycle & Refresh

```
Client                    AuthService
  │                           │
  │  POST /api/v1/token/refresh
  │  {refreshToken}           │  ── Hash incoming refresh token (SHA-256)
  │                           │  ── Look up hash in PostgreSQL `refresh_tokens`
  │                           │  ── Validate: not expired, not revoked
  │                           │  ── Revoke old token (set revoked = true)
  │                           │  ── Issue new access token + new refresh token
  │                           │  ── Both mapped to same family_id
  │  200 {accessToken,       │
  │        refreshToken}      │
```

**Token rotation with reuse detection:** If a previously-revoked refresh token is presented, the entire token family is revoked — indicating potential token theft.

---

## Rate Limiting

All rate limits are backed by Redis with automatic expiry via TTL.

| Limiter | Redis Key Pattern | Limit | Window | Blocking? |
|---------|-------------------|-------|--------|-----------|
| OTP Send (minute) | `ratelimit:otp:send:minute:{phone}` | 1 | Configurable (default 60s) | Tells client retry-after |
| OTP Send (daily) | `ratelimit:otp:send:daily:{phone}` | 20 | 24 hours | Hard block until midnight |
| OTP Verify | `ratelimit:otp:verify:{phone}` | 3 | Per OTP TTL (5 min) | Client must request new OTP |

**Implementation detail:** The `RedisRateLimiter` uses Redis `INCR` operations. If the key does not exist, Redis creates it with value 0 and INCR sets it to 1 — all in one atomic operation, eliminating race conditions.

---

## Infrastructure & Storage

### PostgreSQL (`identities` schema)

| Table | Purpose | Key Columns |
|-------|---------|-------------|
| `identities` | Core user identity | `id (UUID PK)`, `phone_number (UNIQUE)`, `phone_verified`, `status`, `last_login_at`, `last_login_ip`, `version (optimistic lock)` |
| `refresh_tokens` | Hashed refresh tokens | `id`, `token_hash`, `identity_id (FK)`, `family_id`, `device_info`, `ip_address`, `expires_at`, `revoked` |
| `login_history` | Audit log of logins | `identity_id`, `ip_address`, `user_agent`, `login_at`, `success` |
| `oauth_accounts` | Linked OAuth providers | `identity_id`, `provider`, `provider_user_id`, `access_token_encrypted` |

### Redis Keyspace

| Key Pattern | Value | TTL | Purpose |
|-------------|-------|-----|---------|
| `otp:{phone}` | `OtpChallenge` (JSON) | 300s | One-time password challenge |
| `ratelimit:otp:send:minute:{phone}` | counter | 60s | Per-minute resend throttle |
| `ratelimit:otp:send:daily:{phone}` | counter | 86400s | Daily send cap |
| `ratelimit:otp:verify:{phone}` | counter | 300s | Failed verification throttle |

**Why Redis for OTP, not PostgreSQL (ADR-002):**
- OTPs are ephemeral — no historical value
- Redis TTL provides automatic cleanup (no cron jobs)
- 10x faster reads during peak login traffic
- OTP data never appears in PostgreSQL backups or audit logs
- Atomic `INCR` for attempt counting without database locks

---

## Security Considerations

### OTP Security
- **Hashed at rest:** OTP is SHA-256 hashed before storage in Redis
- **Constant-time comparison:** `OtpHasher.matches()` uses constant-time comparison to prevent timing attacks
- **One-time use:** OTP is deleted from Redis immediately upon successful verification
- **Limited attempts:** Only 3 verification attempts before OTP is invalidated
- **Short TTL:** OTP expires after 5 minutes (configurable)

### Token Security
- **Access token:** Short-lived (15 min), HMAC-SHA256 signed, stateless
- **Refresh token:** Stored as SHA-256 hash in PostgreSQL, raw value never persisted
- **Token rotation:** Old refresh token revoked when a new one is issued
- **Reuse detection:** If a revoked refresh token is presented, the entire family is revoked (theft detection)

### Rate Limiting
- **OTP spam prevention:** Per-minute and daily caps per phone number
- **Brute force prevention:** 3 attempts per OTP window, then OTP is deleted
- **Atomic counters:** Redis `INCR` operations prevent race conditions

### Data Protection
- **Phone masking:** Phone numbers are masked in logs (`+91******3210`)
- **OTP never logged:** Plaintext OTP is never written to any log
- **No OTP in PostgreSQL:** OTP data lives exclusively in Redis with auto-expiry

---

## Error Codes

| HTTP Status | Error Code | Description |
|-------------|-----------|-------------|
| 400 | `VALIDATION_ERROR` | Invalid phone number format or missing fields |
| 401 | `ACCOUNT_NOT_FOUND` | No identity exists for this phone number |
| 401 | `ACCOUNT_BLOCKED` | Identity has been blocked by admin |
| 401 | `OTP_NOT_FOUND` | No active OTP challenge (expired or never sent) |
| 401 | `OTP_EXPIRED` | OTP has exceeded its 5-minute TTL |
| 401 | `OTP_ATTEMPTS_EXCEEDED` | 3 failed verification attempts — OTP deleted |
| 401 | `INVALID_OTP` | OTP does not match the stored hash |
| 429 | `RATE_LIMIT_EXCEEDED` | Too many requests — includes `retryAfterSeconds` |

---

## Extensibility — Adding New Auth Methods

The system uses the **Strategy Pattern** (`AuthenticationMethod` interface) so new auth methods can be added with **zero changes to existing code**.

### To add Google OAuth (example):

1. Create a class implementing `AuthenticationMethod`:
```java
@Component
public class GoogleOAuthMethod implements AuthenticationMethod {
    @Override
    public String methodName() { return "GOOGLE"; }

    @Override
    public boolean supports(AuthenticationRequest req) {
        return "GOOGLE".equals(req.authMethod());
    }

    @Override
    public TokenPair authenticate(AuthenticationRequest req) {
        // 1. Validate Google ID token
        // 2. Find or create Identity by email
        // 3. Issue JWT tokens
    }
}
```

2. That's it. `AuthenticationMethodFactory` auto-discovers the new bean via Spring's `List<AuthenticationMethod>` injection.

### In the pipeline:

| Method | Priority | Status |
|--------|----------|--------|
| `PHONE_OTP` | 10 | ✅ Implemented |
| `GOOGLE` | 20 | Planned |
| `GITHUB` | 20 | Planned |
| `APPLE` | 20 | Planned |
| `EMAIL_PASSWORD` | 30 | Planned |
| `PASSKEY` | 40 | Planned |
| `MFA` | 5 | Planned (wraps other methods) |

---

## References

- [ADR-001: Hexagonal Architecture](adr/0001-use-hexagonal-architecture.md)
- [ADR-002: Redis for OTP, Not PostgreSQL](adr/0002-redis-for-otp-not-postgres.md)
- [ADR-003: Strategy Pattern for Auth Methods](adr/0003-strategy-pattern-for-auth-methods.md)
- [Send OTP Sequence Diagram](diagrams/sequence-send-otp.puml)
- [Verify OTP Sequence Diagram](diagrams/sequence-verify-otp.puml)
- [Class Diagram](diagrams/class-diagram.puml)

### Key Source Files

| Layer | File | Responsibility |
|-------|------|----------------|
| Presentation | `AuthController.java` | REST endpoints, rate limit orchestration |
| Application | `SendOtpUseCase.java` | OTP generation + identity onboarding + Kafka event publish |
| Application | `VerifyOtpUseCase.java` | OTP verification + token issuance + Kafka event publish |
| Application Port | `AuthenticationMethod.java` | Strategy interface for all auth methods |
| Application Port | `AuthenticationMethodFactory.java` | Auto-resolves the correct strategy |
| Shared Infrastructure | `KafkaTopics.java` | Centralized topic name constants |
| Shared Domain | `EventType.java` | Enum of all event types with topic + version |
| Shared Domain | `EventModel.java` | Generic event envelope with EventType + Map<String,Object> payload |
| Infrastructure | `OtpEventConsumer.java` | Kafka consumer — deserializes EventModel, dispatches SMS |
| Infrastructure | `SmsProvider.java` | Port for SMS delivery (Dummy/Twilio/Sinch adapters) |
| Infrastructure | `DummySmsProvider.java` | Dev adapter — logs SMS to console |
| Infrastructure | `PhoneOtpAuthMethod.java` | Phone OTP strategy implementation |
| Infrastructure | `JwtProvider.java` | JWT creation and validation |
| Infrastructure | `OtpRedisRepository.java` | Redis-based OTP storage |
| Infrastructure | `RedisRateLimiter.java` | Redis-based rate limiting |
| Domain | `Identity.java` | Aggregate root — user identity |
| Domain | `OtpChallenge.java` | OTP challenge value object |
| Domain | `TokenPair.java` | Access + refresh token pair |
| Domain | `RefreshToken.java` | Hashed refresh token entity |
