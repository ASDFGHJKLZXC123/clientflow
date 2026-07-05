package com.clientflow.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.organizations.Organization;
import com.clientflow.tickets.SlaService;
import com.clientflow.tickets.Ticket;
import com.clientflow.tickets.TicketCategory;
import com.clientflow.tickets.TicketPriority;
import com.clientflow.tickets.TicketRepository;
import com.clientflow.tickets.TicketStatus;
import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import com.clientflow.users.UserRole;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;

/**
 * Unit tests for {@link DashboardService} using mocked repositories and a fixed
 * clock — no Spring context.
 *
 * <p>Regression coverage for Phase 1.1: {@code activity()} previously sorted with
 * {@code (a,b) -> b.getUpdatedAt().compareTo(a.getUpdatedAt())}, which throws an
 * NPE when any ticket has a null {@code updatedAt}. The null-safe comparator must
 * not throw and must sort null-timestamp tickets last.
 */
class DashboardServiceTest {

    private static final Instant NOW = Instant.parse("2026-06-07T12:00:00Z");
    private final Clock fixedClock = Clock.fixed(NOW, ZoneOffset.UTC);

    private final TicketRepository tickets = mock(TicketRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final SlaService slaService = new SlaService(fixedClock);
    private final DashboardService service =
            new DashboardService(tickets, users, slaService, fixedClock);

    @Test
    void activityDoesNotThrowWhenUpdatedAtIsNull() {
        Organization org = org("Acme", UUID.randomUUID());
        UserAccount client = user(org, "Client", UserRole.CLIENT_USER);

        Ticket withTimestamp = ticket(org, client, "Has timestamp", Instant.parse("2026-06-01T00:00:00Z"));
        Ticket nullTimestamp = ticket(org, client, "Null timestamp", null);

        AuthenticatedUser principal = new AuthenticatedUser(
                UUID.randomUUID(), org.getId(), "mgr@acme.test", "Manager", UserRole.COMPANY_MANAGER);
        when(tickets.findByOrganization_IdOrderByCreatedAtDesc(org.getId()))
                .thenReturn(List.of(nullTimestamp, withTimestamp));

        // Before the fix this threw NPE on the null updatedAt; now it must not.
        assertThatCode(() -> service.activity(principal, 10)).doesNotThrowAnyException();

        List<DashboardActivityRow> rows = service.activity(principal, 10);

        // Both rows returned, and the null-timestamp ticket sorts LAST.
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).title()).isEqualTo("Has timestamp");
        assertThat(rows.get(1).title()).isEqualTo("Null timestamp");
    }

    private Organization org(String name, UUID id) {
        Organization o = BeanUtils.instantiateClass(Organization.class);
        o.setId(id);
        o.setName(name);
        o.setSlug(name.toLowerCase());
        return o;
    }

    private UserAccount user(Organization org, String name, UserRole role) {
        UserAccount u = BeanUtils.instantiateClass(UserAccount.class);
        u.setId(UUID.randomUUID());
        u.setOrganization(org);
        u.setEmail(name.toLowerCase() + "@acme.test");
        u.setFullName(name);
        u.setRole(role);
        return u;
    }

    private Ticket ticket(Organization org, UserAccount client, String title, Instant updatedAt) {
        Ticket t = BeanUtils.instantiateClass(Ticket.class);
        t.setId(UUID.randomUUID());
        t.setOrganization(org);
        t.setClient(client);
        t.setTitle(title);
        t.setCategory(TicketCategory.BUG);
        t.setPriority(TicketPriority.MEDIUM);
        t.setStatus(TicketStatus.IN_PROGRESS);
        t.setResolutionDueAt(NOW.plusSeconds(3600 * 24));
        t.setUpdatedAt(updatedAt);
        return t;
    }
}
