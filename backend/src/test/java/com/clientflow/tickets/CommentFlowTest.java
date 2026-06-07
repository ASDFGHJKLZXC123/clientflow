package com.clientflow.tickets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clientflow.notifications.NotificationEventType;
import com.clientflow.notifications.NotificationJob;
import com.clientflow.notifications.NotificationJobRepository;
import com.clientflow.organizations.Organization;
import com.clientflow.organizations.OrganizationRepository;
import com.clientflow.organizations.OrganizationStatus;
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
class CommentFlowTest {

    private static final String PASSWORD = "Password123!";
    private static final Instant SEED_TIME = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizations;
    @Autowired private UserAccountRepository users;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private TicketCommentRepository commentRepository;
    @Autowired private NotificationJobRepository notificationJobRepository;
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
        orgA        = organizations.save(newOrg("Acme Co",      "acme-ct"));
        orgB        = organizations.save(newOrg("Globex Inc",   "globex-ct"));
        orgPlatform = organizations.save(newOrg("Platform Org", "platform-ct"));

        managerA      = users.save(newUser(orgA,        "manager@acme.ct",   "Manager A",      UserRole.COMPANY_MANAGER));
        staffA        = users.save(newUser(orgA,        "staff@acme.ct",     "Staff A",        UserRole.STAFF));
        clientA       = users.save(newUser(orgA,        "client@acme.ct",    "Client A",       UserRole.CLIENT_USER));
        clientB       = users.save(newUser(orgB,        "client@globex.ct",  "Client B",       UserRole.CLIENT_USER));
        platformAdmin = users.save(newUser(orgPlatform, "admin@platform.ct", "Platform Admin", UserRole.PLATFORM_ADMIN));
    }

    @AfterEach
    void cleanup() {
        notificationJobRepository.deleteAll();
        commentRepository.deleteAll();
        ticketRepository.deleteAll();
        users.deleteAll();
        organizations.deleteAll();
    }

    // ── create: staff/manager can post INTERNAL ────────────────────────────────

    @Test
    void staffCanCreateInternalComment() throws Exception {
        String ticketId = createTicketAsClient();
        String staffToken = tokenFor("staff@acme.ct");

        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Internal note", "INTERNAL")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("INTERNAL"))
                .andExpect(jsonPath("$.authorEmail").value("staff@acme.ct"))
                .andExpect(jsonPath("$.ticketId").value(ticketId));
    }

    @Test
    void managerCanCreateClientVisibleComment() throws Exception {
        String ticketId = createTicketAsClient();
        String managerToken = tokenFor("manager@acme.ct");

        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Public update", "CLIENT_VISIBLE")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("CLIENT_VISIBLE"));
    }

    // ── client visibility enforcement ─────────────────────────────────────────

    @Test
    void clientOnlySeesClientVisibleComments() throws Exception {
        String ticketId = createTicketAsClient();

        // Staff posts an INTERNAL and a CLIENT_VISIBLE comment
        String staffToken = tokenFor("staff@acme.ct");
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Secret note", "INTERNAL")))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Public note", "CLIENT_VISIBLE")))
                .andExpect(status().isCreated());

        // Client GET should return only the CLIENT_VISIBLE one
        String clientToken = tokenFor("client@acme.ct");
        mockMvc.perform(get("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].visibility").value("CLIENT_VISIBLE"));
    }

    @Test
    void staffSeesAllComments() throws Exception {
        String ticketId = createTicketAsClient();
        String staffToken = tokenFor("staff@acme.ct");

        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Internal note", "INTERNAL")))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Public note", "CLIENT_VISIBLE")))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    // ── client cannot create INTERNAL ─────────────────────────────────────────

    @Test
    void clientCannotCreateInternalComment() throws Exception {
        String ticketId = createTicketAsClient();
        String clientToken = tokenFor("client@acme.ct");

        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Sneaky internal", "INTERNAL")))
                .andExpect(status().isForbidden());
    }

    @Test
    void clientCanCreateClientVisibleComment() throws Exception {
        String ticketId = createTicketAsClient();
        String clientToken = tokenFor("client@acme.ct");

        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("My question", "CLIENT_VISIBLE")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visibility").value("CLIENT_VISIBLE"));
    }

    // ── cross-org isolation ────────────────────────────────────────────────────

    @Test
    void crossOrgUserCannotReadComments() throws Exception {
        String ticketId = createTicketAsClient();
        String staffToken = tokenFor("staff@acme.ct");
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Note", "CLIENT_VISIBLE")))
                .andExpect(status().isCreated());

        // clientB is in orgB, ticket is in orgA
        String tokenB = tokenFor("client@globex.ct");
        mockMvc.perform(get("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    @Test
    void crossOrgUserCannotPostComment() throws Exception {
        String ticketId = createTicketAsClient();

        String tokenB = tokenFor("client@globex.ct");
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Intrusion", "CLIENT_VISIBLE")))
                .andExpect(status().isForbidden());
    }

    // ── platform admin ─────────────────────────────────────────────────────────

    @Test
    void platformAdminSeesAllCommentsOnAnyTicket() throws Exception {
        String ticketId = createTicketAsClient();
        String staffToken = tokenFor("staff@acme.ct");
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Internal", "INTERNAL")))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Public note", "CLIENT_VISIBLE")))
                .andExpect(status().isCreated());

        String adminToken = tokenFor("admin@platform.ct");
        mockMvc.perform(get("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void platformAdminCannotCreateComment() throws Exception {
        String ticketId = createTicketAsClient();
        String adminToken = tokenFor("admin@platform.ct");

        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Admin note", "CLIENT_VISIBLE")))
                .andExpect(status().isForbidden());
    }

    @Test
    void platformAdminCannotCreateInternalComment() throws Exception {
        String ticketId = createTicketAsClient();
        String adminToken = tokenFor("admin@platform.ct");

        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Admin internal", "INTERNAL")))
                .andExpect(status().isForbidden());
    }

    // ── validation ─────────────────────────────────────────────────────────────

    @Test
    void invalidVisibilityReturns400() throws Exception {
        String ticketId = createTicketAsClient();
        String staffToken = tokenFor("staff@acme.ct");

        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Test\",\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void blankBodyReturns400() throws Exception {
        String ticketId = createTicketAsClient();
        String staffToken = tokenFor("staff@acme.ct");

        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"\",\"visibility\":\"INTERNAL\"}"))
                .andExpect(status().isBadRequest());
    }

    // ── CLIENT_COMMENT_ADDED notification semantics ────────────────────────────

    @Test
    void clientVisibleCommentByClientCreatesNotificationWithAssigneeRecipient() throws Exception {
        String ticketId = createTicketAsClient();
        // assign staff so we can verify recipient
        String managerToken = tokenFor("manager@acme.ct");
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staffA.getId().toString()))))
                .andExpect(status().isOk());

        notificationJobRepository.deleteAll(); // clear assignment notification

        String clientToken = tokenFor("client@acme.ct");
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("My question", "CLIENT_VISIBLE")))
                .andExpect(status().isCreated());

        List<NotificationJob> clientCommentJobs = notificationJobRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(j -> j.getEventType() == NotificationEventType.CLIENT_COMMENT_ADDED)
                .toList();
        assertThat(clientCommentJobs).hasSize(1);
        // recipient is the assignee (staff), not the commenting client
        assertThat(clientCommentJobs.get(0).getRecipientId()).isEqualTo(staffA.getId());
        assertThat(clientCommentJobs.get(0).getRecipientId()).isNotEqualTo(clientA.getId());
    }

    @Test
    void staffClientVisibleCommentDoesNotCreateClientCommentAddedNotification() throws Exception {
        String ticketId = createTicketAsClient();
        notificationJobRepository.deleteAll();

        String staffToken = tokenFor("staff@acme.ct");
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Staff public update", "CLIENT_VISIBLE")))
                .andExpect(status().isCreated());

        long count = notificationJobRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(j -> j.getEventType() == NotificationEventType.CLIENT_COMMENT_ADDED)
                .count();
        assertThat(count).isZero();
    }

    @Test
    void managerClientVisibleCommentDoesNotCreateClientCommentAddedNotification() throws Exception {
        String ticketId = createTicketAsClient();
        notificationJobRepository.deleteAll();

        String managerToken = tokenFor("manager@acme.ct");
        mockMvc.perform(post("/api/tickets/{id}/comments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commentBody("Manager public note", "CLIENT_VISIBLE")))
                .andExpect(status().isCreated());

        long count = notificationJobRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(j -> j.getEventType() == NotificationEventType.CLIENT_COMMENT_ADDED)
                .count();
        assertThat(count).isZero();
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private String createTicketAsClient() throws Exception {
        String token = tokenFor("client@acme.ct");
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

    private String commentBody(String body, String visibility) throws Exception {
        return objectMapper.writeValueAsString(Map.of("body", body, "visibility", visibility));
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
