package com.afterglow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Sign in with Apple 검증용. bundleId는 identityToken의 aud 클레임과 비교하는 값 —
 * 네이티브 iOS 플로우에서는 앱의 Bundle Identifier가 그대로 aud로 들어온다(Services ID 아님).
 */
@ConfigurationProperties(prefix = "apple")
public record AppleProperties(String bundleId) {
}
