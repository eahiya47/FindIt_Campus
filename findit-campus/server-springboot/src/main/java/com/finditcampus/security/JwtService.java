package com.finditcampus.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

@Service
public class JwtService {

    private static final Base64.Encoder B64_ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_DEC = Base64.getUrlDecoder();
    private static final long EXPIRY_SECONDS = 7L * 24 * 60 * 60;

    private final byte[] secretBytes;
    private final ObjectMapper objectMapper;

    public JwtService(@Value("${app.jwt.secret}") String secret, ObjectMapper objectMapper) {
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.objectMapper = objectMapper;
    }

    public String signToken(Long userId, String email) {
        long now = Instant.now().getEpochSecond();
        Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
        Map<String, Object> payload = Map.of(
            "id", userId,
            "email", email,
            "iat", now,
            "exp", now + EXPIRY_SECONDS
        );

        String headerPart = B64_ENC.encodeToString(objectMapper.writeValueAsBytes(header));
        String payloadPart = B64_ENC.encodeToString(objectMapper.writeValueAsBytes(payload));
        String signingInput = headerPart + "." + payloadPart;
        String sigPart = B64_ENC.encodeToString(hmacSha256(signingInput));
        return signingInput + "." + sigPart;
    }

    @SuppressWarnings("unchecked")
    public AuthUser verifyToken(String token) {
        if (token == null || token.isBlank()) return null;
        String[] parts = token.split("\\.");
        if (parts.length != 3) return null;

        try {
            String signingInput = parts[0] + "." + parts[1];
            byte[] expectedSig = hmacSha256(signingInput);
            byte[] actualSig = B64_DEC.decode(parts[2]);
            if (!MessageDigest.isEqual(expectedSig, actualSig)) return null;

            byte[] payloadBytes = B64_DEC.decode(parts[1]);
            Map<String, Object> claims = objectMapper.readValue(payloadBytes, Map.class);

            Object expObj = claims.get("exp");
            if (!(expObj instanceof Number expNum)) return null;
            if (Instant.now().getEpochSecond() >= expNum.longValue()) return null;

            Object idObj = claims.get("id");
            Object emailObj = claims.get("email");
            if (!(idObj instanceof Number idNum) || !(emailObj instanceof String email)) return null;

            return new AuthUser(idNum.longValue(), email);
        } catch (Exception e) {
            return null;
        }
    }

    private byte[] hmacSha256(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 failed", e);
        }
    }
}
