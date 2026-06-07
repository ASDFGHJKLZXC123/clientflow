package com.clientflow.auth;

import com.clientflow.users.UserAccount;
import com.clientflow.users.UserRole;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

/**
 * Signs and validates compact JWTs (HS256) using only JDK primitives
 * ({@link Mac} for the signature, {@link Base64} URL encoding for the segments).
 * Claims are (de)serialized with Jackson, the project's standard JSON library.
 * No tokens, claims, or secrets are ever logged.
 */
@Service
public class JwtTokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final byte[] HEADER = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}"
            .getBytes(StandardCharsets.UTF_8);

    private final JwtProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
    private final Base64.Decoder decoder = Base64.getUrlDecoder();

    public JwtTokenService(JwtProperties properties) {
        this.properties = properties;
    }

    /** Builds a signed, compact JWT for the given account. */
    public String createToken(UserAccount user) {
        long exp = Instant.now().getEpochSecond() + properties.getExpirationSeconds();
        ObjectNode claims = objectMapper.createObjectNode();
        claims.put("sub", user.getId().toString());
        claims.put("email", user.getEmail());
        claims.put("name", user.getFullName());
        claims.put("role", user.getRole().name());
        claims.put("organizationId", user.getOrganization().getId().toString());
        claims.put("organizationName", user.getOrganization().getName());
        claims.put("exp", exp);

        String signingInput = encode(HEADER) + "." + encode(toJson(claims));
        return signingInput + "." + encode(sign(signingInput));
    }

    /**
     * Verifies the signature and expiry of a compact JWT and returns its
     * principal.
     *
     * @throws IllegalArgumentException if the token is missing, malformed, has an
     *                                  invalid signature, is expired, or carries
     *                                  unparseable claims
     */
    public AuthenticatedUser parseToken(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Token is missing");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Malformed token");
        }

        byte[] expectedSignature = sign(parts[0] + "." + parts[1]);
        byte[] providedSignature;
        byte[] payloadBytes;
        try {
            providedSignature = decoder.decode(parts[2]);
            payloadBytes = decoder.decode(parts[1]);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Malformed token encoding");
        }
        if (!MessageDigest.isEqual(expectedSignature, providedSignature)) {
            throw new IllegalArgumentException("Invalid token signature");
        }

        JsonNode claims;
        try {
            claims = objectMapper.readTree(payloadBytes);
        } catch (Exception e) {
            throw new IllegalArgumentException("Malformed token payload");
        }
        if (claims.path("exp").asLong() <= Instant.now().getEpochSecond()) {
            throw new IllegalArgumentException("Token has expired");
        }

        try {
            return new AuthenticatedUser(
                    UUID.fromString(claims.path("sub").asText()),
                    UUID.fromString(claims.path("organizationId").asText()),
                    claims.path("email").asText(),
                    claims.path("name").asText(),
                    UserRole.valueOf(claims.path("role").asText()));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid token claims");
        }
    }

    private byte[] sign(String signingInput) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(
                    properties.getSecret().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Unable to sign token", e);
        }
    }

    private byte[] toJson(ObjectNode node) {
        try {
            return objectMapper.writeValueAsBytes(node);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize token claims", e);
        }
    }

    private String encode(byte[] data) {
        return encoder.encodeToString(data);
    }
}
