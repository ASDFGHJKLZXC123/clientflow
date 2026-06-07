package com.clientflow.users;

/**
 * Lifecycle state of a {@link UserAccount}. Mirrors the CHECK constraint on
 * {@code users.status} in the V1 schema.
 */
public enum UserStatus {
    ACTIVE,
    INVITED,
    DISABLED
}
