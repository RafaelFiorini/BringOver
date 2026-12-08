package app.bringover.domain.lead.ingestion.dto;

import app.bringover.domain.lead.DuplicateStatus;
import app.bringover.domain.lead.Lead;

/** Minimal response for public web forms so internal CRM data is never leaked. */
public record WebFormLeadResponse(
        Long id,
        String status,
        boolean received
) {
    public static WebFormLeadResponse from(Lead lead) {
        return new WebFormLeadResponse(
                lead.getId(),
                lead.getDuplicateStatus() == DuplicateStatus.PENDING_REVIEW ? "RECEIVED_FLAGGED" : "RECEIVED",
                true
        );
    }
}
