package app.bringover.domain.lead.dto;

import app.bringover.domain.lead.DuplicateStatus;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.LeadStatus;
import java.time.LocalDate;
import java.util.List;

/** Query-string filters for the lead list (all optional). */
public record LeadFilter(
        List<LeadStatus> status,
        LeadSource source,
        Long assignedBrokerId,
        Boolean unassigned,
        DuplicateStatus duplicateStatus,
        String region,
        String q,
        LocalDate createdFrom,
        LocalDate createdTo
) {
}
