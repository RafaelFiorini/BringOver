package app.bringover.domain.lead.duplicate;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.common.exception.ResourceNotFoundException;
import app.bringover.domain.lead.DuplicateStatus;
import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.dto.LeadViews;
import app.bringover.domain.lead.timeline.InteractionType;
import app.bringover.domain.lead.timeline.TimelineService;
import app.bringover.domain.user.User;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Flags phone/email collisions without blocking or auto-merging.
 * Real estate leads frequently share a phone number between spouses/family members,
 * so the broker sees a clear alert when starting work and classifies the relationship.
 */
@Service
public class DuplicateDetectionService {

    private final LeadRepository leadRepository;
    private final LeadDuplicateMatchRepository matchRepository;
    private final TimelineService timeline;
    private final Clock clock;

    public DuplicateDetectionService(
            LeadRepository leadRepository,
            LeadDuplicateMatchRepository matchRepository,
            TimelineService timeline,
            Clock clock
    ) {
        this.leadRepository = leadRepository;
        this.matchRepository = matchRepository;
        this.timeline = timeline;
        this.clock = clock;
    }

    public List<LeadDuplicateMatch> scanAndFlag(Lead lead, User actor) {
        Instant now = Instant.now(clock);
        List<LeadDuplicateMatch> newlyCreated = new ArrayList<>();

        for (Lead existing : leadRepository.findOthersByPhone(lead.getPhoneE164(), lead.getId())) {
            registerIfAbsent(lead, existing, MatchField.PHONE, now, newlyCreated);
        }

        if (lead.getEmail() != null && !lead.getEmail().isBlank()) {
            for (Lead existing : leadRepository.findOthersByEmail(lead.getEmail(), lead.getId())) {
                registerIfAbsent(lead, existing, MatchField.EMAIL, now, newlyCreated);
            }
        }

        if (!newlyCreated.isEmpty()) {
            lead.setDuplicateStatus(DuplicateStatus.PENDING_REVIEW);
            leadRepository.save(lead);

            List<Long> matchedIds = newlyCreated.stream()
                    .map(m -> m.getMatchedLead().getId())
                    .distinct()
                    .toList();
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("matchedLeadIds", matchedIds);
            meta.put("matchCount", newlyCreated.size());

            timeline.record(
                    lead,
                    actor,
                    InteractionType.DUPLICATE_FLAGGED,
                    "Possível duplicidade detectada com " + matchedIds.size() + " cadastro(s) existente(s).",
                    meta
            );
        }

        return newlyCreated;
    }

    public LeadViews.DuplicateAlert buildAlertFor(Lead lead) {
        List<LeadDuplicateMatch> matches = matchRepository.findAllInvolving(lead.getId());
        if (matches.isEmpty()) {
            return new LeadViews.DuplicateAlert(false, null, List.of());
        }

        List<LeadViews.DuplicateMatchView> views = matches.stream()
                .map(m -> toView(lead.getId(), m))
                .toList();

        long pendingCount = matches.stream().filter(LeadDuplicateMatch::isPending).count();
        boolean pendingReview = pendingCount > 0;
        String message = pendingReview
                ? buildPendingBannerMessage(pendingCount, views)
                : "Duplicidade revisada (" + views.size() + " vínculo(s) registrado(s)).";

        return new LeadViews.DuplicateAlert(pendingReview, message, views);
    }

    public void resolveMatch(Lead viewedLead, Long matchId, DuplicateResolution resolution, String note, User actor) {
        if (resolution == DuplicateResolution.PENDING) {
            throw new BusinessRuleException("Resolution must be SAME_HOUSEHOLD, SAME_PERSON, or DIFFERENT_PERSON.");
        }

        LeadDuplicateMatch match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ResourceNotFoundException("Duplicate match not found with id: " + matchId));

        boolean involvesLead = Objects.equals(match.getLead().getId(), viewedLead.getId())
                || Objects.equals(match.getMatchedLead().getId(), viewedLead.getId());
        if (!involvesLead) {
            throw new ResourceNotFoundException("Duplicate match " + matchId + " does not belong to lead " + viewedLead.getId());
        }

        match.resolve(resolution, note != null ? note.trim() : null, actor, Instant.now(clock));
        matchRepository.save(match);

        Lead flaggedLead = match.getLead();
        long remainingPending = matchRepository.countByLeadIdAndResolution(flaggedLead.getId(), DuplicateResolution.PENDING);
        if (remainingPending == 0 && flaggedLead.getDuplicateStatus() == DuplicateStatus.PENDING_REVIEW) {
            flaggedLead.setDuplicateStatus(DuplicateStatus.REVIEWED);
            leadRepository.save(flaggedLead);
        }

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("matchId", match.getId());
        meta.put("resolution", resolution.name());
        if (note != null && !note.isBlank()) {
            meta.put("note", note.trim());
        }

        timeline.record(
                viewedLead,
                actor,
                InteractionType.DUPLICATE_RESOLVED,
                "Alerta de duplicidade classificado como " + resolution.name() + ".",
                meta
        );
    }

    private void registerIfAbsent(
            Lead lead,
            Lead existing,
            MatchField field,
            Instant now,
            List<LeadDuplicateMatch> collector
    ) {
        boolean alreadyLinked = matchRepository.existsByLeadIdAndMatchedLeadIdAndMatchField(lead.getId(), existing.getId(), field)
                || matchRepository.existsByLeadIdAndMatchedLeadIdAndMatchField(existing.getId(), lead.getId(), field);
        if (!alreadyLinked) {
            collector.add(matchRepository.save(new LeadDuplicateMatch(lead, existing, field, now)));
        }
    }

    private LeadViews.DuplicateMatchView toView(Long currentLeadId, LeadDuplicateMatch m) {
        boolean currentIsNewer = Objects.equals(m.getLead().getId(), currentLeadId);
        Lead other = currentIsNewer ? m.getMatchedLead() : m.getLead();
        User otherBroker = other.getAssignedBroker();
        User resolver = m.getResolvedBy();

        return new LeadViews.DuplicateMatchView(
                m.getId(),
                m.getMatchField(),
                other.getId(),
                other.getFullName(),
                other.getStatus(),
                otherBroker != null ? new LeadViews.UserRef(otherBroker.getId(), otherBroker.getFullName()) : null,
                other.getCreatedAt(),
                currentIsNewer,
                m.getResolution(),
                m.getResolutionNote(),
                resolver != null ? new LeadViews.UserRef(resolver.getId(), resolver.getFullName()) : null,
                m.getResolvedAt()
        );
    }

    private String buildPendingBannerMessage(long pendingCount, List<LeadViews.DuplicateMatchView> views) {
        LeadViews.DuplicateMatchView first = views.stream()
                .filter(v -> v.resolution() == DuplicateResolution.PENDING)
                .findFirst()
                .orElse(views.get(0));
        String fieldLabel = first.matchField() == MatchField.PHONE ? "telefone" : "e-mail";
        if (pendingCount == 1) {
            return "Atenção: mesmo " + fieldLabel + " encontrado no cadastro de " + first.relatedLeadName()
                    + " (Lead #" + first.relatedLeadId() + "). Verifique se é o mesmo casal/família ou a mesma pessoa.";
        }
        return "Atenção: este contato coincide com " + pendingCount + " outro(s) cadastro(s) pendente(s) de revisão.";
    }
}
