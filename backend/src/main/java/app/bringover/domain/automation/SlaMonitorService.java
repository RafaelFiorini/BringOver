package app.bringover.domain.automation;

import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.timeline.InteractionType;
import app.bringover.domain.lead.timeline.LeadInteraction;
import app.bringover.domain.lead.timeline.LeadInteractionRepository;
import app.bringover.domain.lead.timeline.TimelineService;
import app.bringover.domain.notification.NotificationEvent;
import app.bringover.domain.notification.RealtimeNotificationService;
import app.bringover.domain.rules.BusinessRule;
import app.bringover.domain.rules.BusinessRuleRepository;
import app.bringover.domain.rules.LeadRoutingService;
import app.bringover.domain.rules.RoutingStrategy;
import app.bringover.domain.rules.RuleCategory;
import app.bringover.domain.rules.RuleConditionEvaluator;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Monitors uncontacted NEW leads whose configurable SLA deadline has expired.
 * Logs SLA_BREACH, reassigns to the next eligible broker (excluding previous assignees),
 * or escalates to fallback_manager_id once max_reassignments is reached.
 */
@Service
public class SlaMonitorService {

    private static final Logger log = LoggerFactory.getLogger(SlaMonitorService.class);

    public record SlaSweepResult(int breachedCount, int reassignedCount, int escalatedCount, int warningsSent) {
    }

    private final LeadRepository leadRepository;
    private final LeadInteractionRepository interactionRepository;
    private final BusinessRuleRepository ruleRepository;
    private final AutomationJobRepository jobRepository;
    private final UserRepository userRepository;
    private final RuleConditionEvaluator conditionEvaluator;
    private final LeadRoutingService routingService;
    private final TimelineService timeline;
    private final RealtimeNotificationService notificationService;
    private final Clock clock;
    private final boolean automationEnabled;
    private final long defaultSlaMinutes;
    private final long defaultWarningMinutes;
    private final int defaultMaxReassignments;

    public SlaMonitorService(
            LeadRepository leadRepository,
            LeadInteractionRepository interactionRepository,
            BusinessRuleRepository ruleRepository,
            AutomationJobRepository jobRepository,
            UserRepository userRepository,
            RuleConditionEvaluator conditionEvaluator,
            LeadRoutingService routingService,
            TimelineService timeline,
            RealtimeNotificationService notificationService,
            Clock clock,
            @Value("${app.automation.enabled:true}") boolean automationEnabled,
            @Value("${app.leads.default-sla-minutes:60}") long defaultSlaMinutes,
            @Value("${app.automation.sla-warning-minutes:15}") long defaultWarningMinutes,
            @Value("${app.automation.default-max-reassignments:3}") int defaultMaxReassignments
    ) {
        this.leadRepository = leadRepository;
        this.interactionRepository = interactionRepository;
        this.ruleRepository = ruleRepository;
        this.jobRepository = jobRepository;
        this.userRepository = userRepository;
        this.conditionEvaluator = conditionEvaluator;
        this.routingService = routingService;
        this.timeline = timeline;
        this.notificationService = notificationService;
        this.clock = clock;
        this.automationEnabled = automationEnabled;
        this.defaultSlaMinutes = defaultSlaMinutes;
        this.defaultWarningMinutes = defaultWarningMinutes;
        this.defaultMaxReassignments = defaultMaxReassignments;
    }

    @Scheduled(fixedDelayString = "${app.automation.sla-check-interval-ms:60000}")
    @Transactional
    public void scheduledSweep() {
        if (!automationEnabled) {
            return;
        }
        SlaSweepResult result = processBreachedSlas();
        if (result.breachedCount() > 0) {
            log.info("SLA sweep processed {} breached lead(s): {} reassigned, {} escalated.",
                    result.breachedCount(), result.reassignedCount(), result.escalatedCount());
        }
    }

