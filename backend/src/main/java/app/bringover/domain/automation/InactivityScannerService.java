package app.bringover.domain.automation;

import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.rules.BusinessRule;
import app.bringover.domain.rules.BusinessRuleRepository;
import app.bringover.domain.rules.RuleCategory;
import app.bringover.domain.rules.RuleConditionEvaluator;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scans inactive leads and enqueues configurable follow-up jobs (WHATSAPP_DISPATCH)
 * respecting business hours (default 09:00-19:00 America/Sao_Paulo).
 *
 * Supports both:
 * 1) Multi-step cadences: actions_json.steps = [{step: 1, after_days: 7, whatsapp_template: "..."},
 *                                               {step: 2, after_days: 30, whatsapp_template: "..."}]
 * 2) Simple single-step policies: actions_json.inactive_days + cooldown_days + whatsapp_template
 */
@Service
public class InactivityScannerService {

    private static final Logger log = LoggerFactory.getLogger(InactivityScannerService.class);
    private static final LocalTime DEFAULT_WINDOW_START = LocalTime.of(9, 0);
    private static final LocalTime DEFAULT_WINDOW_END = LocalTime.of(19, 0);
    private static final ZoneId DEFAULT_TIMEZONE = ZoneId.of("America/Sao_Paulo");

    public record InactivitySweepResult(int rulesEvaluated, int jobsEnqueued) {
    }

    private record FollowUpStep(int stepNumber, long afterDays, String templateName, String channel) {
    }

    private final BusinessRuleRepository ruleRepository;
    private final LeadRepository leadRepository;
    private final AutomationJobRepository jobRepository;
    private final RuleConditionEvaluator conditionEvaluator;
    private final Clock clock;
    private final boolean automationEnabled;

    public InactivityScannerService(
            BusinessRuleRepository ruleRepository,
            LeadRepository leadRepository,
            AutomationJobRepository jobRepository,
            RuleConditionEvaluator conditionEvaluator,
            Clock clock,
            @Value("${app.automation.enabled:true}") boolean automationEnabled
    ) {
        this.ruleRepository = ruleRepository;
        this.leadRepository = leadRepository;
        this.jobRepository = jobRepository;
        this.conditionEvaluator = conditionEvaluator;
        this.clock = clock;
        this.automationEnabled = automationEnabled;
    }

    @Scheduled(cron = "${app.automation.inactivity-cron:0 0 * * * *}")
    @Transactional
    public void scheduledScan() {
        if (!automationEnabled) {
            return;
        }
        InactivitySweepResult result = scanInactiveLeads();
        if (result.jobsEnqueued() > 0) {
            log.info("Inactivity scan evaluated {} rule(s) and enqueued {} follow-up job(s).",
                    result.rulesEvaluated(), result.jobsEnqueued());
        }
    }

