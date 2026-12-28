package app.bringover.domain.lead.ingestion;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.common.phone.PhoneNormalizer;
import app.bringover.domain.lead.DuplicateStatus;
import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadCreatedEvent;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.lead.duplicate.DuplicateDetectionService;
import app.bringover.domain.lead.timeline.InteractionType;
import app.bringover.domain.lead.timeline.TimelineService;
import app.bringover.domain.user.User;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Shared intake pipeline used by Web Forms, Spreadsheets (CSV/XLS/XLSX), XML portals,
 * and future ad webhooks. Normalizes phone to E.164, preserves rawPayload, logs CREATED,
 * and flags duplicates without blocking.
 */
@Service
public class LeadIngestionService {

    public enum ReprocessAction {
        CREATED, UPDATED, SKIPPED
    }

    public record ReprocessOutcome(ReprocessAction action, Lead lead) {
    }

    private final LeadRepository leadRepository;
    private final PhoneNormalizer phoneNormalizer;
    private final TimelineService timeline;
    private final DuplicateDetectionService duplicateDetection;
    private final ApplicationEventPublisher eventPublisher;

    public LeadIngestionService(
            LeadRepository leadRepository,
            PhoneNormalizer phoneNormalizer,
            TimelineService timeline,
            DuplicateDetectionService duplicateDetection,
            ApplicationEventPublisher eventPublisher
    ) {
        this.leadRepository = leadRepository;
        this.phoneNormalizer = phoneNormalizer;
        this.timeline = timeline;
        this.duplicateDetection = duplicateDetection;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Lead ingestIsolated(LeadIngestionRecord input, User actor) {
        return ingest(input, actor);
    }

    /**
     * Reprocess mode: if a lead with the same normalized phone already exists, never duplicates it;
     * instead enriches missing fields (email, region, propertyInterestType, campaign, budget, externalId)
     * and returns UPDATED or SKIPPED. Otherwise creates a new lead normally.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ReprocessOutcome reprocessIsolated(LeadIngestionRecord input, User actor) {
        String name = trimToNull(input.fullName());
        if (name == null) {
            throw new IllegalArgumentException("Nome é obrigatório.");
        }
        String phoneE164 = phoneNormalizer.toE164(input.phone());
        validateBudgetRange(input.budgetMin(), input.budgetMax());

        List<Lead> existingList = leadRepository.findAllByPhoneE164OrderByCreatedAtDesc(phoneE164);
        if (existingList.isEmpty()) {
            return new ReprocessOutcome(ReprocessAction.CREATED, ingest(input, actor));
        }

        Lead existing = existingList.get(0);
        List<String> enrichedFields = new ArrayList<>();

        String email = normalizeEmail(input.email());
        if (existing.getEmail() == null && email != null) {
            existing.setEmail(email);
            enrichedFields.add("e-mail");
        }
        String campaign = truncate(trimToNull(input.campaignName()), 150);
        if (existing.getCampaignName() == null && campaign != null) {
            existing.setCampaignName(campaign);
            enrichedFields.add("campanha");
        }
        String property = truncate(trimToNull(input.propertyInterestType()), 100);
        if (existing.getPropertyInterestType() == null && property != null) {
            existing.setPropertyInterestType(property);
            enrichedFields.add("tipo de imóvel");
        }
        String region = truncate(trimToNull(input.targetRegion()), 100);
        if (existing.getTargetRegion() == null && region != null) {
            existing.setTargetRegion(region);
            enrichedFields.add("região");
        }
        if (existing.getBudgetMin() == null && input.budgetMin() != null) {
            existing.setBudgetMin(input.budgetMin());
            enrichedFields.add("orçamento mín.");
        }
        if (existing.getBudgetMax() == null && input.budgetMax() != null) {
            existing.setBudgetMax(input.budgetMax());
            enrichedFields.add("orçamento máx.");
        }
        String externalId = truncate(trimToNull(input.externalId()), 100);
        if (existing.getExternalId() == null && externalId != null) {
            existing.setExternalId(externalId);
            enrichedFields.add("id externo");
        }

        if (enrichedFields.isEmpty()) {
            return new ReprocessOutcome(ReprocessAction.SKIPPED, existing);
        }

        Lead saved = leadRepository.save(existing);
        timeline.record(
                saved,
                actor,
                InteractionType.UPDATED,
                "Lead enriquecido via reprocessamento de planilha (" + String.join(", ", enrichedFields) + ")."
        );
        return new ReprocessOutcome(ReprocessAction.UPDATED, saved);
    }

    @Transactional
    public Lead ingest(LeadIngestionRecord input, User actor) {
        String name = trimToNull(input.fullName());
        if (name == null) {
            throw new IllegalArgumentException("Nome é obrigatório.");
        }
        String phoneE164 = phoneNormalizer.toE164(input.phone());
        validateBudgetRange(input.budgetMin(), input.budgetMax());

        Lead lead = new Lead();
        lead.setFullName(truncate(name, 150));
        lead.setPhoneE164(phoneE164);
        lead.setEmail(normalizeEmail(input.email()));
        lead.setSource(input.source() != null ? input.source() : LeadSource.MANUAL);
        lead.setExternalId(truncate(trimToNull(input.externalId()), 100));
        lead.setCampaignName(truncate(trimToNull(input.campaignName()), 150));
        lead.setPropertyInterestType(truncate(trimToNull(input.propertyInterestType()), 100));
        lead.setTargetRegion(truncate(trimToNull(input.targetRegion()), 100));
        lead.setBudgetMin(input.budgetMin());
        lead.setBudgetMax(input.budgetMax());
        lead.setStatus(LeadStatus.NEW);
        lead.setDuplicateStatus(DuplicateStatus.NONE);
        lead.setRawPayload(input.rawPayload());
        lead.setCreatedBy(actor);

        Lead saved = leadRepository.save(lead);
        timeline.record(
                saved,
                actor,
                InteractionType.CREATED,
                "Lead ingerido via " + saved.getSource().name() + "."
        );

        duplicateDetection.scanAndFlag(saved, actor);
        eventPublisher.publishEvent(new LeadCreatedEvent(saved.getId()));
        return leadRepository.findById(saved.getId()).orElse(saved);
    }

    private void validateBudgetRange(BigDecimal min, BigDecimal max) {
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new BusinessRuleException("Orçamento mínimo não pode ser maior que o máximo.");
        }
    }

    private String normalizeEmail(String raw) {
        String clean = trimToNull(raw);
        if (clean == null) return null;
        clean = clean.toLowerCase();
        return clean.contains("@") ? truncate(clean, 150) : null;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) return value;
        return value.substring(0, maxLen);
    }
}
