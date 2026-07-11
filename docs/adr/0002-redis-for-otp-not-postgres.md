# ADR-002: Store OTP in Redis, Not PostgreSQL

**Status:** Accepted
**Date:** 2026-07-11

## Context

OTP (One-Time Password) data is ephemeral by nature:
- Expires in 5 minutes
- Should never be reusable
- High write frequency during peak login times
- No historical value after verification/expiry
- Contains sensitive data that should self-destruct

Storing OTPs in a relational database would add unnecessary load and risk accidental retention of sensitive data.

## Decision

**OTP challenges are stored exclusively in Redis** with the following characteristics:

| Attribute | Value |
|---|---|
| Storage | Redis (SET with TTL) |
| Key pattern | `otp:{phoneNumber}` |
| Value | OtpChallenge (hashed OTP + attempt count + timestamps) |
| TTL | Configurable, default 300 seconds (5 minutes) |
| Hashing | SHA-256 before storage |
| PostgreSQL | Never receives OTP data |

Redis naturally handles:
- Automatic expiry via TTL (no cron job needed)
- High throughput for read/write during peak
- Atomic INCR for attempt counting

## Redis Keyspace Design

```
# OTP Challenge
otp:{phoneNumber}           → OtpChallenge (JSON, TTL=300s)

# Rate Limiting
ratelimit:otp:send:minute:{phone}   → counter (TTL=60s)
ratelimit:otp:send:daily:{phone}    → counter (TTL=86400s)
ratelimit:otp:verify:{phone}        → counter (TTL=300s)

# Blocked Phone Numbers (future)
blocked:phone:{phoneNumber}         → reason (TTL=none, manual unblock)

# Session Cache (future)
session:{identityId}                → session data (TTL=15min)
```

## Consequences

### Positive
- No OTP data in PostgreSQL backups/audit logs
- Automatic cleanup via Redis TTL
- 10x faster reads during OTP verification vs PostgreSQL
- In-memory performance for high-throughput login scenarios

### Negative
- Redis failure means OTP verification unavailable (mitigated by health checks)
- Additional infrastructure dependency (already needed for rate limiting)
- OTPs cannot be audited post-expiry (by design)

## Alternatives Considered

| Alternative | Rejected Because |
|---|---|
| PostgreSQL with TTL cron job | Complex, slower, sensitive data in DB |
| In-memory cache (Caffeine) | Not shared across instances, data loss on restart |
| Kafka topics for OTP | Overkill, not designed for request-response pattern |