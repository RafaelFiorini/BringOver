package app.bringover.domain.lead;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.common.exception.ResourceNotFoundException;
import app.bringover.common.phone.PhoneNormalizer;
import app.bringover.domain.automation.AutomationJob;
import app.bringover.domain.automation.AutomationJobRepository;
import app.bringover.domain.automation.AutomationJobStatus;
import app.bringover.domain.lead.dto.CreateLeadRequest;
import app.bringover.domain.lead.dto.LeadCommands;
import app.bringover.domain.lead.dto.LeadFilter;
import app.bringover.domain.lead.dto.LeadViews;
import app.bringover.domain.lead.dto.UpdateLeadRequest;
import app.bringover.domain.lead.duplicate.DuplicateDetectionService;
import app.bringover.domain.lead.timeline.InteractionType;
import app.bringover.domain.lead.timeline.LeadInteractionRepository;
import app.bringover.domain.lead.timeline.TimelineService;
import app.bringover.domain.rules.LeadRoutingService;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import app.bringover.security.UserPrincipal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeadService {

    private final LeadRepository leadRepository;
    private final LeadInteractionRepository interactionRepository;
    private final UserRepository userRepository;
    private final LeadAccessPolicy accessPolicy;
    private final PhoneNormalizer phoneNormalizer;
    private final TimelineService timeline;
    private final DuplicateDetectionService duplicateDetection;
    private final LeadRoutingService routingService;
    private final AutomationJobRepository automationJobRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final long defaultSlaMinutes;

    public LeadService(
            LeadRepository leadRepository,
            LeadInteractionRepository interactionRepository,
            UserRepository userRepository,
            LeadAccessPolicy accessPolicy,
            PhoneNormalizer phoneNormalizer,
            TimelineService timeline,
            DuplicateDetectionService duplicateDetection,
            LeadRoutingService routingService,
            AutomationJobRepository automationJobRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            @Value("${app.leads.default-sla-minutes:60}") long defaultSlaMinutes
    ) {
        this.leadRepository = leadRepository;
        this.interactionRepository = interactionRepository;
        this.userRepository = userRepository;
        this.accessPolicy = accessPolicy;
        this.phoneNormalizer = phoneNormalizer;
        this.timeline = timeline;
        this.duplicateDetection = duplicateDetection;
        this.routingService = routingService;
        this.automationJobRepository = automationJobRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.defaultSlaMinutes = defaultSlaMinutes;
    }

    @Transactional(readOnly = true)
    public LeadViews.PageResponse<LeadViews.LeadSummary> listLeads(
            UserPrincipal actor,
            LeadFilter filter,
            Pageable pageable
    ) {
        Specification<Lead> spec = Specification.where(accessPolicy.scope(actor))
                .and(LeadSpecifications.matching(filter));
        Page<LeadViews.LeadSummary> page = leadRepository.findAll(spec, pageable).map(LeadViews.LeadSummary::of);
        return LeadViews.PageResponse.of(page);
    }

    @Transactional(readOnly = true)
    public LeadViews.LeadDetail getDetail(UserPrincipal actor, Long leadId) {
        Lead lead = findLeadOrThrow(leadId);
        accessPolicy.requireView(actor, lead);
        return toDetail(lead);
    }

    @Transactional
    public LeadViews.LeadDetail createLead(UserPrincipal actor, CreateLeadRequest req) {
        validateBudgetRange(req.budgetMin(), req.budgetMax());
        String phoneE164 = phoneNormalizer.toE164(req.phone());
        String normalizedEmail = normalizeOptionalEmail(req.email());

        User creator = findUserOrThrow(actor.getId());
        User assignee = resolveInitialAssignee(actor, req.assignedBrokerId());
        Instant now = Instant.now(clock);

        Lead lead = new Lead();
        lead.setFullName(req.fullName().trim());
        lead.setPhoneE164(phoneE164);
        lead.setEmail(normalizedEmail);
        lead.setSource(req.source() != null ? req.source() : LeadSource.MANUAL);
        lead.setExternalId(trimToNull(req.externalId()));
        lead.setCampaignName(trimToNull(req.campaignName()));
        lead.setPropertyInterestType(trimToNull(req.propertyInterestType()));
        lead.setTargetRegion(trimToNull(req.targetRegion()));
        lead.setBudgetMin(req.budgetMin());
        lead.setBudgetMax(req.budgetMax());
        lead.setStatus(LeadStatus.NEW);
        lead.setCreatedBy(creator);

        if (assignee != null) {
            lead.setAssignedBroker(assignee);
            lead.setAssignedAt(now);
            lead.setSlaDeadlineAt(now.plus(defaultSlaMinutes, ChronoUnit.MINUTES));
            assignee.setLastAssignedAt(now);
            userRepository.save(assignee);
        }

        Lead saved = leadRepository.save(lead);

        timeline.record(
                saved,
                creator,
                InteractionType.CREATED,
                "Lead criado via " + saved.getSource().name() + "."
        );

        if (assignee != null) {
            timeline.record(
                    saved,
                    creator,
                    InteractionType.ASSIGNED,
                    "Lead atribuído para " + assignee.getFullName() + ".",
                    Map.of("brokerId", assignee.getId())
            );
        }

        duplicateDetection.scanAndFlag(saved, creator);
        if (saved.getAssignedBroker() == null) {
            eventPublisher.publishEvent(new LeadCreatedEvent(saved.getId()));
            saved = findLeadOrThrow(saved.getId());
        }
        return toDetail(saved);
    }

    @Transactional
    public LeadViews.LeadDetail updateLead(UserPrincipal actor, Long leadId, UpdateLeadRequest req) {
        Lead lead = findLeadOrThrow(leadId);
        accessPolicy.requireView(actor, lead);
        User editor = findUserOrThrow(actor.getId());

        BigDecimal nextMin = req.budgetMin() != null ? req.budgetMin() : lead.getBudgetMin();
        BigDecimal nextMax = req.budgetMax() != null ? req.budgetMax() : lead.getBudgetMax();
        validateBudgetRange(nextMin, nextMax);

        boolean contactChanged = false;

        if (req.fullName() != null) {
            lead.setFullName(req.fullName().trim());
        }
        if (req.phone() != null) {
            String normalizedPhone = phoneNormalizer.toE164(req.phone());
            if (!Objects.equals(normalizedPhone, lead.getPhoneE164())) {
                lead.setPhoneE164(normalizedPhone);
                contactChanged = true;
            }
        }
        if (req.email() != null) {
            String normalizedEmail = normalizeOptionalEmail(req.email());
            if (!Objects.equals(normalizedEmail, lead.getEmail())) {
                lead.setEmail(normalizedEmail);
                contactChanged = true;
            }
        }
        if (req.campaignName() != null) {
            lead.setCampaignName(trimToNull(req.campaignName()));
        }
        if (req.propertyInterestType() != null) {
            lead.setPropertyInterestType(trimToNull(req.propertyInterestType()));
        }
        if (req.targetRegion() != null) {
            lead.setTargetRegion(trimToNull(req.targetRegion()));
        }
        if (req.budgetMin() != null) {
            lead.setBudgetMin(req.budgetMin());
        }
        if (req.budgetMax() != null) {
            lead.setBudgetMax(req.budgetMax());
        }

        Lead saved = leadRepository.save(lead);
        timeline.record(saved, editor, InteractionType.UPDATED, "Dados do lead atualizados.");

        if (contactChanged) {
            duplicateDetection.scanAndFlag(saved, editor);
        }

        return toDetail(saved);
    }

    @Transactional
    public LeadViews.LeadDetail changeStatus(UserPrincipal actor, Long leadId, LeadCommands.ChangeStatus cmd) {
        Lead lead = findLeadOrThrow(leadId);
        accessPolicy.requireView(actor, lead);
        User user = findUserOrThrow(actor.getId());

        LeadStatus previous = lead.getStatus();
        LeadStatus next = cmd.status();
        if (previous == next) {
            return toDetail(lead);
        }

        Instant now = Instant.now(clock);
        lead.setStatus(next);
        lead.setLastInteractionAt(now);

        if (previous == LeadStatus.NEW && lead.getFirstContactAt() == null) {
            lead.setFirstContactAt(now);
        }

        Lead saved = leadRepository.save(lead);

        if (next.isClosed()) {
            for (AutomationJob pendingJob : automationJobRepository.findAllByLeadIdAndStatus(saved.getId(), AutomationJobStatus.PENDING)) {
                pendingJob.setStatus(AutomationJobStatus.CANCELLED);
                automationJobRepository.save(pendingJob);
            }
        }

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("from", previous.name());
        meta.put("to", next.name());
        if (cmd.reason() != null && !cmd.reason().isBlank()) {
            meta.put("reason", cmd.reason().trim());
        }

        String desc = "Status alterado de " + previous.name() + " para " + next.name()
                + (cmd.reason() != null && !cmd.reason().isBlank() ? " (" + cmd.reason().trim() + ")" : "") + ".";
        timeline.record(saved, user, InteractionType.STATUS_CHANGE, desc, meta);

        return toDetail(saved);
    }

    @Transactional
    public LeadViews.LeadDetail reassignLead(UserPrincipal actor, Long leadId, LeadCommands.Reassign cmd) {
        accessPolicy.requireSupervisor(actor);
        Lead lead = findLeadOrThrow(leadId);
        accessPolicy.requireView(actor, lead);

        User supervisor = findUserOrThrow(actor.getId());
        User previousBroker = lead.getAssignedBroker();
        User nextBroker = accessPolicy.resolveAssignee(actor, cmd.brokerId());

        if (previousBroker != null && Objects.equals(previousBroker.getId(), nextBroker.getId())) {
            return toDetail(lead);
        }

        Instant now = Instant.now(clock);
        lead.setAssignedBroker(nextBroker);
        lead.setAssignedAt(now);
        if (previousBroker != null) {
            lead.setReassignmentCount(lead.getReassignmentCount() + 1);
        }
        if (lead.getFirstContactAt() == null) {
            lead.setSlaDeadlineAt(now.plus(defaultSlaMinutes, ChronoUnit.MINUTES));
        }
        nextBroker.setLastAssignedAt(now);
        userRepository.save(nextBroker);

        Lead saved = leadRepository.save(lead);

        InteractionType type = previousBroker == null ? InteractionType.ASSIGNED : InteractionType.REASSIGNED;
        Map<String, Object> meta = new LinkedHashMap<>();
        if (previousBroker != null) {
            meta.put("fromBrokerId", previousBroker.getId());
        }
        meta.put("toBrokerId", nextBroker.getId());
        if (cmd.reason() != null && !cmd.reason().isBlank()) {
            meta.put("reason", cmd.reason().trim());
        }

        String desc = previousBroker == null
                ? "Lead atribuído para " + nextBroker.getFullName() + "."
                : "Lead reatribuído de " + previousBroker.getFullName() + " para " + nextBroker.getFullName() + ".";
        timeline.record(saved, supervisor, type, desc, meta);

        return toDetail(saved);
    }

    @Transactional(readOnly = true)
    public LeadViews.PageResponse<LeadViews.Interaction> listInteractions(
            UserPrincipal actor,
            Long leadId,
            Pageable pageable
    ) {
        Lead lead = findLeadOrThrow(leadId);
        accessPolicy.requireView(actor, lead);
        Page<LeadViews.Interaction> page = interactionRepository
                .findByLeadIdOrderByCreatedAtDescIdDesc(leadId, pageable)
                .map(LeadViews.Interaction::of);
        return LeadViews.PageResponse.of(page);
    }

    @Transactional
    public LeadViews.Interaction logInteraction(UserPrincipal actor, Long leadId, LeadCommands.LogInteraction cmd) {
        if (!InteractionType.MANUAL.contains(cmd.type())) {
            throw new BusinessRuleException("Only CALL, WHATSAPP_OUT, or NOTE interactions can be logged manually.");
        }

        Lead lead = findLeadOrThrow(leadId);
        accessPolicy.requireView(actor, lead);
        User user = findUserOrThrow(actor.getId());

        Instant now = Instant.now(clock);
        lead.setLastInteractionAt(now);

        boolean autoContacted = false;
        if (InteractionType.ACTIVE_CONTACT.contains(cmd.type())) {
            if (lead.getFirstContactAt() == null) {
                lead.setFirstContactAt(now);
            }
            if (lead.getStatus() == LeadStatus.NEW) {
                lead.setStatus(LeadStatus.CONTACTED);
                autoContacted = true;
            }
        }
        leadRepository.save(lead);

        var recorded = timeline.record(lead, user, cmd.type(), cmd.description().trim());
        if (autoContacted) {
            timeline.record(
                    lead,
                    user,
                    InteractionType.STATUS_CHANGE,
                    "Status alterado automaticamente de NEW para CONTACTED após primeiro contato.",
                    Map.of("from", LeadStatus.NEW.name(), "to", LeadStatus.CONTACTED.name())
            );
        }

        return LeadViews.Interaction.of(recorded);
    }

    @Transactional
    public LeadViews.LeadDetail triggerRouting(UserPrincipal actor, Long leadId) {
        accessPolicy.requireSupervisor(actor);
        Lead lead = findLeadOrThrow(leadId);
        accessPolicy.requireView(actor, lead);
        routingService.routeLead(lead);
        return toDetail(findLeadOrThrow(leadId));
    }

    @Transactional
    public LeadViews.LeadDetail resolveDuplicate(
            UserPrincipal actor,
            Long leadId,
            Long matchId,
            LeadCommands.ResolveDuplicate cmd
    ) {
        Lead lead = findLeadOrThrow(leadId);
        accessPolicy.requireView(actor, lead);
        User user = findUserOrThrow(actor.getId());

        duplicateDetection.resolveMatch(lead, matchId, cmd.resolution(), cmd.note(), user);
        Lead refreshed = findLeadOrThrow(leadId);
        return toDetail(refreshed);
    }

    private User resolveInitialAssignee(UserPrincipal actor, Long requestedBrokerId) {
        if (requestedBrokerId != null) {
            return accessPolicy.resolveAssignee(actor, requestedBrokerId);
        }
        if (actor.getRole() == Role.BROKER) {
            return findUserOrThrow(actor.getId());
        }
        return null;
    }

    private LeadViews.LeadDetail toDetail(Lead lead) {
        return new LeadViews.LeadDetail(LeadViews.LeadSummary.of(lead), duplicateDetection.buildAlertFor(lead));
    }

    private Lead findLeadOrThrow(Long id) {
        return leadRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Lead not found with id: " + id));
    }

    private User findUserOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    private void validateBudgetRange(BigDecimal min, BigDecimal max) {
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new BusinessRuleException("budgetMin cannot be greater than budgetMax.");
        }
    }

    private String normalizeOptionalEmail(String email) {
        String trimmed = trimToNull(email);
        return trimmed == null ? null : trimmed.toLowerCase();
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }
}
