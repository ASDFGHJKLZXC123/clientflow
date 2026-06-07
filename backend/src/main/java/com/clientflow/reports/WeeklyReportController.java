package com.clientflow.reports;

import com.clientflow.auth.AuthenticatedUser;
import com.clientflow.reports.dto.GenerateReportRequest;
import com.clientflow.reports.dto.WeeklyReportResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/reports/weekly")
public class WeeklyReportController {

    private final WeeklyReportService service;

    public WeeklyReportController(WeeklyReportService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WeeklyReportResponse generate(
            @Valid @RequestBody GenerateReportRequest request, Authentication authentication) {
        return service.generate(principal(authentication), request);
    }

    @GetMapping
    public List<WeeklyReportResponse> list(Authentication authentication) {
        return service.list(principal(authentication));
    }

    @GetMapping("/{id}")
    public WeeklyReportResponse getById(@PathVariable UUID id, Authentication authentication) {
        return service.getById(principal(authentication), id);
    }

    private AuthenticatedUser principal(Authentication authentication) {
        if (authentication == null
                || !(authentication.getPrincipal() instanceof AuthenticatedUser principal)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        return principal;
    }
}
