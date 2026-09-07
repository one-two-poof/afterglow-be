package com.afterglow.service;

import com.afterglow.domain.User;
import com.afterglow.repository.UserRepository;
import com.afterglow.security.JwtProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EmailAuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;

    public EmailAuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtProvider jwtProvider) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtProvider = jwtProvider;
    }

    @Transactional
    public String signup(String email, String password, String passwordConfirm) {
        if (!password.equals(passwordConfirm)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "비밀번호가 일치하지 않습니다.");
        }

        String passwordHash = passwordEncoder.encode(password);
        User user = userRepository.findByEmail(email)
                .map(existing -> {
                    if (existing.getPasswordHash() != null) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 가입된 이메일입니다.");
                    }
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
}
