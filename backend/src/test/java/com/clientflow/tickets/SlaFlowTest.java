package com.clientflow.tickets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clientflow.organizations.Organization;
import com.clientflow.organizations.OrganizationRepository;
import com.clientflow.organizations.OrganizationStatus;
import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import com.clientflow.users.UserRole;
import com.clientflow.users.UserStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SlaFlowTest {

    private static final String PASSWORD = "Password123!";
    private static final Instant SEED_TIME = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizations;
    @Autowired private UserAccountRepository users;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private SlaService slaService;

    private Organization org;
    private UserAccount manager;
    private UserAccount staff;
    private UserAccount client;

    @BeforeEach
    void seed() {
        org     = organizations.save(newOrg("SLA Org", "sla-org-tf"));
        manager = users.save(newUser(org, "sla-manager@acme.tf", "SLA Manager", UserRole.COMPANY_MANAGER));
        staff   = users.save(newUser(org, "sla-staff@acme.tf",   "SLA Staff",   UserRole.STAFF));
        client  = users.save(newUser(org, "sla-client@acme.tf",  "SLA Client",  UserRole.CLIENT_USER));
    }

    @AfterEach
    void cleanup() {
        ticketRepository.deleteAll();
        users.deleteAll();
        organizations.deleteAll();
    }

    @Test
    void newTicketReceivesSlaDeadlinesAndOnTrackStatus() throws Exception {
        // Use LOW priority (first response +24h, resolution +5d) so both deadlines are
        // well outside the 4-hour DUE_SOON window and the initial status is ON_TRACK.
        MvcResult result = createTicket("BUG", "LOW");
        var body = objectMapper.readTree(result.getResponse().getContentAsString());

        assertThat(body.get("slaStatus").asText()).isEqualTo("ON_TRACK");
        assertThat(body.get("firstResponseDueAt").asText()).isNotBlank();
        assertThat(body.get("resolutionDueAt").asText()).isNotBlank();

        // LOW: first response due in 24h, resolution in 5d — verify ordering
        Instant firstDue = Instant.parse(body.get("firstResponseDueAt").asText());
        Instant resDue   = Instant.parse(body.get("resolutionDueAt").asText());
        assertThat(firstDue).isBefore(resDue);
    }

    @Test
    void slaFieldsIncludedInGetAndList() throws Exception {
        MvcResult created = createTicket("SUPPORT", "MEDIUM");
        String ticketId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        String token = tokenFor("sla-manager@acme.tf");

        // GET /api/tickets/{id}
        mockMvc.perform(get("/api/tickets/{id}", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaStatus").exists())
                .andExpect(jsonPath("$.firstResponseDueAt").exists())
                .andExpect(jsonPath("$.resolutionDueAt").exists());

        // GET /api/tickets list
        mockMvc.perform(get("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slaStatus").exists());
    }

    @Test
    void firstResponseOverdueDetectedWhileTicketIsNew() throws Exception {
        // Ticket stays in NEW; move firstResponseDueAt to the past — resolution is still far future.
        MvcResult created = createTicket("BUG", "URGENT");
        String ticketId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        Ticket ticket = ticketRepository.findById(UUID.fromString(ticketId)).orElseThrow();
        ticket.setFirstResponseDueAt(Instant.now().minusSeconds(3600));
        // resolutionDueAt remains in the future (set by applyDeadlines at creation)
        ticketRepository.save(ticket);

        String token = tokenFor("sla-manager@acme.tf");
        mockMvc.perform(get("/api/tickets/{id}", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaStatus").value("OVERDUE"));
    }

    @Test
    void firstResponseDueSoonDetectedWhileTicketIsAssigned() throws Exception {
        MvcResult created = createTicket("SUPPORT", "HIGH");
        String ticketId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        String managerToken = tokenFor("sla-manager@acme.tf");
        transition(ticketId, "TRIAGED", managerToken);
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staff.getId().toString()))))
                .andExpect(status().isOk());

        // Ticket is now ASSIGNED; push firstResponseDueAt into the due-soon window.
        Ticket ticket = ticketRepository.findById(UUID.fromString(ticketId)).orElseThrow();
        ticket.setFirstResponseDueAt(Instant.now().plusSeconds(3600)); // 1 h from now, within 4 h window
        ticket.setResolutionDueAt(Instant.now().plusSeconds(3600 * 48)); // resolution far future
        ticketRepository.save(ticket);

        mockMvc.perform(get("/api/tickets/{id}", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaStatus").value("DUE_SOON"));
    }

    @Test
    void overdueDetectedWhenDeadlineManipulatedToPast() throws Exception {
        MvcResult created = createTicket("BUG", "URGENT");
        String ticketId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        // Manipulate the saved ticket's resolution deadline to the past
        Ticket ticket = ticketRepository.findById(UUID.fromString(ticketId)).orElseThrow();
        ticket.setResolutionDueAt(Instant.now().minusSeconds(3600));
        ticketRepository.save(ticket);

        String token = tokenFor("sla-manager@acme.tf");
        mockMvc.perform(get("/api/tickets/{id}", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaStatus").value("OVERDUE"));
    }

    @Test
    void dueSoonDetectedWhenDeadlineWithinFourHours() throws Exception {
        MvcResult created = createTicket("BUG", "MEDIUM");
        String ticketId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        Ticket ticket = ticketRepository.findById(UUID.fromString(ticketId)).orElseThrow();
        ticket.setResolutionDueAt(Instant.now().plusSeconds(3600)); // 1h from now
        ticketRepository.save(ticket);

        String token = tokenFor("sla-manager@acme.tf");
        mockMvc.perform(get("/api/tickets/{id}", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaStatus").value("DUE_SOON"));
    }

    @Test
    void waitingOnClientPausesSla() throws Exception {
        // Create, assign, progress, then WAITING_ON_CLIENT
        MvcResult created = createTicket("SUPPORT", "HIGH");
        String ticketId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        // Make it overdue so we can confirm PAUSED overrides OVERDUE
        Ticket ticket = ticketRepository.findById(UUID.fromString(ticketId)).orElseThrow();
        ticket.setResolutionDueAt(Instant.now().minusSeconds(3600));
        ticketRepository.save(ticket);

        String managerToken = tokenFor("sla-manager@acme.tf");
        // Assign first so staff can transition
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staff.getId().toString()))))
                .andExpect(status().isOk());

        // ASSIGNED -> IN_PROGRESS
        String staffToken = tokenFor("sla-staff@acme.tf");
        mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "IN_PROGRESS"))))
                .andExpect(status().isOk());

        // IN_PROGRESS -> WAITING_ON_CLIENT
        mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "WAITING_ON_CLIENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaStatus").value("PAUSED_WAITING_ON_CLIENT"));
    }

    @Test
    void resolvedTicketReportsSlaResolved() throws Exception {
        MvcResult created = createTicket("BUG", "HIGH");
        String ticketId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        // Make deadline past so we can confirm RESOLVED overrides OVERDUE
        Ticket ticket = ticketRepository.findById(UUID.fromString(ticketId)).orElseThrow();
        ticket.setResolutionDueAt(Instant.now().minusSeconds(3600));
        ticketRepository.save(ticket);

        String managerToken = tokenFor("sla-manager@acme.tf");
        // Drive ticket through to RESOLVED: TRIAGED -> ASSIGNED -> IN_PROGRESS -> READY_FOR_REVIEW -> RESOLVED
        transition(ticketId, "TRIAGED", managerToken);
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staff.getId().toString()))))
                .andExpect(status().isOk());
        String staffToken = tokenFor("sla-staff@acme.tf");
        transition(ticketId, "IN_PROGRESS", staffToken);
        transition(ticketId, "READY_FOR_REVIEW", staffToken);
        mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "RESOLVED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaStatus").value("RESOLVED"));
    }

    @Test
    void closedTicketReportsSlaResolved() throws Exception {
        MvcResult created = createTicket("GENERAL", "LOW");
        String ticketId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        String managerToken = tokenFor("sla-manager@acme.tf");
        transition(ticketId, "TRIAGED", managerToken);
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staff.getId().toString()))))
                .andExpect(status().isOk());
        String staffToken = tokenFor("sla-staff@acme.tf");
        transition(ticketId, "IN_PROGRESS", staffToken);
        transition(ticketId, "READY_FOR_REVIEW", staffToken);
        transition(ticketId, "RESOLVED", managerToken);
        mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "CLOSED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaStatus").value("RESOLVED"));
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private MvcResult createTicket(String category, String priority) throws Exception {
        String token = tokenFor("sla-client@acme.tf");
        return mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "SLA test ticket",
                                "category", category,
                                "priority", priority))))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private void transition(String ticketId, String status, String token) throws Exception {
        mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", status))))
                .andExpect(status().isOk());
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
