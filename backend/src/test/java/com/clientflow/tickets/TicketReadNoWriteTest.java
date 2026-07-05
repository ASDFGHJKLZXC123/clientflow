package com.clientflow.tickets;

import static org.assertj.core.api.Assertions.assertThat;

import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.organizations.Organization;
import com.clientflow.organizations.OrganizationRepository;
import com.clientflow.organizations.OrganizationStatus;
import com.clientflow.tickets.dto.TicketResponse;
import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import com.clientflow.users.UserRole;
import com.clientflow.users.UserStatus;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Regression test for Phase 1.2: reading a ticket must NOT mutate the managed
 * entity's persisted {@code slaStatus}, and a GET must issue zero entity UPDATEs.
 *
 * <p>Before the fix, {@code TicketService.toResponse()} called
 * {@code slaService.recalculate(ticket)}, which set {@code Ticket.slaStatus} on
 * the managed entity inside a read-only transaction — producing a spurious
 * UPDATE on flush and drifting the stored value on every read. After the fix,
 * the read-time SLA is computed into a local variable and only placed in the DTO.
 */
@SpringBootTest
@ActiveProfiles("test")
class TicketReadNoWriteTest {

    @Autowired private TicketService ticketService;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private OrganizationRepository organizations;
    @Autowired private UserAccountRepository users;
    @Autowired private EntityManagerFactory entityManagerFactory;

    private static final Instant SEED_TIME = Instant.parse("2026-01-01T00:00:00Z");

    private Organization org;
    private UserAccount client;
    private UserAccount manager;
    private UUID ticketId;

    @BeforeEach
    void seed() {
        org = organizations.save(newOrg("Acme NoWrite", "acme-nowrite"));
        manager = users.save(newUser(org, "manager@nowrite.test", "Manager", UserRole.COMPANY_MANAGER));
        client = users.save(newUser(org, "client@nowrite.test", "Client", UserRole.CLIENT_USER));

        Ticket t = BeanUtils.instantiateClass(Ticket.class);
        t.setId(UUID.randomUUID());
        t.setOrganization(org);
        t.setClient(client);
        t.setTitle("Overdue-but-stored-ON_TRACK ticket");
        t.setDescription("desc");
        t.setCategory(TicketCategory.BUG);
        t.setPriority(TicketPriority.HIGH);
        t.setStatus(TicketStatus.NEW);
        // Deadlines long in the past → the CURRENT SLA is OVERDUE ...
        t.setFirstResponseDueAt(Instant.parse("2020-01-01T00:00:00Z"));
        t.setResolutionDueAt(Instant.parse("2020-01-02T00:00:00Z"));
        // ... but the STORED value is deliberately stale (ON_TRACK).
        t.setSlaStatus(TicketSlaStatus.ON_TRACK);
        ticketId = ticketRepository.save(t).getId();
    }

    @AfterEach
    void cleanup() {
        ticketRepository.deleteAll();
        users.deleteAll();
        organizations.deleteAll();
    }

    @Test
    void getComputesSlaInDtoWithoutMutatingStoredValue() {
        AuthenticatedUser principal = principalFor(manager, UserRole.COMPANY_MANAGER);

        TicketResponse response = ticketService.getTicket(principal, ticketId);

        // DTO reflects the current clock (deadlines in the past → OVERDUE).
        assertThat(response.slaStatus()).isEqualTo(TicketSlaStatus.OVERDUE);

        // The persisted entity's slaStatus is UNCHANGED (still the stale ON_TRACK).
        Ticket reloaded = ticketRepository.findById(ticketId).orElseThrow();
        assertThat(reloaded.getSlaStatus()).isEqualTo(TicketSlaStatus.ON_TRACK);
    }

    @Test
    void getTicketIssuesNoEntityUpdate() {
        AuthenticatedUser principal = principalFor(manager, UserRole.COMPANY_MANAGER);

        Statistics stats = entityManagerFactory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();

        ticketService.getTicket(principal, ticketId);

        assertThat(stats.getEntityUpdateCount())
                .as("a read-only GET must not trigger any entity UPDATE")
                .isZero();
    }

    @Test
    void listTicketsIssuesNoEntityUpdate() {
        AuthenticatedUser principal = principalFor(manager, UserRole.COMPANY_MANAGER);

        Statistics stats = entityManagerFactory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();

        ticketService.listTickets(principal);

        assertThat(stats.getEntityUpdateCount())
                .as("a read-only list must not trigger any entity UPDATE")
                .isZero();
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private AuthenticatedUser principalFor(UserAccount user, UserRole role) {
        return new AuthenticatedUser(user.getId(), org.getId(), user.getEmail(),
                user.getFullName(), role);
    }

    private Organization newOrg(String name, String slug) {
        Organization o = BeanUtils.instantiateClass(Organization.class);
        o.setId(UUID.randomUUID());
        o.setName(name);
        o.setSlug(slug);
        o.setStatus(OrganizationStatus.ACTIVE);
        o.setCreatedAt(SEED_TIME);
        o.setUpdatedAt(SEED_TIME);
        return o;
    }

    private UserAccount newUser(Organization o, String email, String fullName, UserRole role) {
        UserAccount user = BeanUtils.instantiateClass(UserAccount.class);
        user.setId(UUID.randomUUID());
        user.setOrganization(o);
        user.setEmail(email);
        user.setPasswordHash("x");
        user.setFullName(fullName);
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setCreatedAt(SEED_TIME);
        user.setUpdatedAt(SEED_TIME);
        return user;
    }
}
