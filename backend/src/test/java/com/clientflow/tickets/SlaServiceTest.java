package com.clientflow.tickets;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for SlaService — no Spring context, fully deterministic via fixed Clock.
 */
class SlaServiceTest {

    private static final Instant NOW = Instant.parse("2026-06-07T12:00:00Z");

    private final Clock fixedClock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final SlaService sla = new SlaService(fixedClock);

    // ── applyDeadlines by priority ─────────────────────────────────────────────

    @Test
    void lowPriorityDeadlines() {
        Ticket t = ticketWithPriority(TicketPriority.LOW);
        sla.applyDeadlines(t);
        assertThat(t.getFirstResponseDueAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
        assertThat(t.getResolutionDueAt()).isEqualTo(NOW.plus(Duration.ofDays(5)));
        assertThat(t.getSlaStatus()).isEqualTo(TicketSlaStatus.ON_TRACK);
    }

    @Test
    void mediumPriorityDeadlines() {
        Ticket t = ticketWithPriority(TicketPriority.MEDIUM);
        sla.applyDeadlines(t);
        assertThat(t.getFirstResponseDueAt()).isEqualTo(NOW.plus(Duration.ofHours(8)));
        assertThat(t.getResolutionDueAt()).isEqualTo(NOW.plus(Duration.ofDays(3)));
    }

    @Test
    void highPriorityDeadlines() {
        Ticket t = ticketWithPriority(TicketPriority.HIGH);
        sla.applyDeadlines(t);
        assertThat(t.getFirstResponseDueAt()).isEqualTo(NOW.plus(Duration.ofHours(4)));
        assertThat(t.getResolutionDueAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
    }

    @Test
    void urgentPriorityDeadlines() {
        Ticket t = ticketWithPriority(TicketPriority.URGENT);
        sla.applyDeadlines(t);
        assertThat(t.getFirstResponseDueAt()).isEqualTo(NOW.plus(Duration.ofHours(1)));
        assertThat(t.getResolutionDueAt()).isEqualTo(NOW.plus(Duration.ofHours(8)));
    }

    // ── computeStatus rules ────────────────────────────────────────────────────

    @Test
    void onTrackWhenDeadlineFarFuture() {
        Ticket t = ticketInStatus(TicketStatus.IN_PROGRESS);
        t.setResolutionDueAt(NOW.plus(Duration.ofHours(10)));
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.ON_TRACK);
    }

    @Test
    void dueSoonWhenWithinFourHours() {
        Ticket t = ticketInStatus(TicketStatus.IN_PROGRESS);
        t.setResolutionDueAt(NOW.plus(Duration.ofHours(2)));
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.DUE_SOON);
    }

