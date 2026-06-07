package com.clientflow.auth;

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

/**
 * End-to-end smoke tests for the authentication flow: {@code POST /api/auth/login},
 * {@code GET /api/auth/me}, and role-scoped {@code GET /api/organizations/{id}/users}.
 * Seeds two organizations and a manager/client roster directly through the
 * repositories, then drives the real security filter chain via {@link MockMvc}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowTest {

    private static final String PASSWORD = "Password123!";
    private static final Instant SEED_TIME = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrganizationRepository organizations;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Organization orgA;
    private Organization orgB;
    private UserAccount manager;
    private UserAccount client;

    @BeforeEach
    void seed() {
        orgA = organizations.save(newOrg("Acme Co", "acme"));
        orgB = organizations.save(newOrg("Globex Inc", "globex"));

        manager = users.save(newUser(orgA, "manager@acme.test", "Manager Acme", UserRole.COMPANY_MANAGER));
        client = users.save(newUser(orgA, "client@acme.test", "Client Acme", UserRole.CLIENT_USER));
        users.save(newUser(orgB, "manager@globex.test", "Manager Globex", UserRole.COMPANY_MANAGER));
    }

    @AfterEach
    void cleanup() {
        // Users reference organizations via FK, so delete users first.
        users.deleteAll();
        organizations.deleteAll();
    }

    @Test
    void loginReturnsTokenAndProfile() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("manager@acme.test", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("manager@acme.test"))
                .andExpect(jsonPath("$.user.role").value("COMPANY_MANAGER"))
                .andExpect(jsonPath("$.user.organizationId").value(orgA.getId().toString()));
    }

    @Test
    void loginWithBadPasswordReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("manager@acme.test", "wrong-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meWithValidTokenReturnsProfile() throws Exception {
        String token = tokenFor("manager@acme.test");

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("manager@acme.test"))
                .andExpect(jsonPath("$.role").value("COMPANY_MANAGER"))
                .andExpect(jsonPath("$.organizationId").value(orgA.getId().toString()));
    }

    @Test
    void missingTokenOnMeReturnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidTokenOnMeReturnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void managerCanListOwnOrganizationUsers() throws Exception {
        String token = tokenFor("manager@acme.test");

        mockMvc.perform(get("/api/organizations/{id}/users", orgA.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].organizationId").value(orgA.getId().toString()));
    }

    @Test
    void managerCannotListOtherOrganizationUsers() throws Exception {
        String token = tokenFor("manager@acme.test");

        mockMvc.perform(get("/api/organizations/{id}/users", orgB.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void clientCannotListOwnOrganizationUsers() throws Exception {
        String token = tokenFor("client@acme.test");

        mockMvc.perform(get("/api/organizations/{id}/users", orgA.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    /** Logs in and returns the signed JWT from the response body. */
    private String tokenFor(String email) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).get("token").asText();
    }

    private String loginBody(String email, String password) throws Exception {
        return objectMapper.writeValueAsString(new LoginRequest(email, password));
    }

    private Organization newOrg(String name, String slug) {
        // Entities expose only a protected JPA constructor, so instantiate via
        // BeanUtils (sets the constructor accessible) rather than `new`.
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
