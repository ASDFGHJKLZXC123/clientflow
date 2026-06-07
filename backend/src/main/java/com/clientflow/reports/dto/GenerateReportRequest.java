package com.clientflow.reports.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

public record GenerateReportRequest(
        @NotNull UUID clientId,
        @NotNull LocalDate periodStart,
        @NotNull LocalDate periodEnd) {}
