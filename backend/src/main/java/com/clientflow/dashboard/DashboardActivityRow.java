package com.clientflow.dashboard;

import com.clientflow.tickets.TicketPriority;
import com.clientflow.tickets.TicketSlaStatus;
import com.clientflow.tickets.TicketStatus;
import java.time.Instant;
import java.util.UUID;

public record DashboardActivityRow(
        UUID id,
        String title,
        TicketStatus status,
        TicketPriority priority,
        TicketSlaStatus slaStatus,
        String clientName,
        String assigneeName,
        Instant updatedAt,
        Instant activeDueAt
) {}
