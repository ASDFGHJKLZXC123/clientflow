package com.clientflow.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clientflow.organizations.Organization;
import com.clientflow.organizations.OrganizationRepository;
import com.clientflow.organizations.OrganizationStatus;
import com.clientflow.tickets.Ticket;
import com.clientflow.tickets.TicketCategory;
import com.clientflow.tickets.TicketPriority;
import com.clientflow.tickets.TicketRepository;
import com.clientflow.tickets.TicketSlaStatus;
import com.clientflow.tickets.TicketStatus;
import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import com.clientflow.users.UserRole;
import com.clientflow.users.UserStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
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
class NotificationJobTest {

    private static final String PASSWORD = "Password123!";
    private static final Instant SEED_TIME = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizations;
    @Autowired private UserAccountRepository users;
    @Autowired private NotificationJobRepository notificationJobs;
    @Autowired private TicketRepository tickets;
    @Autowired private NotificationWorker worker;
    @Autowired private PasswordEncoder passwordEncoder;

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
        orgA        = organizations.save(newOrg("Acme Co",      "acme-nj"));
        orgB        = organizations.save(newOrg("Globex Inc",   "globex-nj"));
        orgPlatform = organizations.save(newOrg("Platform Org", "platform-nj"));

        managerA      = users.save(newUser(orgA,        "manager@acme.nj",    "Manager A",      UserRole.COMPANY_MANAGER));
        staffA        = users.save(newUser(orgA,        "staff@acme.nj",      "Staff A",        UserRole.STAFF));
        clientA       = users.save(newUser(orgA,        "client@acme.nj",     "Client A",       UserRole.CLIENT_USER));
        clientB       = users.save(newUser(orgB,        "client@globex.nj",   "Client B",       UserRole.CLIENT_USER));
        platformAdmin = users.save(newUser(orgPlatform, "admin@platform.nj",  "Platform Admin", UserRole.PLATFORM_ADMIN));
    }

    @AfterEach
    void cleanup() {
        notificationJobs.deleteAll();
        tickets.deleteAll();
        users.deleteAll();
        organizations.deleteAll();
    }

    @Test
    void ticketAssignmentCreatesNotificationJob() throws Exception {
        String ticketId = createTicketAsClient("client@acme.nj");
        long beforeAssign = notificationJobs.count();

        String managerToken = tokenFor("manager@acme.nj");
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staffA.getId().toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"));

        List<NotificationJob> all = notificationJobs.findAllByOrderByCreatedAtDesc();
        long assignedJobs = all.stream()
                .filter(j -> j.getEventType() == NotificationEventType.TICKET_ASSIGNED)
                .count();
        assertThat(assignedJobs).isGreaterThan(0);

        NotificationJob job = all.stream()
                .filter(j -> j.getEventType() == NotificationEventType.TICKET_ASSIGNED)
                .findFirst().orElseThrow();
        assertThat(job.getStatus()).isEqualTo(NotificationStatus.PENDING);
        assertThat(job.getRecipientId()).isEqualTo(staffA.getId());
        assertThat(job.getOrganization().getId()).isEqualTo(orgA.getId());
    }

    @Test
    void workerMarksPendingJobsSent() throws Exception {
        String ticketId = createTicketAsClient("client@acme.nj");

        String managerToken = tokenFor("manager@acme.nj");
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staffA.getId().toString()))))
                .andExpect(status().isOk());

        // Directly invoke the worker instead of waiting for schedule
        worker.markPendingJobsSent();

        List<NotificationJob> jobs = notificationJobs.findAllByOrderByCreatedAtDesc();
        assertThat(jobs).allMatch(j -> j.getStatus() == NotificationStatus.SENT);
    }

    @Test
    void managerCanListOrgNotifications() throws Exception {
        createTicketAsClient("client@acme.nj");

        String managerToken = tokenFor("manager@acme.nj");
        mockMvc.perform(get("/api/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    @Test
    void clientCannotListNotifications() throws Exception {
        String clientToken = tokenFor("client@acme.nj");
        mockMvc.perform(get("/api/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void platformAdminSeesAllOrgNotifications() throws Exception {
        // Create tickets in two different orgs
        createTicketAsClient("client@acme.nj");
        createTicketAsClient("client@globex.nj");

        String adminToken = tokenFor("admin@platform.nj");
        MvcResult result = mockMvc.perform(get("/api/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        var jobs = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(jobs.size()).isGreaterThanOrEqualTo(2);
    }

    // ── overdue scanner ────────────────────────────────────────────────────────

    @Test
    void scannerCreatesOverdueJobForOverdueTicket() {
        Ticket ticket = saveOverdueTicket("overdue-scan-1");
        worker.scanOverdueTickets();

        List<NotificationJob> overdueJobs = notificationJobs.findAllByOrderByCreatedAtDesc().stream()
                .filter(j -> j.getEventType() == NotificationEventType.TICKET_OVERDUE
                        && ticket.getId().equals(j.getTicketId()))
                .toList();
        assertThat(overdueJobs).hasSize(1);
    }

    @Test
    void scannerDoesNotCreateDuplicateOverdueJobs() {
        Ticket ticket = saveOverdueTicket("overdue-scan-2");
        worker.scanOverdueTickets();
        worker.scanOverdueTickets();

        long count = notificationJobs.findAllByOrderByCreatedAtDesc().stream()
                .filter(j -> j.getEventType() == NotificationEventType.TICKET_OVERDUE
                        && ticket.getId().equals(j.getTicketId()))
                .count();
        assertThat(count).isEqualTo(1);
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private Ticket saveOverdueTicket(String titleSuffix) {
        Ticket ticket = BeanUtils.instantiateClass(Ticket.class);
        ticket.setId(UUID.randomUUID());
        ticket.setOrganization(orgA);
        ticket.setClient(clientA);
        ticket.setTitle("Overdue ticket " + titleSuffix);
        ticket.setCategory(TicketCategory.BUG);
        ticket.setPriority(TicketPriority.HIGH);
        ticket.setStatus(TicketStatus.NEW);
        ticket.setSlaStatus(TicketSlaStatus.OVERDUE);
        // deadlines in the past so SlaService.computeStatus returns OVERDUE
        Instant past = Instant.parse("2020-01-01T00:00:00Z");
        ticket.setFirstResponseDueAt(past);
        ticket.setResolutionDueAt(past);
        return tickets.save(ticket);
    }

    private String createTicketAsClient(String email) throws Exception {
        String token = tokenFor(email);
        MvcResult result = mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Test ticket",
                                "category", "BUG",
                                "priority", "MEDIUM"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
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
