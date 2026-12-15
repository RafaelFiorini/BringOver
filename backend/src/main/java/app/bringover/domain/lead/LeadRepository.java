package app.bringover.domain.lead;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeadRepository extends JpaRepository<Lead, Long>, JpaSpecificationExecutor<Lead> {

    @Query("SELECT l FROM Lead l WHERE l.phoneE164 = :phone AND l.id <> :excludeId ORDER BY l.createdAt ASC")
    List<Lead> findOthersByPhone(@Param("phone") String phone, @Param("excludeId") Long excludeId);

    @Query("SELECT l FROM Lead l WHERE LOWER(l.email) = LOWER(:email) AND l.id <> :excludeId ORDER BY l.createdAt ASC")
    List<Lead> findOthersByEmail(@Param("email") String email, @Param("excludeId") Long excludeId);

    long countByAssignedBrokerIdAndStatus(Long assignedBrokerId, LeadStatus status);

    @Query("""
            SELECT l FROM Lead l
            WHERE l.status = 'NEW'
              AND l.firstContactAt IS NULL
              AND l.slaDeadlineAt IS NOT NULL
              AND l.slaDeadlineAt <= :now
            ORDER BY l.slaDeadlineAt ASC
            """)
    List<Lead> findSlaBreachedLeads(@Param("now") Instant now);

    @Query("""
            SELECT l FROM Lead l
            WHERE l.status = 'NEW'
              AND l.firstContactAt IS NULL
              AND l.assignedBroker IS NOT NULL
              AND l.slaWarningSentAt IS NULL
              AND l.slaDeadlineAt > :now
              AND l.slaDeadlineAt <= :warningHorizon
            ORDER BY l.slaDeadlineAt ASC
            """)
    List<Lead> findLeadsApproachingSla(
            @Param("now") Instant now,
            @Param("warningHorizon") Instant warningHorizon
    );

    List<Lead> findAllByStatusNotIn(Collection<LeadStatus> excludedStatuses);

    List<Lead> findAllByPhoneE164OrderByCreatedAtDesc(String phoneE164);

    List<Lead> findAllByStatusAndAssignedBrokerIsNullOrderByCreatedAtAsc(LeadStatus status);

    @Query("""
            SELECT l FROM Lead l
            JOIN FETCH l.assignedBroker b
            WHERE l.phoneE164 = :phone
              AND l.id <> :excludeId
              AND l.status NOT IN :excludedStatuses
              AND b.active = true
            ORDER BY l.createdAt DESC, l.id DESC
            """)
    List<Lead> findActiveStickyLeadsByPhone(
            @Param("phone") String phone,
            @Param("excludeId") Long excludeId,
            @Param("excludedStatuses") Collection<LeadStatus> excludedStatuses
    );
}
