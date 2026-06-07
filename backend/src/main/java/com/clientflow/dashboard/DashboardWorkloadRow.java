package com.clientflow.dashboard;

import com.clientflow.users.UserRole;
import java.util.UUID;

public record DashboardWorkloadRow(
        UUID userId,
        String name,
        String email,
        UserRole role,
        long openTickets,
        long highPriorityTickets,
        long overdueTickets,
        Double averageResolutionHours
) {}
