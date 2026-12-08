package app.bringover.domain.rules;

import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadCreatedEvent;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.lead.timeline.InteractionType;
import app.bringover.domain.lead.timeline.TimelineService;
import app.bringover.domain.notification.NotificationEvent;
import app.bringover.domain.notification.RealtimeNotificationService;
import app.bringover.domain.user.AvailabilityStatus;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Evaluates active ROUTING rules by priority and assigns leads to eligible brokers
 * respecting availability, active working hours, and max_uncontacted_leads cap.
 */
@Service
public class LeadRoutingService {

    private static final Logger log = LoggerFactory.getLogger(LeadRoutingService.class);

    private final BusinessRuleRepository ruleRepository;
    private final RuleConditionEvaluator conditionEvaluator;
    private final LeadRepository leadRepository;
    private final UserRepository userRepository;
    private final TimelineService timeline;
    private final RealtimeNotificationService notificationService;
    private final Clock clock;
    private final long defaultSlaMinutes;

    public LeadRoutingService(
            BusinessRuleRepository ruleRepository,
            RuleConditionEvaluator conditionEvaluator,
            LeadRepository leadRepository,
            UserRepository userRepository,
            TimelineService timeline,
            RealtimeNotificationService notificationService,
            Clock clock,
            @Value("${app.leads.default-sla-minutes:60}") long defaultSlaMinutes
    ) {
        this.ruleRepository = ruleRepository;
        this.conditionEvaluator = conditionEvaluator;
        this.leadRepository = leadRepository;
        this.userRepository = userRepository;
        this.timeline = timeline;
        this.notificationService = notificationService;
        this.clock = clock;
        this.defaultSlaMinutes = defaultSlaMinutes;
    }

    @EventListener
    @Transactional
    public void onLeadCreated(LeadCreatedEvent event) {
        leadRepository.findById(event.leadId()).ifPresent(lead -> {
            if (lead.getAssignedBroker() == null) {
                routeLead(lead);
            }
        });
    }

    @Transactional
    public Optional<User> routeLead(Lead lead) {
        List<BusinessRule> rules = ruleRepository
                .findAllByRuleCategoryAndActiveTrueOrderByPriorityAscIdAsc(RuleCategory.ROUTING);

        for (BusinessRule rule : rules) {
            if (!conditionEvaluator.matches(rule.getConditionsJson(), lead)) {
                continue;
            }

            Map<String, Object> actions = rule.getActionsJson();
            RoutingStrategy strategy = parseStrategy(actions.get("strategy"));
            if (strategy == RoutingStrategy.MANUAL_QUEUE) {
                log.debug("Lead {} matched MANUAL_QUEUE rule '{}'; keeping unassigned.", lead.getId(), rule.getName());
                return Optional.empty();
            }

            List<Long> candidateIds = extractLongList(actions.get("target_user_ids"));
            Map<Long, Integer> weights = extractWeights(actions.get("weights"));
            boolean respectWorkingHours = parseBoolean(actions.get("respect_working_hours"), true);
            long slaMinutes = parsePositiveLong(actions.get("sla_minutes"), defaultSlaMinutes);

            Optional<User> selected = selectEligibleBroker(
                    candidateIds, Set.of(), strategy, weights, respectWorkingHours
            );
            if (selected.isEmpty()) {
                log.debug("Rule '{}' matched lead {} but no eligible broker was available; trying next rule.",
                        rule.getName(), lead.getId());
                continue;
            }

            User broker = selected.get();
            Instant now = Instant.now(clock);
            lead.setAssignedBroker(broker);
            lead.setAssignedAt(now);
            lead.setSlaDeadlineAt(now.plus(slaMinutes, ChronoUnit.MINUTES));
            leadRepository.save(lead);

            broker.setLastAssignedAt(now);
            userRepository.save(broker);

            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("ruleId", rule.getId());
            meta.put("ruleName", rule.getName());
            meta.put("strategy", strategy.name());
            meta.put("brokerId", broker.getId());
            meta.put("slaMinutes", slaMinutes);

            timeline.record(
                    lead,
                    null,
                    InteractionType.ASSIGNED,
                    "Lead roteado automaticamente para " + broker.getFullName() + " pela regra '" + rule.getName() + "'.",
                    meta
            );

            notificationService.notifyUser(
                    broker.getId(),
                    new NotificationEvent(
                            "LEAD_ASSIGNED",
                            "Novo lead atribuído: " + lead.getFullName(),
                            "Você recebeu um novo lead com SLA de " + slaMinutes + " min.",
                            lead.getId(),
                            broker.getId(),
                            now,
                            meta
                    )
            );

            return Optional.of(broker);
        }

        return Optional.empty();
    }

