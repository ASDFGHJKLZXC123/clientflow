package com.clientflow.tickets;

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
class TicketFlowTest {

    private static final String PASSWORD = "Password123!";
    private static final Instant SEED_TIME = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizations;
    @Autowired private UserAccountRepository users;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private Organization orgA;
    private Organization orgB;
    private Organization orgPlatform;
    private UserAccount managerA;
    private UserAccount managerB;
    private UserAccount staffA;
    private UserAccount clientA;
    private UserAccount clientB;
    private UserAccount platformAdmin;
    private UserAccount inactiveStaffA;

    @BeforeEach
    void seed() {
        orgA        = organizations.save(newOrg("Acme Co",      "acme-tf"));
        orgB        = organizations.save(newOrg("Globex Inc",   "globex-tf"));
        orgPlatform = organizations.save(newOrg("Platform Org", "platform-tf"));

        managerA      = users.save(newUser(orgA,        "manager@acme.tf",     "Manager A",      UserRole.COMPANY_MANAGER));
        managerB      = users.save(newUser(orgB,        "manager@globex.tf",   "Manager B",      UserRole.COMPANY_MANAGER));
        staffA        = users.save(newUser(orgA,        "staff@acme.tf",       "Staff A",        UserRole.STAFF));
        clientA       = users.save(newUser(orgA,        "client@acme.tf",      "Client A",       UserRole.CLIENT_USER));
        clientB       = users.save(newUser(orgB,        "client@globex.tf",    "Client B",       UserRole.CLIENT_USER));
        platformAdmin = users.save(newUser(orgPlatform, "admin@platform.tf",   "Platform Admin", UserRole.PLATFORM_ADMIN));
        inactiveStaffA = users.save(newInactiveUser(orgA, "inactive@acme.tf",  "Inactive Staff", UserRole.STAFF));
    }

    @AfterEach
    void cleanup() {
        ticketRepository.deleteAll();
        users.deleteAll();
        organizations.deleteAll();
    }

    @Test
    void clientCreatesTicket() throws Exception {
        String token = tokenFor("client@acme.tf");
        mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("Broken login", "BUG", "HIGH")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.clientEmail").value("client@acme.tf"))
                .andExpect(jsonPath("$.organizationId").value(orgA.getId().toString()));
    }

