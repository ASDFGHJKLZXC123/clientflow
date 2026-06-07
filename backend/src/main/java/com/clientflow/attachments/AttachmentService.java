package com.clientflow.attachments;

import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.tickets.Ticket;
import com.clientflow.tickets.TicketRepository;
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
public class AttachmentService {

    private final AttachmentRepository attachments;
    private final TicketRepository tickets;
    private final UserAccountRepository users;

    public AttachmentService(AttachmentRepository attachments,
                              TicketRepository tickets,
                              UserAccountRepository users) {
        this.attachments = attachments;
        this.tickets = tickets;
        this.users = users;
    }

    public AttachmentResponse create(AuthenticatedUser principal, UUID ticketId,
                                     CreateAttachmentRequest request) {
        if (principal.role() == UserRole.PLATFORM_ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Platform admin cannot upload attachments");
        }
        Ticket ticket = tickets.findWithDetailsById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));
        checkAccess(principal, ticket);

        UserAccount uploader = users.findWithOrganizationById(principal.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        Attachment attachment = new Attachment();
        attachment.setId(UUID.randomUUID());
        attachment.setOrganization(ticket.getOrganization());
        attachment.setTicket(ticket);
        attachment.setUploadedBy(uploader);
        attachment.setFileName(request.fileName());
        attachment.setContentType(request.contentType());
        attachment.setSizeBytes(request.sizeBytes());
        attachment.setStoragePath(request.storagePath());

        return toResponse(attachments.save(attachment));
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> list(AuthenticatedUser principal, UUID ticketId) {
        Ticket ticket = tickets.findWithDetailsById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));
        checkVisibility(principal, ticket);
        return attachments.findByTicket_IdOrderByCreatedAtDesc(ticketId)
                .stream().map(this::toResponse).toList();
    }

    private void checkAccess(AuthenticatedUser principal, Ticket ticket) {
        boolean allowed = switch (principal.role()) {
            case COMPANY_MANAGER, STAFF ->
                    ticket.getOrganization().getId().equals(principal.organizationId());
            case CLIENT_USER -> ticket.getOrganization().getId().equals(principal.organizationId())
                    && ticket.getClient().getId().equals(principal.userId());
            default -> false;
        };
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }

    private void checkVisibility(AuthenticatedUser principal, Ticket ticket) {
        boolean visible = switch (principal.role()) {
            case PLATFORM_ADMIN -> true;
            case COMPANY_MANAGER, STAFF ->
                    ticket.getOrganization().getId().equals(principal.organizationId());
            case CLIENT_USER -> ticket.getOrganization().getId().equals(principal.organizationId())
                    && ticket.getClient().getId().equals(principal.userId());
        };
        if (!visible) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }

    private AttachmentResponse toResponse(Attachment a) {
        return new AttachmentResponse(
                a.getId(),
                a.getOrganization().getId(),
                a.getTicket().getId(),
                a.getUploadedBy().getId(),
                a.getUploadedBy().getFullName(),
                a.getFileName(),
                a.getContentType(),
                a.getSizeBytes(),
                a.getStoragePath(),
                a.getCreatedAt());
    }
}
