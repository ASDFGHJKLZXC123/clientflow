package com.clientflow.tickets;

import static org.assertj.core.api.Assertions.assertThat;

import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.organizations.Organization;
import com.clientflow.organizations.OrganizationRepository;
import com.clientflow.organizations.OrganizationStatus;
import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import com.clientflow.users.UserRole;
import com.clientflow.users.UserStatus;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Phase 1.3: resolved_at is stamped once when a ticket transitions into RESOLVED
 * and is preserved through the RESOLVED -> CLOSED transition.
 */
@SpringBootTest
@ActiveProfiles("test")
class TicketResolvedAtTest {

    private static final Instant SEED_TIME = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired private TicketService ticketService;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private OrganizationRepository organizations;
    @Autowired private UserAccountRepository users;

    private Organization org;
    private UserAccount manager;
    private UserAccount staff;
    private UserAccount client;
    private UUID ticketId;

    @BeforeEach
    void seed() {
        org = organizations.save(newOrg("Acme Resolved", "acme-resolved"));
        manager = users.save(newUser(org, "manager@resolved.test", "Manager", UserRole.COMPANY_MANAGER));
        staff = users.save(newUser(org, "staff@resolved.test", "Staff", UserRole.STAFF));
        client = users.save(newUser(org, "client@resolved.test", "Client", UserRole.CLIENT_USER));

        Ticket t = BeanUtils.instantiateClass(Ticket.class);
        t.setId(UUID.randomUUID());
        t.setOrganization(org);
        t.setClient(client);
        t.setAssignee(staff);
        t.setTitle("Lifecycle ticket");
        t.setDescription("desc");
        t.setCategory(TicketCategory.BUG);
        t.setPriority(TicketPriority.MEDIUM);
        // Start already at READY_FOR_REVIEW so we exercise the RESOLVED + CLOSED hops directly.
        t.setStatus(TicketStatus.READY_FOR_REVIEW);
        t.setSlaStatus(TicketSlaStatus.ON_TRACK);
        t.setFirstResponseDueAt(SEED_TIME.plusSeconds(3600));
        t.setResolutionDueAt(SEED_TIME.plusSeconds(3 * 24 * 3600));
        ticketId = ticketRepository.save(t).getId();
    }

    @AfterEach
    void cleanup() {
        ticketRepository.deleteAll();
        users.deleteAll();
        organizations.deleteAll();
    }

    @Test
    void resolvedAtIsStampedOnResolveAndPreservedOnClose() {
        AuthenticatedUser mgr = new AuthenticatedUser(
                manager.getId(), org.getId(), manager.getEmail(), manager.getFullName(),
                UserRole.COMPANY_MANAGER);

        // Before resolving, resolved_at is null.
        assertThat(ticketRepository.findById(ticketId).orElseThrow().getResolvedAt()).isNull();

        // READY_FOR_REVIEW -> RESOLVED stamps resolved_at.
        ticketService.transitionStatus(mgr, ticketId, TicketStatus.RESOLVED);
        Instant stamped = ticketRepository.findById(ticketId).orElseThrow().getResolvedAt();
        assertThat(stamped).as("resolved_at must be stamped when entering RESOLVED").isNotNull();

        // RESOLVED -> CLOSED preserves the same resolved_at (not re-stamped, not cleared).
        ticketService.transitionStatus(mgr, ticketId, TicketStatus.CLOSED);
        Ticket closed = ticketRepository.findById(ticketId).orElseThrow();
        assertThat(closed.getStatus()).isEqualTo(TicketStatus.CLOSED);
        assertThat(closed.getResolvedAt())
                .as("resolved_at must be preserved through RESOLVED -> CLOSED")
                .isEqualTo(stamped);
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
