package app.bringover.domain.analytics;

import app.bringover.domain.analytics.dto.AnalyticsDtos;
import app.bringover.domain.lead.DuplicateStatus;
import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadAccessPolicy;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.LeadSpecifications;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.lead.dto.LeadFilter;
import app.bringover.domain.lead.timeline.InteractionType;
import app.bringover.domain.lead.timeline.LeadInteraction;
import app.bringover.domain.lead.timeline.LeadInteractionRepository;
import app.bringover.domain.user.User;
import app.bringover.security.UserPrincipal;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {

    private final LeadRepository leadRepository;
    private final LeadInteractionRepository interactionRepository;
    private final LeadAccessPolicy accessPolicy;

    public AnalyticsService(
            LeadRepository leadRepository,
            LeadInteractionRepository interactionRepository,
            LeadAccessPolicy accessPolicy
    ) {
        this.leadRepository = leadRepository;
        this.interactionRepository = interactionRepository;
        this.accessPolicy = accessPolicy;
    }

    @Transactional(readOnly = true)
    public AnalyticsDtos.DashboardOverview getOverview(UserPrincipal actor, LeadFilter filter) {
        List<Lead> leads = loadScopedLeads(actor, filter);

        Map<LeadStatus, Long> byStatus = new EnumMap<>(LeadStatus.class);
        for (LeadStatus s : LeadStatus.values()) {
            byStatus.put(s, 0L);
        }
        Map<LeadSource, Long> bySource = new EnumMap<>(LeadSource.class);
        for (LeadSource src : LeadSource.values()) {
            bySource.put(src, 0L);
        }

        long unassigned = 0;
        long pendingDuplicates = 0;
        long won = 0;
        long lost = 0;
        long contactCount = 0;
        long totalContactMinutes = 0;

        for (Lead lead : leads) {
            byStatus.merge(lead.getStatus(), 1L, Long::sum);
            bySource.merge(lead.getSource(), 1L, Long::sum);

            if (lead.getAssignedBroker() == null) unassigned++;
            if (lead.getDuplicateStatus() == DuplicateStatus.PENDING_REVIEW) pendingDuplicates++;
            if (lead.getStatus() == LeadStatus.WON) won++;
            if (lead.getStatus() == LeadStatus.LOST) lost++;

            Long mins = computeFirstContactMinutes(lead);
            if (mins != null) {
                totalContactMinutes += mins;
                contactCount++;
            }
        }

        long total = leads.size();
        double conversionRate = total > 0 ? round2((won * 100.0) / total) : 0.0;
        Double avgFirstContact = contactCount > 0 ? round2((double) totalContactMinutes / contactCount) : null;

        return new AnalyticsDtos.DashboardOverview(
                total,
                unassigned,
                pendingDuplicates,
                won,
                lost,
                conversionRate,
                avgFirstContact,
                byStatus,
                bySource
        );
    }

    @Transactional(readOnly = true)
    public List<AnalyticsDtos.BrokerPerformance> getBrokerLeaderboard(UserPrincipal actor, LeadFilter filter) {
        List<Lead> leads = loadScopedLeads(actor, filter);
        if (leads.isEmpty()) {
            return List.of();
        }

        List<Long> leadIds = leads.stream().map(Lead::getId).toList();
        Map<Long, Long> slaBreachesByBroker = new HashMap<>();
        for (LeadInteraction breach : interactionRepository.findAllByLeadIdInAndType(leadIds, InteractionType.SLA_BREACH)) {
            if (breach.getMetadata() != null && breach.getMetadata().get("brokerId") instanceof Number n) {
                slaBreachesByBroker.merge(n.longValue(), 1L, Long::sum);
            }
        }

        Map<Long, BrokerAccumulator> grouped = new LinkedHashMap<>();
        for (Lead lead : leads) {
            User broker = lead.getAssignedBroker();
            if (broker == null) continue;
            BrokerAccumulator acc = grouped.computeIfAbsent(
                    broker.getId(),
                    id -> new BrokerAccumulator(id, broker.getFullName())
            );
            acc.totalAssigned++;
            if (lead.getStatus() == LeadStatus.NEW) acc.uncontactedNew++;
            if (lead.getStatus() == LeadStatus.WON) acc.wonCount++;
            acc.totalReassignments += lead.getReassignmentCount();

            Long mins = computeFirstContactMinutes(lead);
            if (mins != null) {
                acc.contactCount++;
                acc.totalContactMinutes += mins;
            }
        }

        return grouped.values().stream()
                .map(acc -> new AnalyticsDtos.BrokerPerformance(
                        acc.brokerId,
                        acc.brokerName,
                        acc.totalAssigned,
                        acc.uncontactedNew,
                        acc.wonCount,
                        acc.totalAssigned > 0 ? round2((acc.wonCount * 100.0) / acc.totalAssigned) : 0.0,
                        acc.contactCount > 0 ? round2((double) acc.totalContactMinutes / acc.contactCount) : null,
                        slaBreachesByBroker.getOrDefault(acc.brokerId, 0L),
                        acc.totalReassignments
                ))
                .sorted(Comparator
                        .comparingLong(AnalyticsDtos.BrokerPerformance::wonCount).reversed()
                        .thenComparingLong(AnalyticsDtos.BrokerPerformance::slaBreachCount)
                        .thenComparing(AnalyticsDtos.BrokerPerformance::brokerName))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AnalyticsDtos.LeadStatusReportRow> getLeadStatusReport(UserPrincipal actor, LeadFilter filter) {
        return loadScopedLeads(actor, filter).stream()
                .map(lead -> new AnalyticsDtos.LeadStatusReportRow(
                        lead.getId(),
                        lead.getFullName(),
                        lead.getPhoneE164(),
                        lead.getEmail(),
                        lead.getStatus(),
                        lead.getSource(),
                        lead.getCampaignName(),
                        lead.getPropertyInterestType(),
                        lead.getTargetRegion(),
                        lead.getBudgetMin(),
                        lead.getBudgetMax(),
                        lead.getAssignedBroker() != null ? lead.getAssignedBroker().getFullName() : null,
                        lead.getDuplicateStatus(),
                        lead.getReassignmentCount(),
                        lead.getCreatedAt(),
                        lead.getFirstContactAt(),
                        lead.getLastInteractionAt(),
                        computeFirstContactMinutes(lead)
                ))
                .toList();
    }

    private List<Lead> loadScopedLeads(UserPrincipal actor, LeadFilter filter) {
        Specification<Lead> spec = Specification.where(accessPolicy.scope(actor))
                .and(LeadSpecifications.matching(filter));
        return leadRepository.findAll(spec, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    private Long computeFirstContactMinutes(Lead lead) {
        if (lead.getFirstContactAt() == null) return null;
        Instant start = lead.getAssignedAt() != null ? lead.getAssignedAt() : lead.getCreatedAt();
        if (start == null) return null;
        long mins = Duration.between(start, lead.getFirstContactAt()).toMinutes();
        return Math.max(0L, mins);
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static final class BrokerAccumulator {
        final Long brokerId;
        final String brokerName;
        long totalAssigned;
        long uncontactedNew;
        long wonCount;
        long contactCount;
        long totalContactMinutes;
        long totalReassignments;

        BrokerAccumulator(Long brokerId, String brokerName) {
            this.brokerId = brokerId;
            this.brokerName = brokerName;
        }
    }
}
