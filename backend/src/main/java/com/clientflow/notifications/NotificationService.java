package com.clientflow.notifications;

import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.organizations.Organization;
import com.clientflow.users.UserRole;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class NotificationService {

    private final NotificationJobRepository jobs;

    public NotificationService(NotificationJobRepository jobs) {
        this.jobs = jobs;
    }

    public NotificationJob enqueue(
            Organization organization,
            NotificationEventType eventType,
            UUID recipientId,
            UUID ticketId,
            UUID reportId,
            String payload) {
        NotificationJob job = new NotificationJob();
        job.setId(UUID.randomUUID());
        job.setOrganization(organization);
        job.setEventType(eventType);
        job.setStatus(NotificationStatus.PENDING);
        job.setRecipientId(recipientId);
        job.setTicketId(ticketId);
        job.setReportId(reportId);
        job.setPayload(payload);
        return jobs.save(job);
    }

    @Transactional(readOnly = true)
    public List<NotificationJobResponse> list(AuthenticatedUser principal) {
        if (principal.role() == UserRole.CLIENT_USER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        List<NotificationJob> result = switch (principal.role()) {
            case PLATFORM_ADMIN -> jobs.findAllByOrderByCreatedAtDesc();
            case COMPANY_MANAGER, STAFF ->
                    jobs.findByOrganization_IdOrderByCreatedAtDesc(principal.organizationId());
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        };
        return result.stream().map(this::toResponse).toList();
    }

    private NotificationJobResponse toResponse(NotificationJob j) {
        return new NotificationJobResponse(
                j.getId(),
                j.getOrganization().getId(),
                j.getEventType(),
                j.getStatus(),
                j.getRecipientId(),
                j.getTicketId(),
                j.getReportId(),
                j.getPayload(),
                j.getCreatedAt(),
                j.getUpdatedAt());
    }
}
