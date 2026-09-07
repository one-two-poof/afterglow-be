package com.afterglow.service;

import com.afterglow.domain.EmailVerificationCode;
import com.afterglow.domain.User;
import com.afterglow.repository.EmailVerificationCodeRepository;
import com.afterglow.repository.UserRepository;
import com.afterglow.security.JwtProvider;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EmailAuthService {

    private static final Duration CODE_TTL = Duration.ofMinutes(5);
    // 코드 확인 성공 후, 비밀번호 입력해서 최종 회원가입을 마칠 때까지 주는 여유 시간.
    private static final Duration VERIFIED_TTL = Duration.ofMinutes(10);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final EmailVerificationCodeRepository verificationCodeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final VerificationMailSender mailSender;

    public EmailAuthService(
            UserRepository userRepository,
            EmailVerificationCodeRepository verificationCodeRepository,
            PasswordEncoder passwordEncoder,
            JwtProvider jwtProvider,
            VerificationMailSender mailSender) {
        this.userRepository = userRepository;
        this.verificationCodeRepository = verificationCodeRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtProvider = jwtProvider;
        this.mailSender = mailSender;
    }

    /** 1단계 — 이메일만 받아서 6자리 인증 코드를 보낸다. */
    @Transactional
    public void requestSignupCode(String email) {
        userRepository.findByEmail(email).ifPresent(existing -> {
            if (existing.getPasswordHash() != null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 가입된 이메일입니다.");
            }
        });

        String code = generateCode();
        Instant expiresAt = Instant.now().plus(CODE_TTL);

        EmailVerificationCode pending = verificationCodeRepository.findByEmail(email)
                .map(existing -> {
                    existing.renew(code, expiresAt);
                    return existing;
                })
                .orElseGet(() -> new EmailVerificationCode(email, code, expiresAt));
        verificationCodeRepository.save(pending);

        mailSender.sendSignupCode(email, code);
    }

    /** 2단계 — 코드가 맞는지만 확인한다. 계정은 아직 안 만든다(비밀번호를 모름). */
    @Transactional
    public void verifyCode(String email, String code) {
        EmailVerificationCode pending = verificationCodeRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증 코드를 먼저 요청해주세요."));

        if (pending.isExpired()) {
            verificationCodeRepository.delete(pending);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증 코드가 만료되었습니다. 다시 요청해주세요.");
        }
        if (!pending.getCode().equals(code)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증 코드가 올바르지 않습니다.");
        }

        pending.markVerified(Instant.now().plus(VERIFIED_TTL));
    }

    /** 3단계 — 이메일 인증이 이미 끝나있어야(2단계 통과) 실제 계정을 만들고 JWT를 발급한다. */
    @Transactional
    public String completeSignup(String email, String password, String passwordConfirm) {
        if (!password.equals(passwordConfirm)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "비밀번호가 일치하지 않습니다.");
        }

        EmailVerificationCode pending = verificationCodeRepository.findByEmail(email)
                .filter(EmailVerificationCode::isVerified)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "이메일 인증을 먼저 완료해주세요."));

        if (pending.isExpired()) {
            verificationCodeRepository.delete(pending);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증이 만료되었습니다. 처음부터 다시 진행해주세요.");
        }

        String passwordHash = passwordEncoder.encode(password);
        User user = userRepository.findByEmail(email)
                .map(existing -> {
                    // 구글/애플로만 가입된 계정 — 새 계정을 만들지 않고 그 계정에 비밀번호만 추가한다
                    // (계정 분리 방지, 이메일 unique 제약과도 맞음).
                    existing.linkPassword(passwordHash);
                    return existing;
                })
                .orElseGet(() -> {
                    // 자체 로그인 가입엔 별도 이름 입력을 받지 않아서, 이메일 앞부분을 임시 표시 이름으로 쓴다.
                    String name = email.substring(0, email.indexOf('@'));
                    return userRepository.save(new User(email, name, null, null, null, passwordHash));
                });

        verificationCodeRepository.delete(pending);

        return jwtProvider.generate(user.getId(), user.getEmail(), user.getRole().name());
    }

    public String login(String email, String password) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."));

        if (user.getPasswordHash() == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다.");
        }

        return jwtProvider.generate(user.getId(), user.getEmail(), user.getRole().name());
    }

    private static String generateCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }
}
