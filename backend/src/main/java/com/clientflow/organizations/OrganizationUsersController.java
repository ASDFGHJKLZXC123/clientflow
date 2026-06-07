package com.clientflow.organizations;

import com.clientflow.auth.AuthUserProfile;
import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read-only access to an organization's user roster.
 * {@code GET /api/organizations/{organizationId}/users} returns safe profiles
 * for every user in the organization, scoped by the caller's role.
 */
@RestController
@RequestMapping("/api/organizations")
public class OrganizationUsersController {

    private final UserAccountRepository users;

    public OrganizationUsersController(UserAccountRepository users) {
        this.users = users;
    }

    @GetMapping("/{organizationId}/users")
    public List<AuthUserProfile> listUsers(
            @PathVariable UUID organizationId, Authentication authentication) {
        AuthenticatedUser principal = requirePrincipal(authentication);
        authorize(principal, organizationId);
        return users.findByOrganizationIdOrderByFullNameAsc(organizationId).stream()
                .map(this::toProfile)
                .toList();
    }

    private AuthenticatedUser requirePrincipal(Authentication authentication) {
        if (authentication == null
                || !(authentication.getPrincipal() instanceof AuthenticatedUser principal)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        return principal;
    }

    /**
     * PLATFORM_ADMIN may read any organization; COMPANY_MANAGER and STAFF may read
     * only their own; CLIENT_USER is never permitted.
     */
    private void authorize(AuthenticatedUser principal, UUID organizationId) {
        boolean allowed = switch (principal.role()) {
            case PLATFORM_ADMIN -> true;
            case COMPANY_MANAGER, STAFF -> principal.organizationId().equals(organizationId);
            case CLIENT_USER -> false;
        };
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }

    private AuthUserProfile toProfile(UserAccount user) {
        return new AuthUserProfile(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.getOrganization().getId(),
                user.getOrganization().getName());
    }
}
