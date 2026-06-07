package com.clientflow.auth;

/**
 * Successful login payload: the signed JWT plus the profile of the authenticated
 * user. {@code tokenType} is the scheme clients prepend in the Authorization
 * header (e.g. {@code Bearer <token>}).
 */
public record LoginResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        AuthUserProfile user) {
}
