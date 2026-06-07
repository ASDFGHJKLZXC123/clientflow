package com.clientflow.tickets.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record AssignTicketRequest(@NotNull UUID assigneeId) {}