    @Test
    void managerSeesOrgTicket() throws Exception {
        String clientToken = tokenFor("client@acme.tf");
        mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("Need help", "SUPPORT", "MEDIUM")))
                .andExpect(status().isCreated());

        String managerToken = tokenFor("manager@acme.tf");
        mockMvc.perform(get("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].organizationId").value(orgA.getId().toString()));
    }

    @Test
    void clientCannotSeeAnotherOrgTicket() throws Exception {
        // clientA creates a ticket in orgA
        String tokenA = tokenFor("client@acme.tf");
        MvcResult result = mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("My ticket", "GENERAL", "LOW")))
                .andExpect(status().isCreated())
                .andReturn();
        String ticketId = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("id").asText();

        // clientB (orgB) cannot see it
        String tokenB = tokenFor("client@globex.tf");
        mockMvc.perform(get("/api/tickets/{id}", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidStatusTransitionReturns400() throws Exception {
        String ticketId = createTicketAsClient();

        String managerToken = tokenFor("manager@acme.tf");
        // NEW -> IN_PROGRESS is not allowed (must go NEW->TRIAGED first)
        mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "IN_PROGRESS"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void managerAssignsToStaff() throws Exception {
        String ticketId = createTicketAsClient();

        String managerToken = tokenFor("manager@acme.tf");
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staffA.getId().toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.assigneeEmail").value("staff@acme.tf"));
    }

    @Test
    void assignedStaffTransitionsToInProgress() throws Exception {
        String ticketId = createTicketAsClient();
        assignToStaff(ticketId);

        String staffToken = tokenFor("staff@acme.tf");
        mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "IN_PROGRESS"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    @Test
    void unassignedStaffCannotTransitionStatus() throws Exception {
        // Create a second staff member not assigned to the ticket
        UserAccount otherStaff = users.save(newUser(orgA, "other-staff@acme.tf", "Other Staff", UserRole.STAFF));

        String ticketId = createTicketAsClient();
        assignToStaff(ticketId); // assigned to staffA, not otherStaff

        String otherToken = tokenFor("other-staff@acme.tf");
        mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "IN_PROGRESS"))))
                .andExpect(status().isForbidden());

        users.delete(otherStaff);
    }

    @Test
    void badCreateValidationReturns400() throws Exception {
        String token = tokenFor("client@acme.tf");
        // Missing title (blank), missing category/priority
        mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", ""))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void platformAdminCreateRejected() throws Exception {
        String token = tokenFor("admin@platform.tf");
        mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("Admin ticket", "BUG", "HIGH")))
                .andExpect(status().isForbidden());
    }

    @Test
    void platformAdminListsAllOrgTickets() throws Exception {
        // clientA creates a ticket in orgA, clientB creates one in orgB
        String tokenA = tokenFor("client@acme.tf");
        mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("Ticket A", "BUG", "HIGH")))
                .andExpect(status().isCreated());

        String tokenB = tokenFor("client@globex.tf");
        mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("Ticket B", "SUPPORT", "LOW")))
                .andExpect(status().isCreated());

        String adminToken = tokenFor("admin@platform.tf");
        mockMvc.perform(get("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void platformAdminCannotAssignWrongOrgAssignee() throws Exception {
        // ticket belongs to orgB, staffA belongs to orgA — admin must still respect org boundary
        String tokenB = tokenFor("client@globex.tf");
        MvcResult result = mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("Globex ticket", "BUG", "HIGH")))
                .andExpect(status().isCreated())
                .andReturn();
        String ticketId = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();

        String adminToken = tokenFor("admin@platform.tf");
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staffA.getId().toString()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void managerCrossOrgGetDenied() throws Exception {
        String ticketId = createTicketAsClient();

        String tokenB = tokenFor("manager@globex.tf");
        mockMvc.perform(get("/api/tickets/{id}", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerCrossOrgStatusDenied() throws Exception {
        String ticketId = createTicketAsClient();

        String tokenB = tokenFor("manager@globex.tf");
        mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "TRIAGED"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerCrossOrgAssignDenied() throws Exception {
        String ticketId = createTicketAsClient();

        String tokenB = tokenFor("manager@globex.tf");
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", managerB.getId().toString()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void staffAssignmentForbidden() throws Exception {
        String ticketId = createTicketAsClient();

        String staffToken = tokenFor("staff@acme.tf");
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staffA.getId().toString()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void clientStatusForbidden() throws Exception {
        String ticketId = createTicketAsClient();

        String clientToken = tokenFor("client@acme.tf");
        mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "TRIAGED"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void inactiveAssigneeRejected() throws Exception {
        String ticketId = createTicketAsClient();

        String managerToken = tokenFor("manager@acme.tf");
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", inactiveStaffA.getId().toString()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void clientUserAssigneeRejected() throws Exception {
        String ticketId = createTicketAsClient();

        String managerToken = tokenFor("manager@acme.tf");
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", clientA.getId().toString()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidAssignmentStateRejected() throws Exception {
        String ticketId = createTicketAsClient();
        assignToStaff(ticketId);
        // ticket is now ASSIGNED; transition to IN_PROGRESS
        String managerToken = tokenFor("manager@acme.tf");
        mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "IN_PROGRESS"))))
                .andExpect(status().isOk());
        // now try to assign again (IN_PROGRESS is not NEW or TRIAGED)
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staffA.getId().toString()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void assignResponseUpdatedAtAdvancesFromCreatedAt() throws Exception {
        String managerToken = tokenFor("manager@acme.tf");
        MvcResult createResult = mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenFor("client@acme.tf"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("Timestamp ticket", "BUG", "LOW")))
                .andExpect(status().isCreated())
                .andReturn();
        var createBody = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String ticketId = createBody.get("id").asText();
        Instant createdAt = Instant.parse(createBody.get("createdAt").asText());

        // Brief sleep so clock advances before assign
        Thread.sleep(5);

        MvcResult assignResult = mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staffA.getId().toString()))))
                .andExpect(status().isOk())
                .andReturn();
        Instant updatedAt = Instant.parse(
                objectMapper.readTree(assignResult.getResponse().getContentAsString()).get("updatedAt").asText());

        assert updatedAt.isAfter(createdAt) :
                "assignTicket response updatedAt should be after createdAt but was equal or before";
    }

    @Test
    void statusTransitionResponseUpdatedAtAdvancesFromCreatedAt() throws Exception {
        MvcResult createResult = mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenFor("client@acme.tf"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("Timestamp ticket 2", "SUPPORT", "MEDIUM")))
                .andExpect(status().isCreated())
                .andReturn();
        var createBody = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String ticketId = createBody.get("id").asText();
        Instant createdAt = Instant.parse(createBody.get("createdAt").asText());

        Thread.sleep(5);

        String managerToken = tokenFor("manager@acme.tf");
        MvcResult transResult = mockMvc.perform(post("/api/tickets/{id}/status", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "TRIAGED"))))
                .andExpect(status().isOk())
                .andReturn();
        Instant updatedAt = Instant.parse(
                objectMapper.readTree(transResult.getResponse().getContentAsString()).get("updatedAt").asText());

        assert updatedAt.isAfter(createdAt) :
                "transitionStatus response updatedAt should be after createdAt but was equal or before";
    }

    @Test
    void invalidEnumRequestReturns400() throws Exception {
        String token = tokenFor("client@acme.tf");
        // "SUPER_URGENT" is not a valid priority enum value
        mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Test\",\"category\":\"BUG\",\"priority\":\"SUPER_URGENT\"}"))
                .andExpect(status().isBadRequest());
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private String createTicketAsClient() throws Exception {
        String token = tokenFor("client@acme.tf");
        MvcResult result = mockMvc.perform(post("/api/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody("Test ticket", "BUG", "MEDIUM")))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private void assignToStaff(String ticketId) throws Exception {
        String managerToken = tokenFor("manager@acme.tf");
        mockMvc.perform(post("/api/tickets/{id}/assign", ticketId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("assigneeId", staffA.getId().toString()))))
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

    private String createBody(String title, String category, String priority) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "title", title,
                "category", category,
                "priority", priority));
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

    private UserAccount newInactiveUser(Organization org, String email, String fullName, UserRole role) {
        UserAccount user = newUser(org, email, fullName, role);
        user.setStatus(UserStatus.DISABLED);
        return user;
    }
}
