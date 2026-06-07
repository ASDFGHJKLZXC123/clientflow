package com.clientflow.tickets;

/**
 * Urgency of a {@link Ticket}. Mirrors the CHECK constraint on
 * {@code tickets.priority} in the V1 schema.
 */
public enum TicketPriority {
    LOW,
    MEDIUM,
    HIGH,
    URGENT
}
