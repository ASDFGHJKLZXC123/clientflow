package com.clientflow.tickets.dto;

import com.clientflow.tickets.TicketStatus;
import jakarta.validation.constraints.NotNull;

public record StatusTransitionRequest(@NotNull TicketStatus status) {}
