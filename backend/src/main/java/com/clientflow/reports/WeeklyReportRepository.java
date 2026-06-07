package com.clientflow.reports;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WeeklyReportRepository extends JpaRepository<WeeklyReport, UUID> {

    @EntityGraph(attributePaths = {"organization", "client", "generatedBy"})
    Optional<WeeklyReport> findWithDetailsById(UUID id);

    @EntityGraph(attributePaths = {"organization", "client", "generatedBy"})
    List<WeeklyReport> findByOrganization_IdOrderByCreatedAtDesc(UUID organizationId);

    @EntityGraph(attributePaths = {"organization", "client", "generatedBy"})
    List<WeeklyReport> findAllByOrderByCreatedAtDesc();
}
