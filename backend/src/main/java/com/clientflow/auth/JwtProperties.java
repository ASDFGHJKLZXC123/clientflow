package com.clientflow.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for {@link JwtTokenService}, bound from the
 * {@code clientflow.security.jwt} prefix. Defaults are local-development only and
 * are expected to be overridden via application.yml / environment in real
 * deployments.
 */
@ConfigurationProperties(prefix = "clientflow.security.jwt")
public class JwtProperties {

    /**
     * The local-development placeholder secret. Safe only for local Capstone use.
     * The prod-profile validator ({@link JwtSecretProdValidator}) rejects it so a
     * production instance cannot boot on this placeholder.
     */
    public static final String DEFAULT_DEV_SECRET =
            "change-me-local-development-secret-change-me-32b";

    /** Minimum acceptable secret length in bytes for HS256 (256-bit) signing. */
    public static final int MIN_SECRET_BYTES = 32;

    /** HMAC-SHA256 signing secret. Replace for any non-local environment. */
    private String secret = DEFAULT_DEV_SECRET;

    /** Token lifetime in seconds. Defaults to one hour. */
    private long expirationSeconds = 3600;

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public long getExpirationSeconds() {
        return expirationSeconds;
    }

    public void setExpirationSeconds(long expirationSeconds) {
        this.expirationSeconds = expirationSeconds;
    }
}