    @Transactional
    public InactivitySweepResult scanInactiveLeads() {
        List<BusinessRule> rules = ruleRepository
                .findAllByRuleCategoryAndActiveTrueOrderByPriorityAscIdAsc(RuleCategory.INACTIVITY_FOLLOWUP);
        if (rules.isEmpty()) {
            return new InactivitySweepResult(0, 0);
        }

        Instant now = Instant.now(clock);
        int enqueued = 0;

        for (BusinessRule rule : rules) {
            Map<String, Object> actions = rule.getActionsJson();
            Set<LeadStatus> excluded = parseExcludedStatuses(actions.get("exclude_statuses"));
            LocalTime windowStart = parseTime(actions.get("window_start"), DEFAULT_WINDOW_START);
            LocalTime windowEnd = parseTime(actions.get("window_end"), DEFAULT_WINDOW_END);
            ZoneId zone = parseZone(actions.get("timezone"));

            List<Lead> candidates = leadRepository.findAllByStatusNotIn(excluded);
            boolean multiStep = actions.containsKey("steps") && actions.get("steps") instanceof Collection<?>;

            if (multiStep) {
                List<FollowUpStep> steps = parseSteps((Collection<?>) actions.get("steps"));
                for (Lead lead : candidates) {
                    if (!conditionEvaluator.matches(rule.getConditionsJson(), lead)) {
                        continue;
                    }
                    if (evaluateMultiStepCadence(lead, rule, steps, now, windowStart, windowEnd, zone)) {
                        enqueued++;
                    }
                }
            } else {
                long inactiveDays = parseLong(actions.get("inactive_days"), 30);
                long cooldownDays = parseLong(actions.get("cooldown_days"), inactiveDays);
                String template = actions.get("whatsapp_template") != null
                        ? actions.get("whatsapp_template").toString().trim()
                        : "reengagement_default";

                for (Lead lead : candidates) {
                    if (!conditionEvaluator.matches(rule.getConditionsJson(), lead)) {
                        continue;
                    }
                    if (evaluateSingleStep(lead, rule, inactiveDays, cooldownDays, template, now, windowStart, windowEnd, zone)) {
                        enqueued++;
                    }
                }
            }
        }

        return new InactivitySweepResult(rules.size(), enqueued);
    }

    private boolean evaluateMultiStepCadence(
            Lead lead,
            BusinessRule rule,
            List<FollowUpStep> steps,
            Instant now,
            LocalTime windowStart,
            LocalTime windowEnd,
            ZoneId zone
    ) {
        if (steps.isEmpty()) return false;

        Instant referenceTime = lead.getLastInteractionAt() != null ? lead.getLastInteractionAt() : lead.getCreatedAt();
        if (referenceTime == null) return false;

        List<AutomationJob> jobsSinceInteraction = jobRepository.findActiveJobsSince(
                lead.getId(), rule.getId(), referenceTime
        );

        FollowUpStep nextStep;
        Instant waitAnchor;

        if (jobsSinceInteraction.isEmpty()) {
            nextStep = steps.get(0);
            waitAnchor = referenceTime;
        } else {
            AutomationJob latestJob = jobsSinceInteraction.get(0);
            // Don't stack another step while a previous step is still pending/processing
            if (latestJob.getStatus() == AutomationJobStatus.PENDING
                    || latestJob.getStatus() == AutomationJobStatus.PROCESSING) {
                return false;
            }
            nextStep = steps.stream()
                    .filter(s -> s.stepNumber() > latestJob.getStepNumber())
                    .findFirst()
                    .orElse(null);
            if (nextStep == null) {
                return false;
            }
            waitAnchor = latestJob.getExecutedAt() != null ? latestJob.getExecutedAt() : latestJob.getCreatedAt();
        }

        Instant dueAt = waitAnchor.plus(nextStep.afterDays(), ChronoUnit.DAYS);
        if (now.isBefore(dueAt)) {
            return false;
        }

        enqueueJob(lead, rule, nextStep.stepNumber(), nextStep.templateName(), nextStep.channel(), now, windowStart, windowEnd, zone);
        return true;
    }

    private boolean evaluateSingleStep(
            Lead lead,
            BusinessRule rule,
            long inactiveDays,
            long cooldownDays,
            String template,
            Instant now,
            LocalTime windowStart,
            LocalTime windowEnd,
            ZoneId zone
    ) {
        Instant referenceTime = lead.getLastInteractionAt() != null ? lead.getLastInteractionAt() : lead.getCreatedAt();
        if (referenceTime == null) return false;

        if (now.isBefore(referenceTime.plus(inactiveDays, ChronoUnit.DAYS))) {
            return false;
        }

        Instant cooldownFloor = now.minus(cooldownDays, ChronoUnit.DAYS);
        boolean recentlyScheduled = jobRepository.existsByLeadIdAndRuleIdAndScheduledForGreaterThanEqualAndStatusNot(
                lead.getId(), rule.getId(), cooldownFloor, AutomationJobStatus.CANCELLED
        );
        if (recentlyScheduled) {
            return false;
        }

        enqueueJob(lead, rule, 1, template, "WHATSAPP", now, windowStart, windowEnd, zone);
        return true;
    }

