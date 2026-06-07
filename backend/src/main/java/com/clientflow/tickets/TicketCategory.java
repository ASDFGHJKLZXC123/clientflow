package com.clientflow.tickets;

/**
 * Classification of a {@link Ticket}. Mirrors the CHECK constraint on
 * {@code tickets.category} in the V1 schema.
 */
public enum TicketCategory {
    BUG,
    FEATURE_REQUEST,
    BILLING,
    SUPPORT,
    ONBOARDING,
    GENERAL
}
