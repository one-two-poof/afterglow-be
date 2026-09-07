package com.afterglow.security;

import com.afterglow.config.AppleProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * 애플이 서명한 identityToken(iOS ASAuthorizationAppleIDProvider가 발급) 검증.
 * 애플 공개키(JWKS, https://appleid.apple.com/auth/keys)로 서명을 확인하고 iss/aud/exp를 검사한다.
 * 웹 OAuth(Services ID + client secret JWT) 플로우는 안 씀 — 네이티브 앱은 이 방식이 훨씬 단순하다.
 */
@Component
public class AppleIdTokenVerifier {

    private static final String ISSUER = "https://appleid.apple.com";
    private static final Duration KEY_CACHE_TTL = Duration.ofHours(24);

    private final WebClient appleWebClient;
    private final AppleProperties appleProperties;
    private final ObjectMapper objectMapper;

    private volatile Map<String, PublicKey> cachedKeys = Map.of();
    private volatile Instant cachedAt = Instant.EPOCH;

    public AppleIdTokenVerifier(WebClient appleWebClient, AppleProperties appleProperties, ObjectMapper objectMapper) {
        this.appleWebClient = appleWebClient;
        this.appleProperties = appleProperties;
        this.objectMapper = objectMapper;
    }

    public record AppleClaims(String sub, String email) {
    }

    public AppleClaims verify(String identityToken) {
        String kid = extractKid(identityToken);
        PublicKey key = resolveKey(kid);

        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(identityToken)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            throw new IllegalArgumentException("invalid apple identity token", e);
        }

        if (!ISSUER.equals(claims.getIssuer())) {
            throw new IllegalArgumentException("unexpected apple token issuer: " + claims.getIssuer());
        }
        if (!appleProperties.bundleId().equals(claims.getAudience().stream().findFirst().orElse(null))) {
            throw new IllegalArgumentException("unexpected apple token audience: " + claims.getAudience());
        }

        return new AppleClaims(claims.getSubject(), claims.get("email", String.class));
    }

    private String extractKid(String identityToken) {
        String[] parts = identityToken.split("\\.");
        if (parts.length < 2) {
            throw new IllegalArgumentException("malformed apple identity token");
        }
        String headerJson = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
        try {
            JsonNode header = objectMapper.readTree(headerJson);
            JsonNode kid = header.get("kid");
            if (kid == null) {
                throw new IllegalArgumentException("apple identity token missing kid");
            }
            return kid.asText();
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("malformed apple identity token header", e);
        }
    }

    private PublicKey resolveKey(String kid) {
        Map<String, PublicKey> keys = cachedKeys;
        boolean stale = Duration.between(cachedAt, Instant.now()).compareTo(KEY_CACHE_TTL) > 0;
        if (stale || !keys.containsKey(kid)) {
            keys = fetchKeys();
            cachedKeys = keys;
            cachedAt = Instant.now();
        }
        PublicKey key = keys.get(kid);
        if (key == null) {
            throw new IllegalArgumentException("unknown apple signing key: " + kid);
        }
        return key;
    }

    private Map<String, PublicKey> fetchKeys() {
        JsonNode body = appleWebClient.get()
                .uri("/auth/keys")
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block();

        Map<String, PublicKey> keys = new ConcurrentHashMap<>();
        if (body != null && body.has("keys")) {
            for (JsonNode jwk : body.get("keys")) {
                keys.put(jwk.get("kid").asText(), toPublicKey(jwk));
            }
        }
        return keys;
    }

    private PublicKey toPublicKey(JsonNode jwk) {
        try {
            BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.get("n").asText()));
            BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.get("e").asText()));
            RSAPublicKeySpec spec = new RSAPublicKeySpec(modulus, exponent);
            return KeyFactory.getInstance("RSA").generatePublic(spec);
        } catch (Exception e) {
            throw new IllegalStateException("failed to parse apple JWK", e);
        }
    }
}
