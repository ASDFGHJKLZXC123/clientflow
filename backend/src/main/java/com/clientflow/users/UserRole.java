package com.clientflow.users;

/**
 * Authorization role of a {@link UserAccount}. Mirrors the CHECK constraint on
 * {@code users.role} in the V1 schema.
 */
public enum UserRole {
    PLATFORM_ADMIN,
    COMPANY_MANAGER,
    STAFF,
    CLIENT_USER
}
