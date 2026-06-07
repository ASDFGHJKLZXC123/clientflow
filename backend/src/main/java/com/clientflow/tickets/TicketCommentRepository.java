package com.clientflow.tickets;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketCommentRepository extends JpaRepository<TicketComment, UUID> {

    @Query("SELECT c FROM TicketComment c JOIN FETCH c.author WHERE c.ticket.id = :ticketId ORDER BY c.createdAt ASC")
    List<TicketComment> findByTicketIdWithAuthor(@Param("ticketId") UUID ticketId);

    @Query("SELECT c FROM TicketComment c JOIN FETCH c.author WHERE c.ticket.id = :ticketId AND c.visibility = :visibility ORDER BY c.createdAt ASC")
    List<TicketComment> findByTicketIdAndVisibilityWithAuthor(
            @Param("ticketId") UUID ticketId,
            @Param("visibility") CommentVisibility visibility);
}
