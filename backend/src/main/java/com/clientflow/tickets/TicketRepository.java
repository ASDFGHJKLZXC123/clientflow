package com.clientflow.tickets;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Data access for {@link Ticket} aggregates.
 *
 * <p>Every read fetches the {@code organization}, {@code client}, and
 * {@code assignee} associations eagerly via {@link EntityGraph} so the service
 * can build response DTOs after the persistence session closes —
 * {@code open-in-view} is disabled, so the lazy associations would otherwise
 * raise a {@code LazyInitializationException}.
 */
public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    /** Single ticket with its associations loaded (assign/status/detail reads). */
    @EntityGraph(attributePaths = {"organization", "client", "assignee"})
    Optional<Ticket> findWithDetailsById(UUID id);

    /** All tickets, newest first — PLATFORM_ADMIN visibility. */
    @EntityGraph(attributePaths = {"organization", "client", "assignee"})
    List<Ticket> findAllByOrderByCreatedAtDesc();

    /** Tickets in one organization, newest first — COMPANY_MANAGER/STAFF visibility. */
    @EntityGraph(attributePaths = {"organization", "client", "assignee"})
    List<Ticket> findByOrganization_IdOrderByCreatedAtDesc(UUID organizationId);

    /** A client's own tickets in their organization, newest first — CLIENT_USER visibility. */
    @EntityGraph(attributePaths = {"organization", "client", "assignee"})
    List<Ticket> findByOrganization_IdAndClient_IdOrderByCreatedAtDesc(
            UUID organizationId, UUID clientId);

    /** All tickets whose status is not in the given set — used for overdue scanning. */
    @EntityGraph(attributePaths = {"organization", "client", "assignee"})
    List<Ticket> findByStatusNotIn(Collection<TicketStatus> statuses);
}
