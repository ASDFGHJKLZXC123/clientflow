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

    /** HMAC-SHA256 signing secret. Replace for any non-local environment. */
    private String secret = "change-me-local-development-secret-change-me-32b";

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
