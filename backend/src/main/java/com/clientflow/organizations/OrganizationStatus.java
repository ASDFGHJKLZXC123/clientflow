package com.clientflow.organizations;

/**
 * Lifecycle state of an {@link Organization}. Mirrors the CHECK constraint on
 * {@code organizations.status} in the V1 schema.
 */
public enum OrganizationStatus {
    ACTIVE,
    ARCHIVED
}
