package app.bringover.domain.lead.timeline;

import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LeadInteractionRepository extends JpaRepository<LeadInteraction, Long> {

    Page<LeadInteraction> findByLeadIdOrderByCreatedAtDescIdDesc(Long leadId, Pageable pageable);

    List<LeadInteraction> findAllByLeadIdAndTypeIn(Long leadId, Collection<InteractionType> types);

    List<LeadInteraction> findAllByLeadIdInAndType(Collection<Long> leadIds, InteractionType type);
}
