package com.afterglow.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

    public enum Role {
        USER, ADMIN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 256)
    private String email;

    @Column(nullable = false, length = 256)
    private String name;

    @Column(name = "profile_image_url", length = 512)
    private String profileImageUrl;

    @Column(name = "google_sub", unique = true, length = 128)
    private String googleSub;

    @Column(name = "apple_sub", unique = true, length = 128)
    private String appleSub;

    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Role role;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected User() {
    }

    public User(String email, String name, String profileImageUrl, String googleSub) {
        this(email, name, profileImageUrl, googleSub, null, null);
    }

    public User(String email, String name, String profileImageUrl, String googleSub, String appleSub, String passwordHash) {
        this.email = email;
        this.name = name;
        this.profileImageUrl = profileImageUrl;
        this.googleSub = googleSub;
        this.appleSub = appleSub;
        this.passwordHash = passwordHash;
        this.role = Role.USER;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public void update(String name, String profileImageUrl) {
        this.name = name;
        this.profileImageUrl = profileImageUrl;
        this.updatedAt = Instant.now();
    }

    /** 이메일이 같은 기존 계정에 구글 로그인을 연동할 때 씀(계정 분리 방지). */
    public void linkGoogle(String googleSub, String profileImageUrl) {
        this.googleSub = googleSub;
        if (profileImageUrl != null) {
            this.profileImageUrl = profileImageUrl;
        }
        this.updatedAt = Instant.now();
    }

    /** 이메일이 같은 기존 계정에 애플 로그인을 연동할 때 씀(계정 분리 방지). */
    public void linkApple(String appleSub) {
        this.appleSub = appleSub;
        this.updatedAt = Instant.now();
    }

    /** 이메일이 같은 기존 계정(구글/애플로만 가입됨)에 비밀번호를 추가할 때 씀(계정 분리 방지). */
    public void linkPassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getName() { return name; }
    public String getProfileImageUrl() { return profileImageUrl; }
    public String getGoogleSub() { return googleSub; }
    public String getAppleSub() { return appleSub; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
