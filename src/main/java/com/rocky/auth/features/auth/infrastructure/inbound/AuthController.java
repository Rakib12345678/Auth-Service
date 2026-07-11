package com.rocky.auth.features.auth.infrastructure.inbound;

import com.rocky.auth.features.auth.domain.service.SendOtpUseCase;
import com.rocky.auth.features.auth.domain.service.VerifyOtpUseCase;
import com.rocky.auth.features.ratelimit.domain.port.outbound.RateLimiter;
import com.rocky.auth.features.token.domain.model.TokenPair;
import com.rocky.auth.shared.domain.valueobject.PhoneNumber;
import com.rocky.auth.shared.infrastructure.config.AuthProperties;
import com.rocky.auth.shared.infrastructure.config.GlobalExceptionHandler.RateLimitExceededException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Phone OTP authentication endpoints")
public class AuthController {

    private final SendOtpUseCase sendOtpUseCase;
    private final VerifyOtpUseCase verifyOtpUseCase;
    private final RateLimiter rateLimiter;
    private final AuthProperties authProperties;

    @PostMapping("/otp/send")
    @Operation(summary = "Send OTP to phone number")
    @ApiResponse(responseCode = "200", description = "OTP sent successfully")
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    public ResponseEntity<Map<String, String>> sendOtp(
            @Valid @RequestBody SendOtpRequest request,
            HttpServletRequest httpRequest) {

        String phone = PhoneNumber.normalize(request.phoneNumber());
        log.info("OTP send request for phone: {}", PhoneNumber.maskPhone(phone));

        Duration minuteWindow = Duration.ofSeconds(authProperties.getOtp().getResendIntervalSeconds());
        Duration dayWindow = Duration.ofDays(1);

        if (!rateLimiter.isAllowed("otp:send:minute", phone, 1, minuteWindow)) {
            long retryAfter = rateLimiter.getTtlSeconds("otp:send:minute", phone);
            throw new RateLimitExceededException("Please wait " + retryAfter + " seconds before requesting another OTP");
        }

        if (!rateLimiter.isAllowed("otp:send:daily", phone, authProperties.getOtp().getMaxDailyRequests(), dayWindow)) {
            throw new RateLimitExceededException("Daily OTP request limit exceeded. Try again tomorrow.");
        }

        sendOtpUseCase.sendOtp(phone, httpRequest.getRemoteAddr());

        return ResponseEntity.ok(Map.of(
                "message", "OTP sent successfully",
                "phoneNumber", PhoneNumber.maskPhone(phone),
                "retryAfterSeconds", String.valueOf(authProperties.getOtp().getResendIntervalSeconds())
        ));
    }

    @PostMapping("/otp/verify")
    @Operation(summary = "Verify OTP and authenticate")
    @ApiResponse(responseCode = "200", description = "OTP verified, tokens returned")
    @ApiResponse(responseCode = "401", description = "OTP verification failed")
    public ResponseEntity<TokenResponse> verifyOtp(
            @Valid @RequestBody VerifyOtpRequest request,
            HttpServletRequest httpRequest) {

        String phone = PhoneNumber.normalize(request.phoneNumber());

        if (!rateLimiter.isAllowed("otp:verify", phone,
                authProperties.getOtp().getMaxVerificationAttempts(),
                Duration.ofMinutes(authProperties.getOtp().getTtlMinutes()))) {
            throw new RateLimitExceededException("Too many failed OTP attempts. Please request a new OTP.");
        }

        TokenPair tokenPair = verifyOtpUseCase.verifyOtp(
                phone, request.otp(), request.deviceInfo(),
                httpRequest.getRemoteAddr(), httpRequest.getHeader("User-Agent"));

        rateLimiter.reset("otp:verify", phone);

        log.info("OTP verification successful for phone: {}", PhoneNumber.maskPhone(phone));
        return ResponseEntity.ok(TokenResponse.from(tokenPair));
    }

    @GetMapping("/methods")
    @Operation(summary = "List available authentication methods")
    public ResponseEntity<Map<String, Object>> availableMethods() {
        return ResponseEntity.ok(Map.of(
                "methods", java.util.List.of("PHONE_OTP"),
                "note", "Additional methods (Google, GitHub, Apple, Passkey) coming soon"));
    }
}