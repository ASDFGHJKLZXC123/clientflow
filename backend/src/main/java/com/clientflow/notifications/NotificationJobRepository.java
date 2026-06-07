package com.clientflow.notifications;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationJobRepository extends JpaRepository<NotificationJob, UUID> {

    List<NotificationJob> findByStatusOrderByCreatedAtDesc(NotificationStatus status);

    List<NotificationJob> findByOrganization_IdOrderByCreatedAtDesc(UUID organizationId);

    List<NotificationJob> findAllByOrderByCreatedAtDesc();

    boolean existsByEventTypeAndTicketId(NotificationEventType eventType, UUID ticketId);
}
