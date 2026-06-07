package com.clientflow.notifications;

import java.time.Instant;
import java.util.UUID;

public record NotificationJobResponse(
        UUID id,
        UUID organizationId,
        NotificationEventType eventType,
        NotificationStatus status,
        UUID recipientId,
        UUID ticketId,
        UUID reportId,
        String payload,
        Instant createdAt,
        Instant updatedAt) {
}
