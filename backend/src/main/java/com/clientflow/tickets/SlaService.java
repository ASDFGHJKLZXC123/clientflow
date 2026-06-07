package com.clientflow.tickets;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;

/**
 * Calculates SLA deadlines by priority and evaluates current SLA status.
 *
 * <p>Fixed priority rules:
 * <ul>
 *   <li>LOW    — first response +24 h, resolution +5 days
 *   <li>MEDIUM — first response +8 h,  resolution +3 days
 *   <li>HIGH   — first response +4 h,  resolution +24 h
 *   <li>URGENT — first response +1 h,  resolution +8 h
 * </ul>
 *
 * <p>DUE_SOON window: either the first-response or resolution deadline falls within the next 4 hours.
 */
@Service
public class SlaService {

    static final Duration DUE_SOON_WINDOW = Duration.ofHours(4);

    private final Clock clock;

    public SlaService(Clock clock) {
        this.clock = clock;
    }

    /** Stamps firstResponseDueAt, resolutionDueAt, and slaStatus on a new ticket. */
    public void applyDeadlines(Ticket ticket) {
        Instant now = Instant.now(clock);
        DeadlineOffsets offsets = offsetsFor(ticket.getPriority());
        ticket.setFirstResponseDueAt(now.plus(offsets.firstResponse()));
        ticket.setResolutionDueAt(now.plus(offsets.resolution()));
        ticket.setSlaStatus(TicketSlaStatus.ON_TRACK);
    }

    /**
     * Recalculates slaStatus based on the ticket's current status and deadlines.
     * Call this after any status transition.
     */
    public void recalculate(Ticket ticket) {
        ticket.setSlaStatus(computeStatus(ticket, Instant.now(clock)));
    }

    /**
     * Pure computation — visible for deterministic unit tests.
     *
     * <p>First-response SLA definition: first response is considered satisfied once the
     * ticket leaves the initial intake statuses (NEW, TRIAGED, ASSIGNED) and moves to a
     * status that indicates active staff engagement (IN_PROGRESS or later). Until that
     * point, {@code firstResponseDueAt} is evaluated alongside {@code resolutionDueAt};
     * whichever produces the worst outcome wins.
     */
    public TicketSlaStatus computeStatus(Ticket ticket, Instant now) {
        TicketStatus status = ticket.getStatus();
        if (status == TicketStatus.RESOLVED || status == TicketStatus.CLOSED) {
            return TicketSlaStatus.RESOLVED;
        }
        if (status == TicketStatus.WAITING_ON_CLIENT) {
            return TicketSlaStatus.PAUSED_WAITING_ON_CLIENT;
        }

        // Only apply first-response deadline while staff has not yet engaged.
        Instant firstResponseDue = isFirstResponsePending(status) ? ticket.getFirstResponseDueAt() : null;
        Instant resolutionDue = ticket.getResolutionDueAt();

        if (firstResponseDue == null && resolutionDue == null) {
            return TicketSlaStatus.ON_TRACK;
        }
        if (isAfter(now, firstResponseDue) || isAfter(now, resolutionDue)) {
            return TicketSlaStatus.OVERDUE;
        }
        if (isBefore(firstResponseDue, now.plus(DUE_SOON_WINDOW)) || isBefore(resolutionDue, now.plus(DUE_SOON_WINDOW))) {
            return TicketSlaStatus.DUE_SOON;
        }
        return TicketSlaStatus.ON_TRACK;
    }

    /**
     * Returns true while the ticket is in an initial intake status before any staff
     * engagement, meaning the first-response SLA clock is still running.
     */
    public static boolean isFirstResponsePending(TicketStatus status) {
        return status == TicketStatus.NEW
                || status == TicketStatus.TRIAGED
                || status == TicketStatus.ASSIGNED;
    }

    /** null-safe: returns true only when deadline is non-null and now is strictly after it. */
    private static boolean isAfter(Instant now, Instant deadline) {
        return deadline != null && now.isAfter(deadline);
    }

    /** null-safe: returns true only when deadline is non-null and strictly before limit. */
    private static boolean isBefore(Instant deadline, Instant limit) {
        return deadline != null && deadline.isBefore(limit);
    }

    private record DeadlineOffsets(Duration firstResponse, Duration resolution) {}

    private DeadlineOffsets offsetsFor(TicketPriority priority) {
        return switch (priority) {
            case LOW    -> new DeadlineOffsets(Duration.ofHours(24),  Duration.ofDays(5));
            case MEDIUM -> new DeadlineOffsets(Duration.ofHours(8),   Duration.ofDays(3));
            case HIGH   -> new DeadlineOffsets(Duration.ofHours(4),   Duration.ofHours(24));
            case URGENT -> new DeadlineOffsets(Duration.ofHours(1),   Duration.ofHours(8));
        };
    }
}
