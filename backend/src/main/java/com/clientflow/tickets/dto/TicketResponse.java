package com.clientflow.tickets.dto;

import com.clientflow.tickets.TicketCategory;
import com.clientflow.tickets.TicketPriority;
import com.clientflow.tickets.TicketSlaStatus;
import com.clientflow.tickets.TicketStatus;
import java.time.Instant;
import java.util.UUID;

public record TicketResponse(
        UUID id,
        UUID organizationId,
        String organizationName,
        UUID clientId,
        String clientName,
        String clientEmail,
        UUID assigneeId,
        String assigneeName,
        String assigneeEmail,
        String title,
        String description,
        TicketCategory category,
        TicketPriority priority,
        TicketStatus status,
        TicketSlaStatus slaStatus,
        Instant firstResponseDueAt,
        Instant resolutionDueAt,
        Instant createdAt,
        Instant updatedAt) {}
