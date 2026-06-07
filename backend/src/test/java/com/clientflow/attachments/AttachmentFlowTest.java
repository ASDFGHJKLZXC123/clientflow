package com.clientflow.attachments;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clientflow.notifications.NotificationJobRepository;
import com.clientflow.organizations.Organization;
import com.clientflow.tickets.TicketRepository;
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
class AttachmentFlowTest {

    private static final String PASSWORD = "Password123!";
    private static final Instant SEED_TIME = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizations;
    @Autowired private UserAccountRepository users;
    @Autowired private AttachmentRepository attachmentRepository;
    @Autowired private NotificationJobRepository notificationJobs;
    @Autowired private TicketRepository tickets;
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
        orgA        = organizations.save(newOrg("Acme Co",      "acme-att"));
        orgB        = organizations.save(newOrg("Globex Inc",   "globex-att"));
        orgPlatform = organizations.save(newOrg("Platform Org", "platform-att"));

        managerA      = users.save(newUser(orgA,        "manager@acme.att",    "Manager A",      UserRole.COMPANY_MANAGER));
        staffA        = users.save(newUser(orgA,        "staff@acme.att",      "Staff A",        UserRole.STAFF));
        clientA       = users.save(newUser(orgA,        "client@acme.att",     "Client A",       UserRole.CLIENT_USER));
        clientB       = users.save(newUser(orgB,        "client@globex.att",   "Client B",       UserRole.CLIENT_USER));
        platformAdmin = users.save(newUser(orgPlatform, "admin@platform.att",  "Platform Admin", UserRole.PLATFORM_ADMIN));
    }

    @AfterEach
    void cleanup() {
        attachmentRepository.deleteAll();
        notificationJobs.deleteAll();
        tickets.deleteAll();
        users.deleteAll();
        organizations.deleteAll();
    }

    @Test
    void clientCreatesAndListsAttachment() throws Exception {
        String ticketId = createTicketAsClient("client@acme.att");

        String clientToken = tokenFor("client@acme.att");
        mockMvc.perform(post("/api/tickets/{id}/attachments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attachmentBody("report.pdf", "application/pdf", 1024, "s3://bucket/report.pdf")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("report.pdf"))
                .andExpect(jsonPath("$.ticketId").value(ticketId));

        mockMvc.perform(get("/api/tickets/{id}/attachments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fileName").value("report.pdf"));
    }

    @Test
    void managerCanViewAttachment() throws Exception {
        String ticketId = createTicketAsClient("client@acme.att");
        uploadAttachment(ticketId, "client@acme.att");

        String managerToken = tokenFor("manager@acme.att");
        mockMvc.perform(get("/api/tickets/{id}/attachments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void platformAdminCanViewAttachment() throws Exception {
        String ticketId = createTicketAsClient("client@acme.att");
        uploadAttachment(ticketId, "client@acme.att");

        String adminToken = tokenFor("admin@platform.att");
        mockMvc.perform(get("/api/tickets/{id}/attachments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void crossOrgClientCannotViewAttachment() throws Exception {
        String ticketId = createTicketAsClient("client@acme.att");
        uploadAttachment(ticketId, "client@acme.att");

        // clientB is in orgB — cannot see orgA ticket
        String tokenB = tokenFor("client@globex.att");
        mockMvc.perform(get("/api/tickets/{id}/attachments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    @Test
    void platformAdminCannotCreateAttachment() throws Exception {
        String ticketId = createTicketAsClient("client@acme.att");

        String adminToken = tokenFor("admin@platform.att");
        mockMvc.perform(post("/api/tickets/{id}/attachments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attachmentBody("file.txt", "text/plain", 100, "s3://bucket/file.txt")))
                .andExpect(status().isForbidden());
    }

    @Test
    void validationRejectsBlankFileName() throws Exception {
        String ticketId = createTicketAsClient("client@acme.att");

        String clientToken = tokenFor("client@acme.att");
        mockMvc.perform(post("/api/tickets/{id}/attachments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fileName", "",
                                "contentType", "text/plain",
                                "sizeBytes", 100,
                                "storagePath", "s3://bucket/x"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void validationRejectsNonPositiveSize() throws Exception {
        String ticketId = createTicketAsClient("client@acme.att");

        String clientToken = tokenFor("client@acme.att");
        mockMvc.perform(post("/api/tickets/{id}/attachments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fileName", "file.txt",
                                "contentType", "text/plain",
                                "sizeBytes", 0,
                                "storagePath", "s3://bucket/x"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void staffCanUploadAttachmentForOwnOrg() throws Exception {
        String ticketId = createTicketAsClient("client@acme.att");

        String staffToken = tokenFor("staff@acme.att");
        mockMvc.perform(post("/api/tickets/{id}/attachments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attachmentBody("notes.txt", "text/plain", 512, "s3://bucket/notes.txt")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uploadedByName").value("Staff A"));
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private String createTicketAsClient(String email) throws Exception {
        String token = tokenFor(email);
        MvcResult result = mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Attachment test ticket",
                                "category", "BUG",
                                "priority", "MEDIUM"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private void uploadAttachment(String ticketId, String email) throws Exception {
        String token = tokenFor(email);
        mockMvc.perform(post("/api/tickets/{id}/attachments", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attachmentBody("file.pdf", "application/pdf", 2048, "s3://bucket/file.pdf")))
                .andExpect(status().isCreated());
    }

    private String attachmentBody(String fileName, String contentType, long sizeBytes,
                                   String storagePath) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "fileName", fileName,
                "contentType", contentType,
                "sizeBytes", sizeBytes,
                "storagePath", storagePath));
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
