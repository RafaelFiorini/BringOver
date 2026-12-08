package app.bringover.domain.analytics.dto;

import app.bringover.domain.lead.DuplicateStatus;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.LeadStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record DashboardOverview(
            long totalLeads,
            long unassignedLeads,
            long pendingDuplicateReviews,
            long wonLeads,
            long lostLeads,
            double conversionRatePercent,
            Double averageFirstContactMinutes,
            Map<LeadStatus, Long> byStatus,
            Map<LeadSource, Long> bySource
    ) {
    }

    public record BrokerPerformance(
            Long brokerId,
            String brokerName,
            long totalAssigned,
            long uncontactedNew,
            long wonCount,
            double conversionRatePercent,
            Double averageFirstContactMinutes,
            long slaBreachCount,
            long totalReassignments
    ) {
    }

    public record LeadStatusReportRow(
            Long id,
            String fullName,
            String phoneE164,
            String email,
            LeadStatus status,
            LeadSource source,
            String campaignName,
            String propertyInterestType,
            String targetRegion,
            BigDecimal budgetMin,
            BigDecimal budgetMax,
            String assignedBrokerName,
            DuplicateStatus duplicateStatus,
            int reassignmentCount,
            Instant createdAt,
            Instant firstContactAt,
            Instant lastInteractionAt,
            Long firstContactMinutes
    ) {
    }
}
