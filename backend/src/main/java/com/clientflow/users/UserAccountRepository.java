package com.clientflow.users;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Data access for {@link UserAccount} aggregates.
 */
public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    /**
     * Auth lookup by email. Fetches the owning organization in the same query so
     * callers can read tenant context (id/name) after the persistence session
     * closes — {@code organization} is otherwise lazy and would raise a
     * {@code LazyInitializationException} (open-in-view is disabled).
     */
    @EntityGraph(attributePaths = "organization")
    Optional<UserAccount> findByEmailIgnoreCase(String email);

    /**
     * Auth lookup by id (token re-validation), fetching the organization eagerly
     * for the same reason as {@link #findByEmailIgnoreCase(String)}.
     */
    @EntityGraph(attributePaths = "organization")
    Optional<UserAccount> findWithOrganizationById(UUID id);

    /**
     * Lists an organization's users, fetching each user's organization eagerly so
     * {@code OrganizationUsersController} can map tenant context (id/name) after the
     * persistence session closes — same reason as {@link #findByEmailIgnoreCase(String)}
     * (open-in-view is disabled).
     */
    @EntityGraph(attributePaths = "organization")
    List<UserAccount> findByOrganizationIdOrderByFullNameAsc(UUID organizationId);
}
