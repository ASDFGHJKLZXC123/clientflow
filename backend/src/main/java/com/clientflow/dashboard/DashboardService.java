package com.clientflow.dashboard;

import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.tickets.SlaService;
import com.clientflow.tickets.Ticket;
import com.clientflow.tickets.TicketPriority;
import com.clientflow.tickets.TicketRepository;
import com.clientflow.tickets.TicketSlaStatus;
import com.clientflow.tickets.TicketStatus;
import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import com.clientflow.users.UserRole;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DashboardService {

    private static final List<TicketStatus> CLOSED_STATUSES =
            List.of(TicketStatus.RESOLVED, TicketStatus.CLOSED);
    private static final List<TicketPriority> HIGH_PRIORITIES =
            List.of(TicketPriority.HIGH, TicketPriority.URGENT);

    private final TicketRepository tickets;
    private final UserAccountRepository users;
    private final SlaService slaService;
    private final Clock clock;

    public DashboardService(TicketRepository tickets,
                            UserAccountRepository users,
                            SlaService slaService,
                            Clock clock) {
        this.tickets = tickets;
        this.users = users;
        this.slaService = slaService;
        this.clock = clock;
    }

    public DashboardSummaryResponse summary(AuthenticatedUser principal) {
        List<Ticket> scope = loadScope(principal);
        Instant now = Instant.now(clock);
        Instant dayStart = startOfDayUtc(now);
        Instant dayEnd = dayStart.plus(1, ChronoUnit.DAYS);
        Instant weekStart = startOfWeekUtc(now);

        long openTickets = 0;
        long overdueTickets = 0;
        long dueToday = 0;
        long waitingOnClient = 0;
        long resolvedThisWeek = 0;
        double totalResolutionHours = 0;
        long resolvedCount = 0;

        for (Ticket t : scope) {
            TicketStatus status = t.getStatus();
            TicketSlaStatus sla = slaService.computeStatus(t, now);

            if (!CLOSED_STATUSES.contains(status)) {
                openTickets++;
                if (sla == TicketSlaStatus.OVERDUE) overdueTickets++;
                if (status == TicketStatus.WAITING_ON_CLIENT) waitingOnClient++;
                Instant activeDue = activeDueAt(t);
                if (activeDue != null && !activeDue.isBefore(dayStart) && activeDue.isBefore(dayEnd)) {
                    dueToday++;
                }
            } else {
                // Use the stable resolved_at timestamp (not the mutable updatedAt
                // proxy) so post-resolution edits do not skew resolution metrics.
                Instant resolvedAt = t.getResolvedAt();
                if (resolvedAt != null && !resolvedAt.isBefore(weekStart)) {
                    resolvedThisWeek++;
                }
                if (t.getCreatedAt() != null && resolvedAt != null) {
                    totalResolutionHours += hoursBetween(t.getCreatedAt(), resolvedAt);
                    resolvedCount++;
                }
            }
        }

        Double avgHours = resolvedCount > 0 ? totalResolutionHours / resolvedCount : null;
        return new DashboardSummaryResponse(openTickets, overdueTickets, dueToday,
                waitingOnClient, resolvedThisWeek, avgHours);
    }

    public List<DashboardWorkloadRow> workload(AuthenticatedUser principal) {
        if (principal.role() == UserRole.CLIENT_USER) {
            return List.of();
        }

        List<Ticket> scope = loadScope(principal);
        Instant now = Instant.now(clock);

        // Collect assignee IDs that appear in scope tickets
        List<UserAccount> staffAccounts;
        if (principal.role() == UserRole.PLATFORM_ADMIN) {
            // All STAFF and COMPANY_MANAGER across all orgs - derive from tickets
            staffAccounts = extractAssignees(scope);
        } else {
            staffAccounts = users.findByOrganizationIdOrderByFullNameAsc(principal.organizationId())
                    .stream()
                    .filter(u -> u.getRole() == UserRole.STAFF || u.getRole() == UserRole.COMPANY_MANAGER)
                    .toList();
        }

        // Group tickets by assignee
        Map<UUID, List<Ticket>> byAssignee = scope.stream()
                .filter(t -> t.getAssignee() != null)
                .collect(Collectors.groupingBy(t -> t.getAssignee().getId()));

        List<DashboardWorkloadRow> rows = new ArrayList<>();
        for (UserAccount ua : staffAccounts) {
            List<Ticket> assigned = byAssignee.getOrDefault(ua.getId(), List.of());
            long open = 0, highPri = 0, overdue = 0;
            double totalHours = 0;
            long resolvedCount = 0;

            for (Ticket t : assigned) {
                TicketStatus status = t.getStatus();
                if (!CLOSED_STATUSES.contains(status)) {
                    open++;
                    if (HIGH_PRIORITIES.contains(t.getPriority())) highPri++;
                    if (slaService.computeStatus(t, now) == TicketSlaStatus.OVERDUE) overdue++;
                } else {
                    // Same resolved_at basis as summary() — stable against later edits.
                    Instant resolvedAt = t.getResolvedAt();
                    if (t.getCreatedAt() != null && resolvedAt != null) {
                        totalHours += hoursBetween(t.getCreatedAt(), resolvedAt);
                        resolvedCount++;
                    }
                }
            }

            Double avgHours = resolvedCount > 0 ? totalHours / resolvedCount : null;
            rows.add(new DashboardWorkloadRow(
                    ua.getId(), ua.getFullName(), ua.getEmail(), ua.getRole(),
                    open, highPri, overdue, avgHours));
        }
        return rows;
    }

    public List<DashboardActivityRow> activity(AuthenticatedUser principal) {
        return activity(principal, 10);
    }

    public List<DashboardActivityRow> activity(AuthenticatedUser principal, int limit) {
        List<Ticket> scope = loadScope(principal);
        Instant now = Instant.now(clock);

        return scope.stream()
                .sorted(Comparator.comparing(Ticket::getUpdatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(limit)
                .map(t -> {
                    TicketSlaStatus sla = slaService.computeStatus(t, now);
                    String assigneeName = t.getAssignee() != null ? t.getAssignee().getFullName() : null;
                    return new DashboardActivityRow(
                            t.getId(),
                            t.getTitle(),
                            t.getStatus(),
                            t.getPriority(),
                            sla,
                            t.getClient().getFullName(),
                            assigneeName,
                            t.getUpdatedAt(),
                            activeDueAt(t));
                })
                .toList();
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private List<Ticket> loadScope(AuthenticatedUser principal) {
        return switch (principal.role()) {
            case PLATFORM_ADMIN -> tickets.findAllByOrderByCreatedAtDesc();
            case COMPANY_MANAGER, STAFF ->
                    tickets.findByOrganization_IdOrderByCreatedAtDesc(principal.organizationId());
            case CLIENT_USER -> tickets.findByOrganization_IdAndClient_IdOrderByCreatedAtDesc(
                    principal.organizationId(), principal.userId());
        };
    }

    /** Active due date per Capstone 5 definition. */
    static Instant activeDueAt(Ticket t) {
        if (SlaService.isFirstResponsePending(t.getStatus())) {
            return t.getFirstResponseDueAt();
        }
        return t.getResolutionDueAt();
    }

    private static Instant startOfDayUtc(Instant now) {
        return now.atZone(ZoneOffset.UTC).truncatedTo(ChronoUnit.DAYS).toInstant();
    }

    private static Instant startOfWeekUtc(Instant now) {
        ZonedDateTime zdt = now.atZone(ZoneOffset.UTC);
        // ISO week starts Monday; dayOfWeek value: MON=1, SUN=7
        int daysFromMonday = zdt.getDayOfWeek().getValue() - 1;
        return zdt.truncatedTo(ChronoUnit.DAYS).minusDays(daysFromMonday).toInstant();
    }

    private static double hoursBetween(Instant start, Instant end) {
        return (double) ChronoUnit.SECONDS.between(start, end) / 3600.0;
    }

    /** For PLATFORM_ADMIN: extract unique assignees from ticket list (already loaded). */
    private static List<UserAccount> extractAssignees(List<Ticket> scope) {
        return scope.stream()
                .map(Ticket::getAssignee)
                .filter(a -> a != null)
                .filter(a -> a.getRole() == UserRole.STAFF || a.getRole() == UserRole.COMPANY_MANAGER)
                .collect(Collectors.toMap(UserAccount::getId, a -> a, (a, b) -> a))
                .values()
                .stream()
                .sorted((a, b) -> a.getFullName().compareTo(b.getFullName()))
                .toList();
    }
}
