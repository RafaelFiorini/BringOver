package app.bringover.domain.lead.ingestion;

import app.bringover.domain.lead.LeadSource;
import java.math.BigDecimal;
import java.util.Map;

public record LeadIngestionRecord(
        String fullName,
        String phone,
        String email,
        LeadSource source,
        String externalId,
        String campaignName,
        String propertyInterestType,
        String targetRegion,
        BigDecimal budgetMin,
        BigDecimal budgetMax,
        Map<String, Object> rawPayload
) {
}