    @Transactional
    public SlaSweepResult processBreachedSlas() {
        Instant now = Instant.now(clock);
        int warningsSent = sendSlaWarnings(now);

        List<Lead> breached = leadRepository.findSlaBreachedLeads(now);
        if (breached.isEmpty()) {
            return new SlaSweepResult(0, 0, 0, warningsSent);
        }

        List<BusinessRule> slaRules = ruleRepository
                .findAllByRuleCategoryAndActiveTrueOrderByPriorityAscIdAsc(RuleCategory.SLA_REASSIGNMENT);

        int reassigned = 0;
        int escalated = 0;

        for (Lead lead : breached) {
            BusinessRule matchedRule = findMatchingRule(slaRules, lead).orElse(null);
            Map<String, Object> actions = matchedRule != null ? matchedRule.getActionsJson() : Map.of();

            long timeoutMinutes = parseLong(actions.get("timeout_minutes"), defaultSlaMinutes);
            int maxReassignments = (int) parseLong(actions.get("max_reassignments"), defaultMaxReassignments);
            Long fallbackManagerId = parseNullableLong(actions.get("fallback_manager_id"));
            List<Long> targetUserIds = extractLongList(actions.get("target_user_ids"));
            boolean respectWorkingHours = parseBoolean(actions.get("respect_working_hours"), true);

            User previousBroker = lead.getAssignedBroker();
            Map<String, Object> breachMeta = new LinkedHashMap<>();
            if (previousBroker != null) {
                breachMeta.put("brokerId", previousBroker.getId());
                breachMeta.put("brokerName", previousBroker.getFullName());
            }
            breachMeta.put("slaDeadlineAt", lead.getSlaDeadlineAt().toString());
            if (matchedRule != null) {
                breachMeta.put("ruleId", matchedRule.getId());
            }

            timeline.record(
                    lead,
                    null,
                    InteractionType.SLA_BREACH,
                    "SLA expirado sem primeiro contato"
                            + (previousBroker != null ? " (corretor: " + previousBroker.getFullName() + ")" : "") + ".",
                    breachMeta
            );

            boolean didReassign = false;
            if (lead.getReassignmentCount() < maxReassignments) {
                Set<Long> excludedBrokers = collectPreviousBrokerIds(lead);
                Optional<User> nextBrokerOpt = routingService.selectEligibleBroker(
                        targetUserIds, excludedBrokers, RoutingStrategy.ROUND_ROBIN, Map.of(), respectWorkingHours
                );

                if (nextBrokerOpt.isPresent()) {
                    User nextBroker = nextBrokerOpt.get();
                    lead.setAssignedBroker(nextBroker);
                    lead.setAssignedAt(now);
                    lead.setReassignmentCount(lead.getReassignmentCount() + 1);
                    lead.setSlaDeadlineAt(now.plus(timeoutMinutes, ChronoUnit.MINUTES));
                    lead.setSlaWarningSentAt(null);
                    leadRepository.save(lead);

                    nextBroker.setLastAssignedAt(now);
                    userRepository.save(nextBroker);

                    Map<String, Object> reassignMeta = new LinkedHashMap<>();
                    if (previousBroker != null) reassignMeta.put("fromBrokerId", previousBroker.getId());
                    reassignMeta.put("toBrokerId", nextBroker.getId());
                    reassignMeta.put("reassignmentCount", lead.getReassignmentCount());
                    reassignMeta.put("nextSlaMinutes", timeoutMinutes);

                    timeline.record(
                            lead,
                            null,
                            InteractionType.REASSIGNED,
                            "Lead reatribuído automaticamente por SLA para " + nextBroker.getFullName() + ".",
                            reassignMeta
                    );
                    recordSlaAuditJob(lead, matchedRule, now, "REASSIGNED", reassignMeta);

                    if (previousBroker != null) {
                        notificationService.notifyUser(
                                previousBroker.getId(),
                                new NotificationEvent(
                                        "SLA_BREACHED",
                                        "SLA expirado: " + lead.getFullName(),
                                        "O lead foi reatribuído automaticamente para outro corretor por falta de 1º contato.",
                                        lead.getId(),
                                        previousBroker.getId(),
                                        now,
                                        reassignMeta
                                )
                        );
                    }
                    notificationService.notifyUser(
                            nextBroker.getId(),
                            new NotificationEvent(
                                    "SLA_REASSIGNED",
                                    "Lead reatribuído para você: " + lead.getFullName(),
                                    "Faça o 1º contato dentro de " + timeoutMinutes + " minutos.",
                                    lead.getId(),
                                    nextBroker.getId(),
                                    now,
                                    reassignMeta
                            )
                    );

                    reassigned++;
                    didReassign = true;
                }
            }

            if (!didReassign) {
                escalateToManager(lead, previousBroker, fallbackManagerId, matchedRule, now);
                escalated++;
            }
        }

        return new SlaSweepResult(breached.size(), reassigned, escalated, warningsSent);
    }

    private int sendSlaWarnings(Instant now) {
        Instant horizon = now.plus(defaultWarningMinutes, ChronoUnit.MINUTES);
        List<Lead> approaching = leadRepository.findLeadsApproachingSla(now, horizon);
        for (Lead lead : approaching) {
            User broker = lead.getAssignedBroker();
            if (broker == null) continue;
            long remaining = Math.max(1, Duration.between(now, lead.getSlaDeadlineAt()).toMinutes());
            lead.setSlaWarningSentAt(now);
            leadRepository.save(lead);

            notificationService.notifyUser(
                    broker.getId(),
                    new NotificationEvent(
                            "SLA_WARNING",
                            "SLA próximo do vencimento: " + lead.getFullName(),
                            "Faltam " + remaining + " min para o 1º contato antes da reatribuição automática.",
                            lead.getId(),
                            broker.getId(),
                            now,
                            Map.of("remainingMinutes", remaining, "slaDeadlineAt", lead.getSlaDeadlineAt().toString())
                    )
            );
        }
        return approaching.size();
    }

