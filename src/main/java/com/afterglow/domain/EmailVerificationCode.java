package com.afterglow.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * 이메일 회원가입 인증 대기 상태. 코드 확인 전엔 users 테이블에 아무것도 안 만든다 —
 * 코드가 맞아야(EmailAuthService.verifySignupCode) 그때 User가 생성/연동된다.
 */
@Entity
@Table(name = "email_verification_codes")
public class EmailVerificationCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 256)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 6)
    private String code;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected EmailVerificationCode() {
    }

    public EmailVerificationCode(String email, String passwordHash, String code, Instant expiresAt) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.code = code;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
    }

    /** 같은 이메일로 재요청(재발송) 왔을 때 기존 행을 새 코드로 갱신할 때 씀. */
    public void renew(String passwordHash, String code, Instant expiresAt) {
        this.passwordHash = passwordHash;
        this.code = code;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
    }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getCode() { return code; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
}
