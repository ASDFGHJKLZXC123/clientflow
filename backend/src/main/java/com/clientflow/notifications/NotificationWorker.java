package com.clientflow.notifications;

import com.clientflow.tickets.SlaService;
import com.clientflow.tickets.Ticket;
import com.clientflow.tickets.TicketRepository;
import com.clientflow.tickets.TicketSlaStatus;
import com.clientflow.tickets.TicketStatus;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class NotificationWorker {

    private static final Set<TicketStatus> TERMINAL_STATUSES =
            EnumSet.of(TicketStatus.RESOLVED, TicketStatus.CLOSED);

    private final NotificationJobRepository jobs;
    private final TicketRepository tickets;
    private final SlaService slaService;
    private final NotificationService notificationService;

    @Value("${app.scheduling.enabled:true}")
    private boolean schedulingEnabled;

    public NotificationWorker(NotificationJobRepository jobs,
                              TicketRepository tickets,
                              SlaService slaService,
                              NotificationService notificationService) {
        this.jobs = jobs;
        this.tickets = tickets;
        this.slaService = slaService;
        this.notificationService = notificationService;
    }

    /** Simulates email delivery and scans for overdue tickets. */
    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void processJobs() {
        if (!schedulingEnabled) {
            return;
        }
        markPendingJobsSent();
        scanOverdueTickets();
    }

    /** Marks all PENDING jobs SENT. Safe to call directly from tests. */
    @Transactional
    public void markPendingJobsSent() {
        List<NotificationJob> pending = jobs.findByStatusOrderByCreatedAtDesc(NotificationStatus.PENDING);
        for (NotificationJob job : pending) {
            job.setStatus(NotificationStatus.SENT);
            jobs.save(job);
        }
    }

    /**
     * Scans open tickets and enqueues TICKET_OVERDUE for each newly overdue ticket.
     * Skips tickets that already have a TICKET_OVERDUE job to avoid duplicates.
     * Safe to call directly from tests.
     */
    @Transactional
    public void scanOverdueTickets() {
        Instant now = Instant.now();
        List<Ticket> openTickets = tickets.findByStatusNotIn(TERMINAL_STATUSES);
        for (Ticket ticket : openTickets) {
            if (slaService.computeStatus(ticket, now) == TicketSlaStatus.OVERDUE
                    && !jobs.existsByEventTypeAndTicketId(NotificationEventType.TICKET_OVERDUE, ticket.getId())) {
                notificationService.enqueue(
                        ticket.getOrganization(),
                        NotificationEventType.TICKET_OVERDUE,
                        null,
                        ticket.getId(),
                        null,
                        ticket.getTitle());
            }
        }
    }
}
