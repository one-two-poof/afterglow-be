package com.afterglow.service;

import com.afterglow.domain.User;
import com.afterglow.repository.UserRepository;
import com.afterglow.security.AppleIdTokenVerifier;
import com.afterglow.security.JwtProvider;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * iOS 앱이 ASAuthorizationAppleIDProvider로 받은 identityToken을 검증한 뒤 로그인/가입 처리.
 * 구글과 달리 별도 Spring Security oauth2Login 등록 없이, 토큰 검증(AppleIdTokenVerifier)만으로 끝난다
 * (네이티브 앱 플로우라 redirect_uri/client secret이 필요 없음).
 */
@Service
public class AppleAuthService {

    private static final Logger log = LoggerFactory.getLogger(AppleAuthService.class);

    private final UserRepository userRepository;
    private final AppleIdTokenVerifier appleIdTokenVerifier;
    private final JwtProvider jwtProvider;

    public AppleAuthService(
            UserRepository userRepository, AppleIdTokenVerifier appleIdTokenVerifier, JwtProvider jwtProvider) {
        this.userRepository = userRepository;
        this.appleIdTokenVerifier = appleIdTokenVerifier;
        this.jwtProvider = jwtProvider;
    }

    @Transactional
    public String loginOrRegister(String identityToken, String nameFromClient) {
        AppleIdTokenVerifier.AppleClaims claims;
        try {
            claims = appleIdTokenVerifier.verify(identityToken);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "유효하지 않은 애플 로그인 토큰입니다.", e);
        }

        User user = userRepository.findByAppleSub(claims.sub())
                // 이 appleSub는 처음이어도, 같은 이메일로 이미 가입된 계정(자체 로그인/구글)이 있으면
                // 새 계정을 만들지 않고 그 계정에 애플 로그인만 연동한다 — 이메일 unique 제약 위반 방지.
                .orElseGet(() -> findByEmailIfPresent(claims.email())
                        .map(existing -> {
                            existing.linkApple(claims.sub());
                            return existing;
                        })
                        .orElseGet(() -> registerNewAppleUser(claims, nameFromClient)));

        log.info("Apple login: userId={}, email={}", user.getId(), user.getEmail());

        return jwtProvider.generate(user.getId(), user.getEmail(), user.getRole().name());
    }

    private Optional<User> findByEmailIfPresent(String email) {
        return StringUtils.hasText(email) ? userRepository.findByEmail(email) : Optional.empty();
    }

    private User registerNewAppleUser(AppleIdTokenVerifier.AppleClaims claims, String nameFromClient) {
        // email은 애플이 최초 인가에만 내려준다(이후 재로그인 identityToken엔 없을 수 있음) —
        // 첫 가입 시점엔 항상 있어야 정상이라 없으면 그대로 에러 처리.
        if (!StringUtils.hasText(claims.email())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "애플 계정 이메일을 확인할 수 없습니다.");
        }
        String name = StringUtils.hasText(nameFromClient) ? nameFromClient : "Apple User";
        return userRepository.save(new User(claims.email(), name, null, null, claims.sub(), null));
    }
}
