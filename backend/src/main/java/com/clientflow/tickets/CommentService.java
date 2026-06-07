package com.clientflow.tickets;

import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.notifications.NotificationEventType;
import com.clientflow.notifications.NotificationService;
import com.clientflow.tickets.dto.CommentResponse;
import com.clientflow.tickets.dto.CreateCommentRequest;
import com.clientflow.users.UserAccount;
import com.clientflow.users.UserAccountRepository;
import com.clientflow.users.UserRole;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class CommentService {

    private final TicketRepository tickets;
    private final TicketCommentRepository comments;
    private final UserAccountRepository users;
    private final NotificationService notifications;

    public CommentService(TicketRepository tickets,
                          TicketCommentRepository comments,
                          UserAccountRepository users,
                          NotificationService notifications) {
        this.tickets = tickets;
        this.comments = comments;
        this.users = users;
        this.notifications = notifications;
    }

    public CommentResponse createComment(AuthenticatedUser principal, UUID ticketId,
                                         CreateCommentRequest request) {
        Ticket ticket = tickets.findWithDetailsById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));

        checkCommentAccess(principal, ticket);

        if (principal.role() == UserRole.PLATFORM_ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "PLATFORM_ADMIN cannot create comments");
        }

        if (principal.role() == UserRole.CLIENT_USER
                && request.visibility() == CommentVisibility.INTERNAL) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "CLIENT_USER cannot create INTERNAL comments");
        }

        UserAccount author = users.findWithOrganizationById(principal.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        TicketComment comment = new TicketComment();
        comment.setId(UUID.randomUUID());
        comment.setTicket(ticket);
        comment.setOrganization(ticket.getOrganization());
        comment.setAuthor(author);
        comment.setVisibility(request.visibility());
        comment.setBody(request.body());

        TicketComment saved = comments.save(comment);
        if (saved.getVisibility() == CommentVisibility.CLIENT_VISIBLE
                && principal.role() == UserRole.CLIENT_USER) {
            UUID recipientId = ticket.getAssignee() != null ? ticket.getAssignee().getId() : null;
            notifications.enqueue(ticket.getOrganization(), NotificationEventType.CLIENT_COMMENT_ADDED,
                    recipientId, ticket.getId(), null, ticket.getTitle());
        }
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CommentResponse> listComments(AuthenticatedUser principal, UUID ticketId) {
        Ticket ticket = tickets.findWithDetailsById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));

        checkCommentAccess(principal, ticket);

        if (principal.role() == UserRole.CLIENT_USER) {
            return comments.findByTicketIdAndVisibilityWithAuthor(ticketId, CommentVisibility.CLIENT_VISIBLE)
                    .stream().map(this::toResponse).toList();
        }
        return comments.findByTicketIdWithAuthor(ticketId)
                .stream().map(this::toResponse).toList();
    }

    private void checkCommentAccess(AuthenticatedUser principal, Ticket ticket) {
        boolean allowed = switch (principal.role()) {
            case PLATFORM_ADMIN -> true;
            case COMPANY_MANAGER, STAFF ->
                    ticket.getOrganization().getId().equals(principal.organizationId());
            case CLIENT_USER -> ticket.getOrganization().getId().equals(principal.organizationId())
                    && ticket.getClient().getId().equals(principal.userId());
        };
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }

    private CommentResponse toResponse(TicketComment c) {
        UserAccount author = c.getAuthor();
        return new CommentResponse(
                c.getId(),
                c.getTicket().getId(),
                author.getId(),
                author.getFullName(),
                author.getEmail(),
                author.getRole(),
                c.getVisibility(),
                c.getBody(),
                c.getCreatedAt(),
                c.getUpdatedAt());
    }
}
