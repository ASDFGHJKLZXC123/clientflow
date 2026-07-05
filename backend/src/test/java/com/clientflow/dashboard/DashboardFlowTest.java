package com.clientflow.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clientflow.organizations.Organization;
import com.clientflow.organizations.OrganizationRepository;
import com.clientflow.organizations.OrganizationStatus;
import com.clientflow.tickets.Ticket;
import com.clientflow.tickets.TicketPriority;
import com.clientflow.tickets.TicketRepository;
import com.clientflow.tickets.TicketSlaStatus;
import com.clientflow.tickets.TicketStatus;
import com.clientflow.tickets.TicketCategory;
import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import com.clientflow.users.UserRole;
import com.clientflow.users.UserStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DashboardFlowTest {

    private static final String PASSWORD = "Password123!";
    private static final Instant SEED_TIME = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizations;
    @Autowired private UserAccountRepository users;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbc;

    private Organization orgA;
    private Organization orgB;
    private Organization orgPlatform;
    private UserAccount managerA;
    private UserAccount staffA;
    private UserAccount clientA;
    private UserAccount clientB;
    private UserAccount platformAdmin;

    @BeforeEach
    void seed() {
        orgA        = organizations.save(newOrg("Acme Co",      "acme-dash"));
        orgB        = organizations.save(newOrg("Globex Inc",   "globex-dash"));
        orgPlatform = organizations.save(newOrg("Platform Org", "platform-dash"));

        managerA      = users.save(newUser(orgA,        "manager@acme.dash",   "Manager A",      UserRole.COMPANY_MANAGER));
        staffA        = users.save(newUser(orgA,        "staff@acme.dash",     "Staff A",        UserRole.STAFF));
        clientA       = users.save(newUser(orgA,        "client@acme.dash",    "Client A",       UserRole.CLIENT_USER));
        clientB       = users.save(newUser(orgB,        "client@globex.dash",  "Client B",       UserRole.CLIENT_USER));
        platformAdmin = users.save(newUser(orgPlatform, "admin@platform.dash", "Platform Admin", UserRole.PLATFORM_ADMIN));
    }

    @AfterEach
    void cleanup() {
        ticketRepository.deleteAll();
        users.deleteAll();
        organizations.deleteAll();
    }

    // ── summary ────────────────────────────────────────────────────────────────

    @Test
    void summaryReturnsOpenAndResolvedCounts() throws Exception {
        // 2 open tickets, 1 resolved — resolved updatedAt is old (not this week)
        saveTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);
        saveTicket(orgA, clientA, null, TicketStatus.IN_PROGRESS, TicketPriority.MEDIUM, SEED_TIME, SEED_TIME);
        saveTicket(orgA, clientA, null, TicketStatus.RESOLVED, TicketPriority.HIGH, SEED_TIME, SEED_TIME);

        String token = tokenFor("manager@acme.dash");
        mockMvc.perform(get("/api/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openTickets").value(2))
                .andExpect(jsonPath("$.resolvedThisWeek").value(0)); // SEED_TIME is old
    }

    @Test
    void summaryWaitingOnClient() throws Exception {
        saveTicket(orgA, clientA, null, TicketStatus.WAITING_ON_CLIENT, TicketPriority.LOW, SEED_TIME, SEED_TIME);
        saveTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);

        String token = tokenFor("manager@acme.dash");
        mockMvc.perform(get("/api/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.waitingOnClient").value(1))
                .andExpect(jsonPath("$.openTickets").value(2));
    }

    @Test
    void summaryOverdueTickets() throws Exception {
        Ticket t = buildTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.HIGH);
        t.setFirstResponseDueAt(Instant.parse("2020-01-01T00:00:00Z"));
        t.setResolutionDueAt(Instant.parse("2020-01-02T00:00:00Z"));
        saveWithTimestamps(t, SEED_TIME, SEED_TIME);

        saveTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);

        String token = tokenFor("manager@acme.dash");
        mockMvc.perform(get("/api/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overdueTickets").value(1))
                .andExpect(jsonPath("$.openTickets").value(2));
    }

    @Test
    void summaryDueToday() throws Exception {
        Instant startOfToday = Instant.now().atZone(ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.DAYS).toInstant();
        Instant dueThisAfternoon = startOfToday.plusSeconds(3600 * 14);

        Ticket t = buildTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.HIGH);
        t.setFirstResponseDueAt(dueThisAfternoon);
        t.setResolutionDueAt(dueThisAfternoon.plusSeconds(3600 * 8));
        saveWithTimestamps(t, SEED_TIME, SEED_TIME);

        String token = tokenFor("manager@acme.dash");
        mockMvc.perform(get("/api/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueToday").value(1));
    }

    @Test
    void summaryResolvedThisWeek() throws Exception {
        Instant now = Instant.now();
        // resolved recently (this week)
        saveTicket(orgA, clientA, null, TicketStatus.RESOLVED, TicketPriority.LOW, SEED_TIME, now);
        // resolved long ago (not this week)
        saveTicket(orgA, clientA, null, TicketStatus.RESOLVED, TicketPriority.LOW, SEED_TIME, SEED_TIME);

        String token = tokenFor("manager@acme.dash");
        mockMvc.perform(get("/api/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolvedThisWeek").value(1));
    }

    @Test
    void summaryAverageResolutionHours() throws Exception {
        // createdAt=base, updatedAt=base+4h => 4 hours resolution
        Instant base = Instant.parse("2024-01-01T00:00:00Z");
        Instant resolved = base.plusSeconds(4 * 3600);
        saveTicket(orgA, clientA, null, TicketStatus.RESOLVED, TicketPriority.LOW, base, resolved);

        String token = tokenFor("manager@acme.dash");
        MvcResult result = mockMvc.perform(get("/api/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("averageResolutionHours").asDouble()).isEqualTo(4.0);
    }

    @Test
    void averageResolutionHoursUsesResolvedAtNotUpdatedAt() throws Exception {
        // created=base, resolved 4h later. updatedAt is later still (a post-resolution
        // edit — e.g. a comment), which must NOT skew the resolution metric.
        Instant base = Instant.parse("2024-01-01T00:00:00Z");
        Instant resolved = base.plusSeconds(4 * 3600);
        Instant editedLater = base.plusSeconds(100 * 3600); // long after resolution

        Ticket t = buildTicket(orgA, clientA, null, TicketStatus.RESOLVED, TicketPriority.LOW);
        Ticket saved = ticketRepository.save(t);
        setTimestamps(saved.getId(), base, editedLater); // updatedAt drifted forward
        setResolvedAt(saved.getId(), resolved);          // resolved_at is the true resolution time

        String token = tokenFor("manager@acme.dash");
        MvcResult result = mockMvc.perform(get("/api/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        // 4.0 (from resolved_at), NOT 100.0 (from the drifted updatedAt).
        assertThat(body.get("averageResolutionHours").asDouble()).isEqualTo(4.0);
    }

    @Test
    void resolvedThisWeekUsesResolvedAtNotUpdatedAt() throws Exception {
        Instant now = Instant.now();
        // Resolved long ago (not this week), but updatedAt is recent (a later edit).
        // resolvedThisWeek must count 0, because resolution happened outside the week.
        Ticket t = buildTicket(orgA, clientA, null, TicketStatus.RESOLVED, TicketPriority.LOW);
        Ticket saved = ticketRepository.save(t);
        setTimestamps(saved.getId(), SEED_TIME, now); // updatedAt recent
        setResolvedAt(saved.getId(), SEED_TIME);      // resolved_at old

        String token = tokenFor("manager@acme.dash");
        mockMvc.perform(get("/api/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolvedThisWeek").value(0));
    }

    // ── role scoping ──────────────────────────────────────────────────────────

    @Test
    void managerOnlySeesOwnOrgSummary() throws Exception {
        saveTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);
        saveTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);
        saveTicket(orgB, clientB, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);

        String token = tokenFor("manager@acme.dash");
        mockMvc.perform(get("/api/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openTickets").value(2));
    }

    @Test
    void platformAdminSeesAllOrgsSummary() throws Exception {
        saveTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);
        saveTicket(orgB, clientB, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);

        String token = tokenFor("admin@platform.dash");
        mockMvc.perform(get("/api/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openTickets").value(2));
    }

    @Test
    void clientSeesSummaryOfOwnTicketsOnly() throws Exception {
        saveTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);
        saveTicket(orgA, clientA, null, TicketStatus.RESOLVED, TicketPriority.LOW, SEED_TIME, SEED_TIME);
        // another client's ticket in same org — should not appear
        UserAccount otherClient = users.save(newUser(orgA, "other@acme.dash", "Other Client", UserRole.CLIENT_USER));
        saveTicket(orgA, otherClient, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);

        String token = tokenFor("client@acme.dash");
        mockMvc.perform(get("/api/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openTickets").value(1));
        // cleanup handled by @AfterEach
    }

    // ── workload ──────────────────────────────────────────────────────────────

    @Test
    void workloadIncludesStaffOpenAndHighPriority() throws Exception {
        saveTicket(orgA, clientA, staffA, TicketStatus.IN_PROGRESS, TicketPriority.HIGH, SEED_TIME, SEED_TIME);
        saveTicket(orgA, clientA, staffA, TicketStatus.IN_PROGRESS, TicketPriority.LOW, SEED_TIME, SEED_TIME);

        String token = tokenFor("manager@acme.dash");
        MvcResult result = mockMvc.perform(get("/api/dashboard/workload")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode staffRow = findRowByEmail(body, "staff@acme.dash");
        assertThat(staffRow).isNotNull();
        assertThat(staffRow.get("openTickets").asLong()).isEqualTo(2);
        assertThat(staffRow.get("highPriorityTickets").asLong()).isEqualTo(1);
    }

    @Test
    void workloadOverdueCount() throws Exception {
        Ticket t = buildTicket(orgA, clientA, staffA, TicketStatus.NEW, TicketPriority.HIGH);
        t.setFirstResponseDueAt(Instant.parse("2020-01-01T00:00:00Z"));
        t.setResolutionDueAt(Instant.parse("2020-01-02T00:00:00Z"));
        saveWithTimestamps(t, SEED_TIME, SEED_TIME);

        String token = tokenFor("manager@acme.dash");
        MvcResult result = mockMvc.perform(get("/api/dashboard/workload")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode staffRow = findRowByEmail(body, "staff@acme.dash");
        assertThat(staffRow).isNotNull();
        assertThat(staffRow.get("overdueTickets").asLong()).isEqualTo(1);
    }

    @Test
    void workloadAverageResolutionHours() throws Exception {
        Instant base = Instant.parse("2024-01-01T00:00:00Z");
        Instant resolved = base.plusSeconds(6 * 3600);
        saveTicket(orgA, clientA, staffA, TicketStatus.RESOLVED, TicketPriority.LOW, base, resolved);

        String token = tokenFor("manager@acme.dash");
        MvcResult result = mockMvc.perform(get("/api/dashboard/workload")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode staffRow = findRowByEmail(body, "staff@acme.dash");
        assertThat(staffRow).isNotNull();
        assertThat(staffRow.get("averageResolutionHours").asDouble()).isEqualTo(6.0);
    }

    @Test
    void clientWorkloadReturnsEmptyList() throws Exception {
        String token = tokenFor("client@acme.dash");
        mockMvc.perform(get("/api/dashboard/workload")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void workloadManagerCrossOrgNotVisible() throws Exception {
        saveTicket(orgA, clientA, staffA, TicketStatus.IN_PROGRESS, TicketPriority.LOW, SEED_TIME, SEED_TIME);

        UserAccount staffB = users.save(newUser(orgB, "staff@globex.dash", "Staff B", UserRole.STAFF));
        saveTicket(orgB, clientB, staffB, TicketStatus.IN_PROGRESS, TicketPriority.LOW, SEED_TIME, SEED_TIME);

        String token = tokenFor("manager@acme.dash");
        MvcResult result = mockMvc.perform(get("/api/dashboard/workload")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(findRowByEmail(body, "staff@globex.dash")).isNull();
        // cleanup handled by @AfterEach
    }

    // ── activity ──────────────────────────────────────────────────────────────

    @Test
    void activityReturnsMostRecentFirst() throws Exception {
        Instant t1 = Instant.parse("2025-01-01T10:00:00Z");
        Instant t2 = Instant.parse("2025-01-01T12:00:00Z");
        Ticket older = saveTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, t1);
        Ticket newer = saveTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.HIGH, SEED_TIME, t2);

        String token = tokenFor("manager@acme.dash");
        MvcResult result = mockMvc.perform(get("/api/dashboard/activity")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get(0).get("id").asText()).isEqualTo(newer.getId().toString());
        assertThat(body.get(1).get("id").asText()).isEqualTo(older.getId().toString());
    }

    @Test
    void activityLimit10() throws Exception {
        for (int i = 0; i < 12; i++) {
            saveTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);
        }

        String token = tokenFor("manager@acme.dash");
        mockMvc.perform(get("/api/dashboard/activity")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10));
    }

    @Test
    void activityIncludesRequiredFields() throws Exception {
        Ticket t = saveTicket(orgA, clientA, staffA, TicketStatus.IN_PROGRESS, TicketPriority.HIGH, SEED_TIME, SEED_TIME);

        String token = tokenFor("manager@acme.dash");
        MvcResult result = mockMvc.perform(get("/api/dashboard/activity")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode row = body.get(0);
        assertThat(row.get("id").asText()).isEqualTo(t.getId().toString());
        assertThat(row.get("title").asText()).isNotBlank();
        assertThat(row.get("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(row.get("priority").asText()).isEqualTo("HIGH");
        assertThat(row.get("clientName").asText()).isEqualTo("Client A");
        assertThat(row.get("assigneeName").asText()).isEqualTo("Staff A");
        assertThat(row.get("updatedAt")).isNotNull();
    }

    @Test
    void activityClientSeesOnlyOwnTickets() throws Exception {
        saveTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);
        UserAccount other = users.save(newUser(orgA, "other2@acme.dash", "Other", UserRole.CLIENT_USER));
        saveTicket(orgA, other, null, TicketStatus.NEW, TicketPriority.LOW, SEED_TIME, SEED_TIME);

        String token = tokenFor("client@acme.dash");
        mockMvc.perform(get("/api/dashboard/activity")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        // cleanup handled by @AfterEach
    }

    @Test
    void activitySlaStatusComputedAtReadTime() throws Exception {
        Ticket t = buildTicket(orgA, clientA, null, TicketStatus.NEW, TicketPriority.HIGH);
        t.setFirstResponseDueAt(Instant.parse("2020-01-01T00:00:00Z"));
        t.setResolutionDueAt(Instant.parse("2020-01-02T00:00:00Z"));
        t.setSlaStatus(TicketSlaStatus.ON_TRACK); // stale stored value
        saveWithTimestamps(t, SEED_TIME, SEED_TIME);

        String token = tokenFor("manager@acme.dash");
        MvcResult result = mockMvc.perform(get("/api/dashboard/activity")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get(0).get("slaStatus").asText()).isEqualTo("OVERDUE");
    }

    @Test
    void unauthenticatedRequestReturns401() throws Exception {
        mockMvc.perform(get("/api/dashboard/summary"))
                .andExpect(status().isUnauthorized());
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private JsonNode findRowByEmail(JsonNode array, String email) {
        for (JsonNode node : array) {
            if (email.equals(node.get("email").asText())) return node;
        }
        return null;
    }

    /**
     * Saves a ticket and then patches created_at/updated_at via JDBC,
     * bypassing @PrePersist/@PreUpdate which always stamp now().
     *
     * <p>For terminal (RESOLVED/CLOSED) tickets this also seeds resolved_at from
     * the supplied updatedAt, matching the historical proxy so existing metric
     * assertions still hold; tests that need resolved_at to differ from updatedAt
     * use {@link #setResolvedAt}.
     */
    private Ticket saveTicket(Organization org, UserAccount client, UserAccount assignee,
                               TicketStatus status, TicketPriority priority,
                               Instant createdAt, Instant updatedAt) {
        Ticket t = buildTicket(org, client, assignee, status, priority);
        Ticket saved = ticketRepository.save(t);
        setTimestamps(saved.getId(), createdAt, updatedAt);
        saved.setCreatedAt(createdAt);
        saved.setUpdatedAt(updatedAt);
        if (status == TicketStatus.RESOLVED || status == TicketStatus.CLOSED) {
            setResolvedAt(saved.getId(), updatedAt);
            saved.setResolvedAt(updatedAt);
        }
        return saved;
    }

    private Ticket saveWithTimestamps(Ticket t, Instant createdAt, Instant updatedAt) {
        Ticket saved = ticketRepository.save(t);
        setTimestamps(saved.getId(), createdAt, updatedAt);
        saved.setCreatedAt(createdAt);
        saved.setUpdatedAt(updatedAt);
        return saved;
    }

    private void setTimestamps(UUID id, Instant createdAt, Instant updatedAt) {
        jdbc.update("UPDATE tickets SET created_at = ?, updated_at = ? WHERE id = ?",
                java.sql.Timestamp.from(createdAt),
                java.sql.Timestamp.from(updatedAt),
                id);
    }

    private void setResolvedAt(UUID id, Instant resolvedAt) {
        jdbc.update("UPDATE tickets SET resolved_at = ? WHERE id = ?",
                resolvedAt == null ? null : java.sql.Timestamp.from(resolvedAt),
                id);
    }

    private Ticket buildTicket(Organization org, UserAccount client, UserAccount assignee,
                                TicketStatus status, TicketPriority priority) {
        Ticket t = BeanUtils.instantiateClass(Ticket.class);
        t.setId(UUID.randomUUID());
        t.setOrganization(org);
        t.setClient(client);
        t.setAssignee(assignee);
        t.setTitle("Ticket " + UUID.randomUUID().toString().substring(0, 8));
        t.setDescription("desc");
        t.setCategory(TicketCategory.BUG);
        t.setPriority(priority);
        t.setStatus(status);
        t.setSlaStatus(TicketSlaStatus.ON_TRACK);
        // Default future deadlines — override in specific tests
        t.setFirstResponseDueAt(Instant.now().plusSeconds(3600 * 24));
        t.setResolutionDueAt(Instant.now().plusSeconds(3600 * 48));
        return t;
    }

    private String tokenFor(String email) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).get("token").asText();
    }

    private Organization newOrg(String name, String slug) {
        Organization org = BeanUtils.instantiateClass(Organization.class);
        org.setId(UUID.randomUUID());
        org.setName(name);
        org.setSlug(slug);
        org.setStatus(OrganizationStatus.ACTIVE);
        org.setCreatedAt(SEED_TIME);
        org.setUpdatedAt(SEED_TIME);
        return org;
    }

    private UserAccount newUser(Organization org, String email, String fullName, UserRole role) {
        UserAccount user = BeanUtils.instantiateClass(UserAccount.class);
        user.setId(UUID.randomUUID());
        user.setOrganization(org);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setFullName(fullName);
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setCreatedAt(SEED_TIME);
        user.setUpdatedAt(SEED_TIME);
        return user;
    }
}
