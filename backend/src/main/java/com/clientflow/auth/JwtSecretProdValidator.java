package com.clientflow.auth;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Fail-fast guard against booting a production instance on an insecure JWT secret.
 *
 * <p>The default placeholder secret lives in {@link JwtProperties#DEFAULT_DEV_SECRET}
 * and {@code application.yml}, both inherited by the {@code prod} profile. Editing
 * {@code application-prod.yml} alone cannot remove that inheritance, so this
 * profile-scoped validator is the enforcement point: when the {@code prod} profile
 * is active it throws (aborting application startup) if the configured secret is the
 * known placeholder or shorter than {@link JwtProperties#MIN_SECRET_BYTES} bytes.
 *
 * <p>Active only under the {@code prod} profile — local/dev/test boots are
 * unaffected and keep using the development default.
 */
@Configuration
@Profile("prod")
public class JwtSecretProdValidator {

    private final JwtProperties properties;

    public JwtSecretProdValidator(JwtProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void validate() {
        String secret = properties.getSecret();

        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "clientflow.security.jwt.secret must be set under the 'prod' profile. "
                            + "Provide a strong value via the CLIENTFLOW_JWT_SECRET environment variable.");
        }

        if (JwtProperties.DEFAULT_DEV_SECRET.equals(secret)) {
            throw new IllegalStateException(
                    "Refusing to start with the development placeholder JWT secret under the 'prod' "
                            + "profile. Set CLIENTFLOW_JWT_SECRET to a strong, unique secret.");
        }

        int byteLength = secret.getBytes(StandardCharsets.UTF_8).length;
        if (byteLength < JwtProperties.MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "clientflow.security.jwt.secret is too short for HS256 under the 'prod' profile: "
                            + byteLength + " bytes; require at least " + JwtProperties.MIN_SECRET_BYTES + " bytes.");
        }
    }
}
