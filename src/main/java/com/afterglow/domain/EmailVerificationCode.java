package com.afterglow.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * 이메일 회원가입 인증 대기 상태.
 * 1) 코드 요청(email만) -> 이 행 생성, verified=false
 * 2) 코드 확인 -> verified=true로 바뀌고 완료 대기 시한(expiresAt)이 연장됨
 * 3) 최종 회원가입(email+password) -> verified=true인 이 행을 확인해야 User가 생성/연동되고, 이 행은 삭제됨
 */
@Entity
@Table(name = "email_verification_codes")
public class EmailVerificationCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 256)
    private String email;

    @Column(nullable = false, length = 6)
    private String code;

    @Column(nullable = false)
    private boolean verified;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected EmailVerificationCode() {
    }

    public EmailVerificationCode(String email, String code, Instant expiresAt) {
        this.email = email;
        this.code = code;
        this.verified = false;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
    }

    /** 같은 이메일로 코드 재요청(재발송) 왔을 때 기존 행을 새 코드로 갱신할 때 씀. */
    public void renew(String code, Instant expiresAt) {
        this.code = code;
        this.verified = false;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
    }

    /** 코드 확인 성공 시 호출 — 최종 회원가입(비밀번호 입력)까지 시간을 좀 더 준다. */
    public void markVerified(Instant newExpiresAt) {
        this.verified = true;
        this.expiresAt = newExpiresAt;
    }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getCode() { return code; }
    public boolean isVerified() { return verified; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
}
