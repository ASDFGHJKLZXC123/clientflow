package com.clientflow.reports;

import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.notifications.NotificationEventType;
import com.clientflow.notifications.NotificationService;
import com.clientflow.reports.dto.GenerateReportRequest;
import com.clientflow.reports.dto.WeeklyReportResponse;
import com.clientflow.tickets.CommentVisibility;
import com.clientflow.tickets.Ticket;
import com.clientflow.tickets.TicketComment;
import com.clientflow.tickets.TicketCommentRepository;
import com.clientflow.tickets.TicketRepository;
import com.clientflow.tickets.TicketStatus;
import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import com.clientflow.users.UserRole;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class WeeklyReportService {

    private final WeeklyReportRepository reports;
    private final TicketRepository tickets;
    private final TicketCommentRepository comments;
    private final UserAccountRepository users;
    private final NotificationService notifications;

    public WeeklyReportService(
            WeeklyReportRepository reports,
            TicketRepository tickets,
            TicketCommentRepository comments,
            UserAccountRepository users,
            NotificationService notifications) {
        this.reports = reports;
        this.tickets = tickets;
        this.comments = comments;
        this.users = users;
        this.notifications = notifications;
    }

    public WeeklyReportResponse generate(AuthenticatedUser principal, GenerateReportRequest request) {
        requireManagerOrStaff(principal);

        UserAccount client = users.findWithOrganizationById(request.clientId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Client not found"));

        // PLATFORM_ADMIN may generate for any org client; MANAGER/STAFF must match their own org.
        if (principal.role() != UserRole.PLATFORM_ADMIN
                && !client.getOrganization().getId().equals(principal.organizationId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        if (client.getRole() != UserRole.CLIENT_USER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected user is not a client");
        }
        if (request.periodEnd().isBefore(request.periodStart())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "periodEnd must not be before periodStart");
        }

        UserAccount generator = users.findWithOrganizationById(principal.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        Instant start = request.periodStart().atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end   = request.periodEnd().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        List<Ticket> orgTickets = tickets.findByOrganization_IdAndClient_IdOrderByCreatedAtDesc(
                client.getOrganization().getId(), client.getId());

        String markdown = buildMarkdown(client, request, orgTickets, start, end);

        WeeklyReport report = new WeeklyReport();
        report.setId(UUID.randomUUID());
        report.setOrganization(client.getOrganization());
        report.setClient(client);
        report.setGeneratedBy(generator);
        report.setPeriodStart(request.periodStart());
        report.setPeriodEnd(request.periodEnd());
        report.setTitle("Weekly Status Report — " + client.getOrganization().getName());
        report.setContentMarkdown(markdown);

        WeeklyReport saved = reports.save(report);
        notifications.enqueue(client.getOrganization(), NotificationEventType.WEEKLY_REPORT_GENERATED,
                client.getId(), null, saved.getId(), saved.getTitle());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<WeeklyReportResponse> list(AuthenticatedUser principal) {
        requireManagerOrStaff(principal);
        List<WeeklyReport> result = switch (principal.role()) {
            case PLATFORM_ADMIN -> reports.findAllByOrderByCreatedAtDesc();
            case COMPANY_MANAGER, STAFF ->
                    reports.findByOrganization_IdOrderByCreatedAtDesc(principal.organizationId());
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        };
        return result.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public WeeklyReportResponse getById(AuthenticatedUser principal, UUID id) {
        requireManagerOrStaff(principal);
        WeeklyReport report = reports.findWithDetailsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found"));
        if (principal.role() != UserRole.PLATFORM_ADMIN
                && !report.getOrganization().getId().equals(principal.organizationId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        return toResponse(report);
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private void requireManagerOrStaff(AuthenticatedUser principal) {
        if (principal.role() == UserRole.CLIENT_USER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Clients cannot access reports");
        }
    }

    private String buildMarkdown(
            UserAccount client,
            GenerateReportRequest request,
            List<Ticket> orgTickets,
            Instant start,
            Instant end) {

        List<Ticket> resolved   = orgTickets.stream()
                .filter(t -> t.getStatus() == TicketStatus.RESOLVED || t.getStatus() == TicketStatus.CLOSED)
                .filter(t -> t.getUpdatedAt() != null && !t.getUpdatedAt().isBefore(start) && t.getUpdatedAt().isBefore(end))
                .toList();

        List<Ticket> inProgress = orgTickets.stream()
                .filter(t -> t.getStatus() == TicketStatus.IN_PROGRESS
                        || t.getStatus() == TicketStatus.ASSIGNED
                        || t.getStatus() == TicketStatus.READY_FOR_REVIEW)
                .toList();

        List<Ticket> blocked = orgTickets.stream()
                .filter(t -> t.getStatus() == TicketStatus.BLOCKED)
                .toList();

        List<Ticket> waitingOnClient = orgTickets.stream()
                .filter(t -> t.getStatus() == TicketStatus.WAITING_ON_CLIENT)
                .toList();

        StringBuilder sb = new StringBuilder();
        sb.append("# Weekly Status Report — ").append(client.getOrganization().getName()).append("\n\n");
        sb.append("**Period:** ").append(request.periodStart()).append(" to ").append(request.periodEnd()).append("\n\n");

        appendSection(sb, "## Resolved This Week", resolved);
        appendSection(sb, "## In Progress", inProgress);
        appendSection(sb, "## Blocked", blocked);
        appendSection(sb, "## Waiting on Client", waitingOnClient);

        sb.append("## Next Steps\n");
        List<String> nextSteps = buildNextSteps(orgTickets, start, end);
        if (nextSteps.isEmpty()) {
            sb.append("- No specific next steps identified.\n");
        } else {
            nextSteps.forEach(step -> sb.append("- ").append(step).append("\n"));
        }

        return sb.toString();
    }

    private void appendSection(StringBuilder sb, String heading, List<Ticket> ticketList) {
        sb.append(heading).append("\n");
        if (ticketList.isEmpty()) {
            sb.append("- No tickets in this category.\n");
        } else {
            ticketList.forEach(t -> sb.append("- ").append(t.getTitle()).append("\n"));
        }
        sb.append("\n");
    }

    /**
     * Collects CLIENT_VISIBLE comments created within the period as next-step bullets.
     * INTERNAL comments are never included.
     */
    private List<String> buildNextSteps(List<Ticket> orgTickets, Instant start, Instant end) {
        return orgTickets.stream()
                .flatMap(t -> comments
                        .findByTicketIdAndVisibilityWithAuthor(t.getId(), CommentVisibility.CLIENT_VISIBLE)
                        .stream())
                .filter(c -> !c.getCreatedAt().isBefore(start) && c.getCreatedAt().isBefore(end))
                .map(TicketComment::getBody)
                .toList();
    }

    private WeeklyReportResponse toResponse(WeeklyReport r) {
        return new WeeklyReportResponse(
                r.getId(),
                r.getOrganization().getId(),
                r.getOrganization().getName(),
                r.getClient().getId(),
                r.getClient().getFullName(),
                r.getGeneratedBy().getId(),
                r.getGeneratedBy().getFullName(),
                r.getPeriodStart(),
                r.getPeriodEnd(),
                r.getTitle(),
                r.getContentMarkdown(),
                r.getCreatedAt(),
                r.getUpdatedAt());
    }
}
