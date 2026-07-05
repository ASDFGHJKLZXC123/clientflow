package com.clientflow.tickets;

import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.notifications.NotificationEventType;
import com.clientflow.notifications.NotificationService;
import com.clientflow.tickets.dto.CreateTicketRequest;
import com.clientflow.tickets.dto.TicketResponse;
import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import com.clientflow.users.UserRole;
import com.clientflow.users.UserStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class TicketService {

    private final TicketRepository tickets;
    private final UserAccountRepository users;
    private final SlaService slaService;
    private final NotificationService notifications;
    private final Clock clock;

    public TicketService(TicketRepository tickets, UserAccountRepository users,
                         SlaService slaService, NotificationService notifications,
                         Clock clock) {
        this.tickets = tickets;
        this.users = users;
        this.slaService = slaService;
        this.notifications = notifications;
        this.clock = clock;
    }

    public TicketResponse createTicket(AuthenticatedUser principal, CreateTicketRequest request) {
        if (principal.role() == UserRole.PLATFORM_ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Platform admins cannot create tickets");
        }
        UserAccount client = users.findWithOrganizationById(principal.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        Ticket ticket = new Ticket();
        ticket.setId(UUID.randomUUID());
        ticket.setOrganization(client.getOrganization());
        ticket.setClient(client);
        ticket.setTitle(request.title());
        ticket.setDescription(request.description());
        ticket.setCategory(request.category());
        ticket.setPriority(request.priority());
        ticket.setStatus(TicketStatus.NEW);
        slaService.applyDeadlines(ticket);

        Ticket saved = tickets.save(ticket);
        notifications.enqueue(saved.getOrganization(), NotificationEventType.NEW_TICKET_SUBMITTED,
                saved.getClient().getId(), saved.getId(), null, saved.getTitle());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> listTickets(AuthenticatedUser principal) {
        List<Ticket> result = switch (principal.role()) {
            case PLATFORM_ADMIN -> tickets.findAllByOrderByCreatedAtDesc();
            case COMPANY_MANAGER, STAFF ->
                    tickets.findByOrganization_IdOrderByCreatedAtDesc(principal.organizationId());
            case CLIENT_USER -> tickets.findByOrganization_IdAndClient_IdOrderByCreatedAtDesc(
                    principal.organizationId(), principal.userId());
        };
        return result.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public TicketResponse getTicket(AuthenticatedUser principal, UUID id) {
        Ticket ticket = tickets.findWithDetailsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));
        checkVisibility(principal, ticket);
        return toResponse(ticket);
    }

    public TicketResponse assignTicket(AuthenticatedUser principal, UUID id, UUID assigneeId) {
        Ticket ticket = tickets.findWithDetailsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));

        switch (principal.role()) {
            case PLATFORM_ADMIN -> {}
            case COMPANY_MANAGER -> requireSameOrg(principal, ticket);
            case STAFF, CLIENT_USER ->
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }

        TicketStatus current = ticket.getStatus();
        if (current != TicketStatus.NEW && current != TicketStatus.TRIAGED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Can only assign tickets in NEW or TRIAGED status");
        }

        UserAccount assignee = users.findWithOrganizationById(assigneeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assignee not found"));

        if (!assignee.getOrganization().getId().equals(ticket.getOrganization().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Assignee must be in the same organization as the ticket");
        }
        if (assignee.getStatus() != UserStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assignee must be active");
        }
        if (assignee.getRole() != UserRole.STAFF && assignee.getRole() != UserRole.COMPANY_MANAGER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Assignee must be STAFF or COMPANY_MANAGER");
        }

        ticket.setAssignee(assignee);
        ticket.setStatus(TicketStatus.ASSIGNED);
        ticket.touch();
        Ticket saved = tickets.save(ticket);
        notifications.enqueue(saved.getOrganization(), NotificationEventType.TICKET_ASSIGNED,
                assignee.getId(), saved.getId(), null, saved.getTitle());
        return toResponse(saved);
    }

    public TicketResponse transitionStatus(AuthenticatedUser principal, UUID id, TicketStatus newStatus) {
        Ticket ticket = tickets.findWithDetailsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));

        switch (principal.role()) {
            case PLATFORM_ADMIN -> {}
            case COMPANY_MANAGER -> requireSameOrg(principal, ticket);
            case STAFF -> {
                requireSameOrg(principal, ticket);
                if (ticket.getAssignee() == null
                        || !ticket.getAssignee().getId().equals(principal.userId())) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "Staff may only update tickets assigned to them");
                }
            }
            case CLIENT_USER -> throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }

        if (!TicketStateMachine.isAllowed(ticket.getStatus(), newStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid transition: " + ticket.getStatus() + " -> " + newStatus);
        }

        ticket.setStatus(newStatus);
        // Stamp resolved_at once, on the transition INTO RESOLVED. The current
        // lifecycle only allows RESOLVED -> CLOSED out of RESOLVED, so resolved_at
        // is preserved on close (we only set it when entering RESOLVED, never clear
        // it). If a future reopen transition is added, null resolved_at when leaving
        // RESOLVED so a subsequent re-resolve stamps a fresh timestamp.
        if (newStatus == TicketStatus.RESOLVED) {
            ticket.setResolvedAt(Instant.now(clock));
        }
        slaService.recalculate(ticket);
        ticket.touch();
        Ticket saved = tickets.save(ticket);
        if (newStatus == TicketStatus.RESOLVED) {
            notifications.enqueue(saved.getOrganization(), NotificationEventType.TICKET_RESOLVED,
                    saved.getClient().getId(), saved.getId(), null, saved.getTitle());
        }
        return toResponse(saved);
    }

    private void requireSameOrg(AuthenticatedUser principal, Ticket ticket) {
        if (!ticket.getOrganization().getId().equals(principal.organizationId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }

    private void checkVisibility(AuthenticatedUser principal, Ticket ticket) {
        boolean visible = switch (principal.role()) {
            case PLATFORM_ADMIN -> true;
            case COMPANY_MANAGER, STAFF ->
                    ticket.getOrganization().getId().equals(principal.organizationId());
            case CLIENT_USER -> ticket.getOrganization().getId().equals(principal.organizationId())
                    && ticket.getClient().getId().equals(principal.userId());
        };
        if (!visible) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }

    private TicketResponse toResponse(Ticket ticket) {
        UserAccount assignee = ticket.getAssignee();
        // Re-evaluate SLA status at read time so due-soon/overdue reflect the current
        // clock even if no background scheduler has run since the last save. Compute
        // into a local var (do NOT call recalculate(), which sets the field on the
        // managed entity) so read-only GET/list paths issue no UPDATE on flush.
        TicketSlaStatus slaStatus = slaService.computeStatus(ticket, Instant.now(clock));
        return new TicketResponse(
                ticket.getId(),
                ticket.getOrganization().getId(),
                ticket.getOrganization().getName(),
                ticket.getClient().getId(),
                ticket.getClient().getFullName(),
                ticket.getClient().getEmail(),
                assignee != null ? assignee.getId() : null,
                assignee != null ? assignee.getFullName() : null,
                assignee != null ? assignee.getEmail() : null,
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getCategory(),
                ticket.getPriority(),
                ticket.getStatus(),
                slaStatus,
                ticket.getFirstResponseDueAt(),
                ticket.getResolutionDueAt(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt());
    }
}
