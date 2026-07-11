# ADR-003: Strategy Pattern for Extensible Authentication Methods

**Status:** Accepted
**Date:** 2026-07-11

## Context

The Auth Service must support multiple authentication methods:
- **Initial:** Phone + OTP
- **Future:** Google OAuth, GitHub OAuth, Apple Sign-in, Email + Password, Passkeys, MFA

Adding a new auth method should NOT require modifying existing authentication logic. This follows the **Open/Closed Principle** - open for extension, closed for modification.

## Decision

Use the **Strategy Pattern** via the `AuthenticationMethod` interface:

```java
public interface AuthenticationMethod {
    String methodName();
    TokenPair authenticate(AuthenticationRequest request);
    boolean supports(AuthenticationRequest request);
    default int priority() { return 100; }
}
```

An `AuthenticationMethodFactory` scans all Spring beans implementing this interface and selects the appropriate one based on `supports()` and `priority()`.

### Adding a new method (e.g., Google OAuth on day 1):

```java
@Component
public class GoogleOAuthMethod implements AuthenticationMethod {
    @Override
    public String methodName() { return "GOOGLE"; }

    @Override
    public boolean supports(AuthenticationRequest request) {
        return "GOOGLE".equals(request.authMethod());
    }

    @Override
    public TokenPair authenticate(AuthenticationRequest request) {
        // Validate Google token → find/create identity → issue JWT
    }
}
```

**Zero changes to `AuthController`, `VerifyOtpUseCase`, or any existing code.**

## Current & Planned Strategies

| Method | Status | Priority |
|---|---|---|
| `PHONE_OTP` | Implemented | 10 |
| `GOOGLE` | Planned | 20 |
| `GITHUB` | Planned | 20 |
| `APPLE` | Planned | 20 |
| `EMAIL_PASSWORD` | Planned | 30 |
| `PASSKEY` | Planned | 40 |
| `MFA` | Planned | 5 (wraps other methods) |

## AuthenticationRequest Design

Rather than creating method-specific DTOs, a single `AuthenticationRequest` record carries all possible fields:

```java
public record AuthenticationRequest(
    String authMethod,    // "PHONE_OTP", "GOOGLE", etc.
    String phoneNumber,   // used by PHONE_OTP
    String otp,          // used by PHONE_OTP
    String providerToken, // used by OAuth methods
    String email,         // used by EMAIL_PASSWORD
    String password,      // used by EMAIL_PASSWORD
    ...
) {}
```

Each strategy ignores fields it doesn't need.

## Consequences

### Positive
- Clean separation of auth logic per method
- Easy to add new methods (open/closed principle)
- Each strategy independently testable
- Factory-based resolution with priority ordering
- No `instanceof` checks or `switch` statements

### Negative
- Each strategy has some duplicated token-issuing logic
- `AuthenticationRequest` carries fields for all methods (could use a sealed class hierarchy in future)

## Alternatives Considered

| Alternative | Rejected Because |
|---|---|
| Single AuthService with `if/else` chains | Violates OCP, becomes unmaintainable |
| Separate endpoints per method | Fragmented API, harder for clients |
| Chain of Responsibility | Overkill for this use case |