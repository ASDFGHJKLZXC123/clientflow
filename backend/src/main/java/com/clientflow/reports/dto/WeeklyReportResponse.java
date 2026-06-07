package com.clientflow.reports.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record WeeklyReportResponse(
        UUID id,
        UUID organizationId,
        String organizationName,
        UUID clientId,
        String clientName,
        UUID generatedById,
        String generatedByName,
        LocalDate periodStart,
        LocalDate periodEnd,
        String title,
        String contentMarkdown,
        Instant createdAt,
        Instant updatedAt) {}
