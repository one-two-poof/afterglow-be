package com.afterglow.web;

import com.afterglow.config.JwtProperties;
import com.afterglow.domain.User;
import com.afterglow.repository.UserRepository;
import com.afterglow.service.AppleAuthService;
import com.afterglow.service.EmailAuthService;
import com.afterglow.service.UserAccountService;
import com.afterglow.web.dto.AppleLoginRequest;
import com.afterglow.web.dto.AuthResponse;
import com.afterglow.web.dto.LoginRequest;
import com.afterglow.web.dto.SignupMailRequest;
import com.afterglow.web.dto.SignupRequest;
import com.afterglow.web.dto.UserResponse;
import com.afterglow.web.dto.VerifyEmailCodeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "자체 로그인/회원가입, 애플·구글 로그인, 로그인한 사용자 정보 조회")
public class AuthController {

    private final UserRepository userRepository;
    private final UserAccountService userAccountService;
    private final EmailAuthService emailAuthService;
    private final AppleAuthService appleAuthService;
    private final JwtProperties jwtProperties;

    public AuthController(
            UserRepository userRepository,
            UserAccountService userAccountService,
            EmailAuthService emailAuthService,
            AppleAuthService appleAuthService,
            JwtProperties jwtProperties) {
        this.userRepository = userRepository;
        this.userAccountService = userAccountService;
        this.emailAuthService = emailAuthService;
        this.appleAuthService = appleAuthService;
        this.jwtProperties = jwtProperties;
    }

    @Operation(
            summary = "이메일 회원가입 1단계 - 인증 코드 발송",
            description = "이메일만 받아서 6자리 인증 코드를 보낸다(5분 유효). 이 시점엔 계정이 생성되지 않는다.")
    @PostMapping("/signup/mail")
    public ResponseEntity<Void> requestSignupMail(@Valid @RequestBody SignupMailRequest request) {
        emailAuthService.requestSignupCode(request.email());
        return ResponseEntity.accepted().build();
    }

    @Operation(
            summary = "이메일 회원가입 2단계 - 인증 코드 확인",
            description = "이메일로 받은 6자리 코드가 맞는지만 확인한다. 계정은 아직 생성되지 않는다 — "
                    + "통과 후 10분 이내에 /signup을 호출해 비밀번호를 넣어야 가입이 완료된다.")
    @PostMapping("/signup/verify")
    public ResponseEntity<Void> verifySignupCode(@Valid @RequestBody VerifyEmailCodeRequest request) {
        emailAuthService.verifyCode(request.email(), request.code());
        return ResponseEntity.ok().build();
    }

    @Operation(
            summary = "이메일 회원가입 3단계 - 최종 완료",
            description = "이메일/비밀번호/비밀번호 확인을 받아 계정을 생성(또는 기존 구글/애플 계정에 비밀번호 연동)하고 JWT를 발급한다. "
                    + "이 이메일이 2단계(/signup/verify)를 이미 통과한 상태여야 한다.")
    @PostMapping("/signup")
    public AuthResponse signup(@Valid @RequestBody SignupRequest request) {
        String token = emailAuthService.completeSignup(request.email(), request.password(), request.passwordConfirm());
        return AuthResponse.of(token, jwtProperties.expirationMs());
    }

    @Operation(summary = "이메일 로그인", description = "이메일/비밀번호로 로그인한다. 구글/애플로 가입한 계정은 비밀번호가 없어 실패한다.")
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        String token = emailAuthService.login(request.email(), request.password());
        return AuthResponse.of(token, jwtProperties.expirationMs());
    }

    @Operation(
            summary = "애플 로그인",
            description = "iOS 앱이 ASAuthorizationAppleIDProvider로 받은 identityToken을 검증해 로그인/가입 처리한다. "
                    + "name은 애플이 최초 인가 시에만 내려주므로 최초 로그인 때만 채워 보내면 된다.")
    @PostMapping("/login/apple")
    public AuthResponse loginApple(@Valid @RequestBody AppleLoginRequest request) {
        String token = appleAuthService.loginOrRegister(request.identityToken(), request.name());
        return AuthResponse.of(token, jwtProperties.expirationMs());
    }

    @Operation(
            summary = "구글 로그인 시작",
            description = "Spring Security의 OAuth2 인증 시작 경로(/oauth2/authorization/google)로 302 리다이렉트한다. "
                    + "로그인 성공 시 OAuth2SuccessHandler가 app.oauth.frontend-redirect-url로 JWT와 함께 다시 리다이렉트한다.")
    @GetMapping("/login/google")
    public ResponseEntity<Void> loginGoogle() {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create("/oauth2/authorization/google"))
                .build();
    }

    @Operation(summary = "내 정보 조회", description = "JWT로 인증된 사용자 본인의 정보를 조회한다. JWT 필요.")
    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(@AuthenticationPrincipal String userId) {
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }
        return userRepository.findById(Long.parseLong(userId))
                .map(user -> ResponseEntity.ok(UserResponse.from(user)))
                .orElse(ResponseEntity.notFound().build());
    }

    @Operation(
            summary = "회원 탈퇴",
            description = "JWT로 인증된 사용자 본인의 계정과 연관된 모든 데이터(추천 이력, 선택 코스 등)를 "
                    + "영구 삭제한다. 삭제 후 되돌릴 수 없다. JWT 필요.")
    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteMe(@AuthenticationPrincipal String userId) {
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }
        userAccountService.deleteAccount(Long.parseLong(userId));
        return ResponseEntity.noContent().build();
    }
}
