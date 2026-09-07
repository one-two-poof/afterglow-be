package com.afterglow.web.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * iOS 앱이 ASAuthorizationAppleIDProvider로 받은 identityToken을 그대로 담아 보낸다.
 * name은 애플이 최초 로그인 1회에만 내려주므로(이후 재로그인 시 클라이언트도 못 받음) 그때만 채워짐.
 */
public record AppleLoginRequest(
        @NotBlank String identityToken,
        String name) {
}
