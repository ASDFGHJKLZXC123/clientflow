package com.clientflow.tickets;

/**
 * Computed SLA health of a {@link Ticket}. Mirrors the CHECK constraint on
 * {@code tickets.sla_status} in the V4 migration.
 */
public enum TicketSlaStatus {
    ON_TRACK,
    DUE_SOON,
    OVERDUE,
    PAUSED_WAITING_ON_CLIENT,
    RESOLVED
}
