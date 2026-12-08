package app.bringover.domain.automation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AutomationJobRepository extends JpaRepository<AutomationJob, Long> {

    @Query("""
            SELECT j FROM AutomationJob j
            WHERE j.jobType = :jobType
              AND j.status = 'PENDING'
              AND j.scheduledFor <= :now
            ORDER BY j.scheduledFor ASC, j.id ASC
            """)
    List<AutomationJob> findDueJobs(
            @Param("jobType") AutomationJobType jobType,
            @Param("now") Instant now
    );

    @Query("""
            SELECT j FROM AutomationJob j
            WHERE j.lead.id = :leadId
              AND j.rule.id = :ruleId
              AND j.status <> 'CANCELLED'
              AND j.createdAt >= :since
            ORDER BY j.stepNumber DESC, j.createdAt DESC
            """)
    List<AutomationJob> findActiveJobsSince(
            @Param("leadId") Long leadId,
            @Param("ruleId") Long ruleId,
            @Param("since") Instant since
    );

    boolean existsByLeadIdAndRuleIdAndScheduledForGreaterThanEqualAndStatusNot(
            Long leadId,
            Long ruleId,
            Instant since,
            AutomationJobStatus excludedStatus
    );

    List<AutomationJob> findAllByLeadIdAndStatus(Long leadId, AutomationJobStatus status);

    @Query("""
            SELECT j FROM AutomationJob j
            WHERE (:status IS NULL OR j.status = :status)
              AND (:jobType IS NULL OR j.jobType = :jobType)
              AND (:leadId IS NULL OR j.lead.id = :leadId)
            ORDER BY j.scheduledFor DESC, j.id DESC
            """)
    Page<AutomationJob> findAllFiltered(
            @Param("status") AutomationJobStatus status,
            @Param("jobType") AutomationJobType jobType,
            @Param("leadId") Long leadId,
            Pageable pageable
    );

    Optional<AutomationJob> findTopByLeadIdAndRuleIdAndStatusNotOrderByCreatedAtDesc(
            Long leadId,
            Long ruleId,
            AutomationJobStatus excludedStatus
    );

    Optional<AutomationJob> findByExternalMessageId(String externalMessageId);
}
