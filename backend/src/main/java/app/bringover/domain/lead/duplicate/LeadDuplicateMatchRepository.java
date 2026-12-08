package app.bringover.domain.lead.duplicate;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeadDuplicateMatchRepository extends JpaRepository<LeadDuplicateMatch, Long> {

    /** Matches where the lead is either the newer record or the older one it collided with. */
    @Query("""
            SELECT m FROM LeadDuplicateMatch m
            WHERE m.lead.id = :leadId OR m.matchedLead.id = :leadId
            ORDER BY m.createdAt ASC, m.id ASC
            """)
    List<LeadDuplicateMatch> findAllInvolving(@Param("leadId") Long leadId);

    boolean existsByLeadIdAndMatchedLeadIdAndMatchField(Long leadId, Long matchedLeadId, MatchField field);

    long countByLeadIdAndResolution(Long leadId, DuplicateResolution resolution);
}