    /**
     * Reusable broker selection for both initial routing and Phase 5 SLA auto-reassignment.
     */
    public Optional<User> selectEligibleBroker(
            List<Long> candidateIds,
            Set<Long> excludeBrokerIds,
            RoutingStrategy strategy,
            Map<Long, Integer> weights,
            boolean respectWorkingHours
    ) {
        Instant now = Instant.now(clock);
        List<User> pool = (candidateIds != null && !candidateIds.isEmpty())
                ? userRepository.findAllById(candidateIds)
                : userRepository.findAllFiltered(Role.BROKER, true, null);

        List<User> eligible = pool.stream()
                .filter(u -> excludeBrokerIds == null || !excludeBrokerIds.contains(u.getId()))
                .filter(u -> isEligible(u, respectWorkingHours, now))
                .toList();

        if (eligible.isEmpty()) {
            return Optional.empty();
        }

        if (strategy == RoutingStrategy.WEIGHTED) {
            return eligible.stream().min(
                    Comparator
                            .comparingDouble((User u) -> {
                                int weight = Math.max(1, weights.getOrDefault(u.getId(), 1));
                                long openNew = leadRepository.countByAssignedBrokerIdAndStatus(u.getId(), LeadStatus.NEW);
                                return (double) (openNew + 1) / weight;
                            })
                            .thenComparing(User::getLastAssignedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                            .thenComparing(User::getId)
            );
        }

        // ROUND_ROBIN and TERRITORY: oldest lastAssignedAt first (never-assigned first)
        return eligible.stream().min(
                Comparator.comparing(User::getLastAssignedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(User::getId)
        );
    }

    public boolean isEligible(User broker, boolean respectWorkingHours, Instant now) {
        if (broker == null || !broker.isActive()) {
            return false;
        }
        if (broker.getRole() == Role.ADMIN) {
            return false;
        }
        if (broker.getAvailabilityStatus() != AvailabilityStatus.ONLINE) {
            return false;
        }
        if (broker.getMaxUncontactedLeads() <= 0) {
            return false;
        }
        long uncontacted = leadRepository.countByAssignedBrokerIdAndStatus(broker.getId(), LeadStatus.NEW);
        if (uncontacted >= broker.getMaxUncontactedLeads()) {
            return false;
        }
        if (respectWorkingHours && broker.getWorkStartTime() != null && broker.getWorkEndTime() != null) {
            ZoneId zone = ZoneId.of(broker.getWorkTimezone());
            LocalTime localNow = now.atZone(zone).toLocalTime();
            if (localNow.isBefore(broker.getWorkStartTime()) || localNow.isAfter(broker.getWorkEndTime())) {
                return false;
            }
        }
        return true;
    }

    private RoutingStrategy parseStrategy(Object raw) {
        if (raw == null) return RoutingStrategy.ROUND_ROBIN;
        return RoutingStrategy.valueOf(raw.toString().trim().toUpperCase());
    }

    private List<Long> extractLongList(Object raw) {
        if (!(raw instanceof Collection<?> col)) return List.of();
        List<Long> ids = new ArrayList<>();
        for (Object item : col) {
            if (item instanceof Number n) {
                ids.add(n.longValue());
            } else if (item != null && !item.toString().isBlank()) {
                ids.add(Long.parseLong(item.toString().trim()));
            }
        }
        return ids;
    }

    private Map<Long, Integer> extractWeights(Object raw) {
        Map<Long, Integer> map = new LinkedHashMap<>();
        if (raw instanceof Map<?, ?> rawMap) {
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                Long id = Long.parseLong(entry.getKey().toString().trim());
                int weight = entry.getValue() instanceof Number n
                        ? n.intValue()
                        : Integer.parseInt(entry.getValue().toString().trim());
                map.put(id, weight);
            }
        }
        return map;
    }

    private boolean parseBoolean(Object raw, boolean defaultValue) {
        if (raw == null) return defaultValue;
        if (raw instanceof Boolean b) return b;
        return Boolean.parseBoolean(raw.toString().trim());
    }

    private long parsePositiveLong(Object raw, long defaultValue) {
        if (raw == null) return defaultValue;
        long parsed = raw instanceof Number n ? n.longValue() : Long.parseLong(raw.toString().trim());
        return parsed > 0 ? parsed : defaultValue;
    }
}
