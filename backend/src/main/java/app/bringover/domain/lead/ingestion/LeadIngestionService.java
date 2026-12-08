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
