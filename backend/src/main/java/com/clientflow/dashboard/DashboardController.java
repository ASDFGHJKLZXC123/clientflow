package com.clientflow.dashboard;

import com.clientflow.auth.AuthenticatedUser;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    public DashboardSummaryResponse summary(@AuthenticationPrincipal AuthenticatedUser principal) {
        return dashboardService.summary(principal);
    }

    @GetMapping("/workload")
    public List<DashboardWorkloadRow> workload(@AuthenticationPrincipal AuthenticatedUser principal) {
        return dashboardService.workload(principal);
    }

    @GetMapping("/activity")
    public List<DashboardActivityRow> activity(@AuthenticationPrincipal AuthenticatedUser principal) {
        return dashboardService.activity(principal);
    }
}
