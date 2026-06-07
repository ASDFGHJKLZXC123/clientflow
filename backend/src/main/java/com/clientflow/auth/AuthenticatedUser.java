package com.clientflow.auth;

import com.clientflow.users.UserRole;
import java.util.UUID;

/**
 * Immutable principal derived from a validated JWT. Carries the minimum identity
 * a request handler needs without exposing the underlying {@code UserAccount}
 * entity or any credential material.
 */
public record AuthenticatedUser(
        UUID userId,
        UUID organizationId,
        String email,
        String fullName,
        UserRole role) {
}
