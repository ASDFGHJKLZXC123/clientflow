package com.clientflow.auth;

import com.clientflow.users.UserRole;
import java.util.UUID;

/**
 * Public-facing view of the authenticated user returned in login/me responses.
 * Carries identity and tenant context only — never any credential material.
 */
public record AuthUserProfile(
        UUID id,
        String email,
        String fullName,
        UserRole role,
        UUID organizationId,
        String organizationName) {
}