    @Test
    void dueSoonAtExactlyFourHourBoundary() {
        // Exactly 4 hours is NOT within the next 4 hours (boundary is exclusive on DUE_SOON side)
        Ticket t = ticketInStatus(TicketStatus.IN_PROGRESS);
        t.setResolutionDueAt(NOW.plus(SlaService.DUE_SOON_WINDOW));
        // resolutionDue == now + 4h  →  NOT before now+4h  →  ON_TRACK
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.ON_TRACK);
    }

    @Test
    void overdueWhenPastDeadline() {
        Ticket t = ticketInStatus(TicketStatus.IN_PROGRESS);
        t.setResolutionDueAt(NOW.minus(Duration.ofMinutes(1)));
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.OVERDUE);
    }

    @Test
    void waitingOnClientPausesSla() {
        Ticket t = ticketInStatus(TicketStatus.WAITING_ON_CLIENT);
        // even if deadline is in the past
        t.setResolutionDueAt(NOW.minus(Duration.ofHours(5)));
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.PAUSED_WAITING_ON_CLIENT);
    }

    @Test
    void resolvedStatusReturnsSlaResolved() {
        Ticket t = ticketInStatus(TicketStatus.RESOLVED);
        t.setResolutionDueAt(NOW.minus(Duration.ofHours(1)));
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.RESOLVED);
    }

    @Test
    void closedStatusReturnsSlaResolved() {
        Ticket t = ticketInStatus(TicketStatus.CLOSED);
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.RESOLVED);
    }

    @Test
    void nullDeadlineDefaultsToOnTrack() {
        Ticket t = ticketInStatus(TicketStatus.NEW);
        t.setResolutionDueAt(null);
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.ON_TRACK);
    }

    // ── first-response SLA ─────────────────────────────────────────────────────

    /*
     * isFirstResponsePending: NEW, TRIAGED, ASSIGNED → pending.
     * IN_PROGRESS and later → satisfied (first-response deadline ignored).
     */

    @Test
    void firstResponseOverdueInNewStatus() {
        Ticket t = ticketInStatus(TicketStatus.NEW);
        t.setFirstResponseDueAt(NOW.minus(Duration.ofMinutes(30)));
        t.setResolutionDueAt(NOW.plus(Duration.ofDays(3))); // resolution still far future
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.OVERDUE);
    }

    @Test
    void firstResponseOverdueInTriagedStatus() {
        Ticket t = ticketInStatus(TicketStatus.TRIAGED);
        t.setFirstResponseDueAt(NOW.minus(Duration.ofMinutes(1)));
        t.setResolutionDueAt(NOW.plus(Duration.ofDays(3)));
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.OVERDUE);
    }

    @Test
    void firstResponseOverdueInAssignedStatus() {
        Ticket t = ticketInStatus(TicketStatus.ASSIGNED);
        t.setFirstResponseDueAt(NOW.minus(Duration.ofMinutes(1)));
        t.setResolutionDueAt(NOW.plus(Duration.ofDays(3)));
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.OVERDUE);
    }

    @Test
    void firstResponseDueSoonInNewStatus() {
        Ticket t = ticketInStatus(TicketStatus.NEW);
        t.setFirstResponseDueAt(NOW.plus(Duration.ofHours(2)));
        t.setResolutionDueAt(NOW.plus(Duration.ofDays(3)));
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.DUE_SOON);
    }

    @Test
    void firstResponseDeadlineIgnoredOnceInProgress() {
        // First response is satisfied at IN_PROGRESS; an expired firstResponseDueAt is irrelevant.
        Ticket t = ticketInStatus(TicketStatus.IN_PROGRESS);
        t.setFirstResponseDueAt(NOW.minus(Duration.ofHours(1))); // would be OVERDUE if still pending
        t.setResolutionDueAt(NOW.plus(Duration.ofDays(3)));
        assertThat(sla.computeStatus(t, NOW)).isEqualTo(TicketSlaStatus.ON_TRACK);
    }

    @Test
    void firstResponsePendingHelper() {
        assertThat(SlaService.isFirstResponsePending(TicketStatus.NEW)).isTrue();
        assertThat(SlaService.isFirstResponsePending(TicketStatus.TRIAGED)).isTrue();
        assertThat(SlaService.isFirstResponsePending(TicketStatus.ASSIGNED)).isTrue();
        assertThat(SlaService.isFirstResponsePending(TicketStatus.IN_PROGRESS)).isFalse();
        assertThat(SlaService.isFirstResponsePending(TicketStatus.BLOCKED)).isFalse();
        assertThat(SlaService.isFirstResponsePending(TicketStatus.READY_FOR_REVIEW)).isFalse();
        assertThat(SlaService.isFirstResponsePending(TicketStatus.WAITING_ON_CLIENT)).isFalse();
        assertThat(SlaService.isFirstResponsePending(TicketStatus.RESOLVED)).isFalse();
        assertThat(SlaService.isFirstResponsePending(TicketStatus.CLOSED)).isFalse();
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private Ticket ticketWithPriority(TicketPriority priority) {
        Ticket t = new Ticket();
        t.setId(UUID.randomUUID());
        t.setPriority(priority);
        t.setStatus(TicketStatus.NEW);
        return t;
    }

    private Ticket ticketInStatus(TicketStatus status) {
        Ticket t = new Ticket();
        t.setId(UUID.randomUUID());
        t.setPriority(TicketPriority.MEDIUM);
        t.setStatus(status);
        return t;
    }
}
