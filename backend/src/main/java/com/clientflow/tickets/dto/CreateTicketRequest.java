package com.clientflow.tickets.dto;

import com.clientflow.tickets.TicketCategory;
import com.clientflow.tickets.TicketPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateTicketRequest(
        @NotBlank String title,
        String description,
        @NotNull TicketCategory category,
        @NotNull TicketPriority priority) {}