    private void escalateToManager(
            Lead lead,
            User previousBroker,
            Long fallbackManagerId,
            BusinessRule matchedRule,
            Instant now
    ) {
        User manager = fallbackManagerId != null ? userRepository.findById(fallbackManagerId).orElse(null) : null;
        if (manager == null && previousBroker != null) {
            manager = previousBroker.getManager();
        }

        if (manager != null) {
            lead.setAssignedBroker(manager);
            lead.setAssignedAt(now);
        }
        // Clear SLA deadline so escalation doesn't loop every minute
        lead.setSlaDeadlineAt(null);
        lead.setSlaWarningSentAt(null);
        leadRepository.save(lead);

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("escalated", true);
        if (previousBroker != null) meta.put("fromBrokerId", previousBroker.getId());
        if (manager != null) meta.put("toManagerId", manager.getId());

        String desc = manager != null
                ? "SLA esgotado — lead escalado automaticamente para o gerente " + manager.getFullName() + "."
                : "SLA esgotado sem corretor elegível ou gerente de fallback configurado.";
        timeline.record(lead, null, InteractionType.REASSIGNED, desc, meta);
        recordSlaAuditJob(lead, matchedRule, now, "ESCALATED", meta);

        if (manager != null) {
            notificationService.notifyUser(
                    manager.getId(),
                    new NotificationEvent(
                            "SLA_ESCALATED",
                            "Escalonamento de SLA: " + lead.getFullName(),
                            "O lead esgotou o limite de reatribuições de SLA e foi escalado para você.",
                            lead.getId(),
                            manager.getId(),
                            now,
                            meta
                    )
            );
        }
    }

    private void recordSlaAuditJob(
            Lead lead,
            BusinessRule rule,
            Instant now,
            String outcome,
            Map<String, Object> meta
    ) {
        if (rule == null) return;
        AutomationJob job = new AutomationJob();
        job.setLead(lead);
        job.setRule(rule);
        job.setJobType(AutomationJobType.SLA_CHECK);
        job.setStepNumber(lead.getReassignmentCount());
        job.setScheduledFor(now);
        job.setExecutedAt(now);
        job.setCreatedAt(now);
        job.setStatus(AutomationJobStatus.COMPLETED);
        Map<String, Object> payload = new LinkedHashMap<>(meta);
        payload.put("outcome", outcome);
        job.setPayloadJson(payload);
        jobRepository.save(job);
    }

    private Set<Long> collectPreviousBrokerIds(Lead lead) {
        Set<Long> excluded = new HashSet<>();
        if (lead.getAssignedBroker() != null) {
            excluded.add(lead.getAssignedBroker().getId());
        }
        List<LeadInteraction> history = interactionRepository.findAllByLeadIdAndTypeIn(
                lead.getId(),
                List.of(InteractionType.ASSIGNED, InteractionType.REASSIGNED, InteractionType.SLA_BREACH)
        );
        for (LeadInteraction item : history) {
            Map<String, Object> meta = item.getMetadata();
            if (meta == null) continue;
            addIfNumeric(excluded, meta.get("brokerId"));
            addIfNumeric(excluded, meta.get("fromBrokerId"));
            addIfNumeric(excluded, meta.get("toBrokerId"));
        }
        return excluded;
    }

    private void addIfNumeric(Set<Long> set, Object val) {
        Long id = parseNullableLong(val);
        if (id != null) set.add(id);
    }

    private Optional<BusinessRule> findMatchingRule(List<BusinessRule> rules, Lead lead) {
        return rules.stream()
                .filter(r -> conditionEvaluator.matches(r.getConditionsJson(), lead))
                .findFirst();
    }

    private long parseLong(Object raw, long defaultValue) {
        Long parsed = parseNullableLong(raw);
        return (parsed != null && parsed >= 0) ? parsed : defaultValue;
    }

    private Long parseNullableLong(Object raw) {
        if (raw == null) return null;
        if (raw instanceof Number n) return n.longValue();
        String str = raw.toString().trim();
        return str.isEmpty() ? null : Long.parseLong(str);
    }

    private boolean parseBoolean(Object raw, boolean defaultValue) {
        if (raw == null) return defaultValue;
        if (raw instanceof Boolean b) return b;
        return Boolean.parseBoolean(raw.toString().trim());
    }

    private List<Long> extractLongList(Object raw) {
        if (!(raw instanceof Collection<?> col)) return List.of();
        List<Long> ids = new ArrayList<>();
        for (Object item : col) {
            Long id = parseNullableLong(item);
            if (id != null) ids.add(id);
        }
        return ids;
    }
}
