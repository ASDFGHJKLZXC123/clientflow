package com.clientflow.tickets;

/**
 * Lifecycle state of a {@link Ticket}. Mirrors the CHECK constraint on
 * {@code tickets.status} in the V1 schema. Valid transitions between these
 * states are enforced by {@link TicketStateMachine}.
 */
public enum TicketStatus {
    NEW,
    TRIAGED,
    ASSIGNED,
    IN_PROGRESS,
    WAITING_ON_CLIENT,
    BLOCKED,
    READY_FOR_REVIEW,
    RESOLVED,
    CLOSED
}
