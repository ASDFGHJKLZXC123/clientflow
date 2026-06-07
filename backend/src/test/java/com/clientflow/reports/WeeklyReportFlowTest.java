package com.clientflow.reports;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clientflow.organizations.Organization;
import com.clientflow.organizations.OrganizationRepository;
import com.clientflow.organizations.OrganizationStatus;
import com.clientflow.tickets.CommentVisibility;
import com.clientflow.tickets.Ticket;
import com.clientflow.tickets.TicketCategory;
import com.clientflow.tickets.TicketComment;
import com.clientflow.tickets.TicketCommentRepository;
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
import java.time.LocalDate;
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
class WeeklyReportFlowTest {

    private static final String PASSWORD = "Password123!";
    private static final Instant SEED_TIME = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizations;
    @Autowired private UserAccountRepository users;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private TicketCommentRepository commentRepository;
    @Autowired private WeeklyReportRepository reportRepository;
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
        orgA        = organizations.save(newOrg("Acme Co",      "acme-wr"));
        orgB        = organizations.save(newOrg("Globex Inc",   "globex-wr"));
        orgPlatform = organizations.save(newOrg("Platform Org", "platform-wr"));

        managerA      = users.save(newUser(orgA,        "manager@acme.wr",   "Manager A",      UserRole.COMPANY_MANAGER));
        staffA        = users.save(newUser(orgA,        "staff@acme.wr",     "Staff A",        UserRole.STAFF));
        clientA       = users.save(newUser(orgA,        "client@acme.wr",    "Client A",       UserRole.CLIENT_USER));
        clientB       = users.save(newUser(orgB,        "client@globex.wr",  "Client B",       UserRole.CLIENT_USER));
        platformAdmin = users.save(newUser(orgPlatform, "admin@platform.wr", "Platform Admin", UserRole.PLATFORM_ADMIN));
    }

    @AfterEach
    void cleanup() {
        reportRepository.deleteAll();
        commentRepository.deleteAll();
        ticketRepository.deleteAll();
        users.deleteAll();
        organizations.deleteAll();
    }

    // ── generate ───────────────────────────────────────────────────────────────

    @Test
    void managerCanGenerateReport() throws Exception {
        String token = tokenFor("manager@acme.wr");

        mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientA.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.organizationName").value("Acme Co"))
                .andExpect(jsonPath("$.clientId").value(clientA.getId().toString()))
                .andExpect(jsonPath("$.contentMarkdown").isNotEmpty())
                .andExpect(jsonPath("$.periodStart").value("2026-06-01"))
                .andExpect(jsonPath("$.periodEnd").value("2026-06-07"));
    }

    @Test
    void staffCanGenerateReport() throws Exception {
        String token = tokenFor("staff@acme.wr");

        mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientA.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isCreated());
    }

    @Test
    void clientCannotGenerateReport() throws Exception {
        String token = tokenFor("client@acme.wr");

        mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientA.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isForbidden());
    }

    // ── internal note exclusion ────────────────────────────────────────────────

    @Test
    void reportExcludesInternalNotesAndIncludesClientVisibleComments() throws Exception {
        // Create a ticket for clientA
        Ticket ticket = ticketRepository.save(newTicket(orgA, clientA, TicketStatus.IN_PROGRESS));

        // Add an INTERNAL comment (must not appear in report)
        commentRepository.save(newComment(ticket, orgA, staffA, "SECRET internal note", CommentVisibility.INTERNAL,
                Instant.parse("2026-06-03T10:00:00Z")));

        // Add a CLIENT_VISIBLE comment (must appear in report as next step)
        commentRepository.save(newComment(ticket, orgA, staffA, "Public update for client", CommentVisibility.CLIENT_VISIBLE,
                Instant.parse("2026-06-03T11:00:00Z")));

        String token = tokenFor("manager@acme.wr");
        MvcResult result = mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientA.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isCreated())
                .andReturn();

        String markdown = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("contentMarkdown").asText();

        // INTERNAL note must not be present
        if (markdown.contains("SECRET internal note")) {
            throw new AssertionError("INTERNAL note leaked into generated report markdown");
        }
        // CLIENT_VISIBLE comment body must appear as next step
        if (!markdown.contains("Public update for client")) {
            throw new AssertionError("CLIENT_VISIBLE comment missing from report next steps");
        }
    }

    // ── org isolation ──────────────────────────────────────────────────────────

    @Test
    void managerCannotGenerateReportForOtherOrgClient() throws Exception {
        String token = tokenFor("manager@acme.wr");

        mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientB.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isForbidden());
    }

    @Test
    void platformAdminCanGenerateReportForAnyOrg() throws Exception {
        String token = tokenFor("admin@platform.wr");

        mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientA.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.organizationName").value("Acme Co"));

        mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientB.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.organizationName").value("Globex Inc"));
    }

    // ── list ───────────────────────────────────────────────────────────────────

    @Test
    void managerCanListOwnOrgReports() throws Exception {
        String token = tokenFor("manager@acme.wr");
        mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientA.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void managerCannotListOtherOrgReports() throws Exception {
        // Create a report for orgB via platform admin
        String adminToken = tokenFor("admin@platform.wr");
        mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientB.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isCreated());

        // orgA manager should see 0 reports
        String managerToken = tokenFor("manager@acme.wr");
        mockMvc.perform(get("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void clientCannotListReports() throws Exception {
        String token = tokenFor("client@acme.wr");
        mockMvc.perform(get("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    // ── get by id ──────────────────────────────────────────────────────────────

    @Test
    void managerCanGetReportById() throws Exception {
        String token = tokenFor("manager@acme.wr");
        MvcResult created = mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientA.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isCreated())
                .andReturn();

        String id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/reports/weekly/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void managerCannotGetOtherOrgReportById() throws Exception {
        String adminToken = tokenFor("admin@platform.wr");
        MvcResult created = mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientB.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isCreated())
                .andReturn();
        String id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        String managerToken = tokenFor("manager@acme.wr");
        mockMvc.perform(get("/api/reports/weekly/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isForbidden());
    }

    // ── validation ─────────────────────────────────────────────────────────────

    @Test
    void invalidDateRangeReturns400() throws Exception {
        String token = tokenFor("manager@acme.wr");
        mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(clientA.getId(), "2026-06-07", "2026-06-01")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void nonClientUserAsClientIdReturns400() throws Exception {
        String token = tokenFor("manager@acme.wr");
        // Passing managerA id as clientId — not a CLIENT_USER
        mockMvc.perform(post("/api/reports/weekly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody(managerA.getId(), "2026-06-01", "2026-06-07")))
                .andExpect(status().isBadRequest());
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private String generateBody(UUID clientId, String periodStart, String periodEnd) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "clientId", clientId.toString(),
                "periodStart", periodStart,
                "periodEnd", periodEnd));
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

    private Ticket newTicket(Organization org, UserAccount client, TicketStatus status) {
        Ticket t = BeanUtils.instantiateClass(Ticket.class);
        t.setId(UUID.randomUUID());
        t.setOrganization(org);
        t.setClient(client);
        t.setTitle("Test ticket");
        t.setCategory(TicketCategory.BUG);
        t.setPriority(TicketPriority.MEDIUM);
        t.setStatus(status);
        t.setSlaStatus(TicketSlaStatus.ON_TRACK);
        t.setCreatedAt(SEED_TIME);
        t.setUpdatedAt(Instant.parse("2026-06-04T10:00:00Z"));
        return t;
    }

    private TicketComment newComment(Ticket ticket, Organization org, UserAccount author,
                                     String body, CommentVisibility visibility, Instant createdAt) {
        TicketComment c = BeanUtils.instantiateClass(TicketComment.class);
        c.setId(UUID.randomUUID());
        c.setTicket(ticket);
        c.setOrganization(org);
        c.setAuthor(author);
        c.setBody(body);
        c.setVisibility(visibility);
        c.setCreatedAt(createdAt);
        c.setUpdatedAt(createdAt);
        return c;
    }
}
