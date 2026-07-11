package com.rocky.auth.features.auth.domain.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "login_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class LoginHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "identity_id", nullable = false)
    private UUID identityId;

    @Column(nullable = false, length = 30)
    private String eventType;

    @Column(nullable = false, length = 30)
    private String authMethod;

    @Column(length = 45)
    private String ipAddress;

    @Column(length = 512)
    private String userAgent;

    @Column(length = 128)
    private String deviceId;

    @Column(length = 100)
    private String failureReason;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> metadata;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public enum EventType {
        LOGIN_SUCCESS, LOGIN_FAILED, LOGOUT, TOKEN_REFRESH
    }

    public enum AuthMethod {
        PHONE_OTP, GOOGLE, GITHUB, APPLE, EMAIL_PASSWORD, PASSKEY
    }
}