    private void enqueueJob(
            Lead lead,
            BusinessRule rule,
            int stepNumber,
            String templateName,
            String channel,
            Instant now,
            LocalTime windowStart,
            LocalTime windowEnd,
            ZoneId zone
    ) {
        Instant scheduledFor = adjustToBusinessWindow(now, windowStart, windowEnd, zone);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("leadName", lead.getFullName());
        payload.put("phoneE164", lead.getPhoneE164());
        payload.put("targetRegion", lead.getTargetRegion());
        payload.put("channel", channel);
        payload.put("stepNumber", stepNumber);

        AutomationJob job = new AutomationJob();
        job.setLead(lead);
        job.setRule(rule);
        job.setJobType(AutomationJobType.WHATSAPP_DISPATCH);
        job.setStepNumber(stepNumber);
        job.setTemplateName(templateName);
        job.setPayloadJson(payload);
        job.setScheduledFor(scheduledFor);
        job.setCreatedAt(now);
        job.setStatus(AutomationJobStatus.PENDING);

        jobRepository.save(job);
    }

    public Instant adjustToBusinessWindow(Instant now, LocalTime start, LocalTime end, ZoneId zone) {
        ZonedDateTime zoned = now.atZone(zone);
        LocalTime localTime = zoned.toLocalTime();
        LocalDate date = zoned.toLocalDate();

        if (localTime.isBefore(start)) {
            return ZonedDateTime.of(date, start, zone).toInstant();
        }
        if (!localTime.isBefore(end)) {
            return ZonedDateTime.of(date.plusDays(1), start, zone).toInstant();
        }
        return now;
    }

    private List<FollowUpStep> parseSteps(Collection<?> rawSteps) {
        List<FollowUpStep> result = new ArrayList<>();
        int index = 1;
        for (Object item : rawSteps) {
            if (item instanceof Map<?, ?> map) {
                int stepNum = (int) parseLong(map.get("step"), index);
                long afterDays = parseLong(map.get("after_days"), 7);
                String template = map.get("whatsapp_template") != null
                        ? map.get("whatsapp_template").toString().trim()
                        : "followup_step_" + stepNum;
                String channel = map.get("channel") != null
                        ? map.get("channel").toString().trim().toUpperCase()
                        : "WHATSAPP";
                result.add(new FollowUpStep(stepNum, afterDays, template, channel));
                index++;
            }
        }
        result.sort(Comparator.comparingInt(FollowUpStep::stepNumber));
        return result;
    }

    private Set<LeadStatus> parseExcludedStatuses(Object raw) {
        Set<LeadStatus> set = EnumSet.of(LeadStatus.WON, LeadStatus.LOST);
        if (raw instanceof Collection<?> col && !col.isEmpty()) {
            set.clear();
            for (Object item : col) {
                if (item != null && !item.toString().isBlank()) {
                    set.add(LeadStatus.valueOf(item.toString().trim().toUpperCase()));
                }
            }
        }
        return set;
    }

    private LocalTime parseTime(Object raw, LocalTime defaultVal) {
        if (raw == null || raw.toString().isBlank()) return defaultVal;
        return LocalTime.parse(raw.toString().trim());
    }

    private ZoneId parseZone(Object raw) {
        if (raw == null || raw.toString().isBlank()) return DEFAULT_TIMEZONE;
        return ZoneId.of(raw.toString().trim());
    }

    private long parseLong(Object raw, long defaultVal) {
        if (raw == null) return defaultVal;
        if (raw instanceof Number n) return n.longValue();
        String s = raw.toString().trim();
        return s.isEmpty() ? defaultVal : Long.parseLong(s);
    }
}
