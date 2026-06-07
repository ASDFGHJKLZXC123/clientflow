package com.clientflow.dashboard;

public record DashboardSummaryResponse(
        long openTickets,
        long overdueTickets,
        long dueToday,
        long waitingOnClient,
        long resolvedThisWeek,
        Double averageResolutionHours
) {}
