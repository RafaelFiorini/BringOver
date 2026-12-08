package app.bringover.domain.lead.dto;

import app.bringover.domain.lead.DuplicateStatus;
import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.lead.duplicate.DuplicateResolution;
import app.bringover.domain.lead.duplicate.MatchField;
import app.bringover.domain.lead.timeline.InteractionType;
import app.bringover.domain.lead.timeline.LeadInteraction;
import app.bringover.domain.user.User;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;

/** Read models returned by the lead API. Must be built inside a transaction (lazy relations). */
public final class LeadViews {

    private LeadViews() {
    }

    public record UserRef(Long id, String fullName) {
        static UserRef of(User u) {
            return u == null ? null : new UserRef(u.getId(), u.getFullName());
        }
    }

    public record LeadSummary(
            Long id, String fullName, String phoneE164, String email,
            LeadSource source, LeadStatus status,
            String campaignName, String propertyInterestType, String targetRegion,
            BigDecimal budgetMin, BigDecimal budgetMax,
            UserRef assignedBroker, Instant assignedAt,
            Instant firstContactAt, Instant lastInteractionAt, Instant slaDeadlineAt,
            DuplicateStatus duplicateStatus, Instant createdAt
    ) {
        public static LeadSummary of(Lead l) {
            return new LeadSummary(
                    l.getId(), l.getFullName(), l.getPhoneE164(), l.getEmail(),
                    l.getSource(), l.getStatus(),
                    l.getCampaignName(), l.getPropertyInterestType(), l.getTargetRegion(),
                    l.getBudgetMin(), l.getBudgetMax(),
                    UserRef.of(l.getAssignedBroker()), l.getAssignedAt(),
                    l.getFirstContactAt(), l.getLastInteractionAt(), l.getSlaDeadlineAt(),
                    l.getDuplicateStatus(), l.getCreatedAt());
        }
    }

    /** One "same phone/email" link as seen from the lead being opened. */
    public record DuplicateMatchView(
            Long matchId, MatchField matchField,
            Long relatedLeadId, String relatedLeadName, LeadStatus relatedLeadStatus,
            UserRef relatedLeadBroker, Instant relatedLeadCreatedAt,
            boolean relatedLeadIsOlder,
            DuplicateResolution resolution, String resolutionNote, UserRef resolvedBy, Instant resolvedAt
    ) {
    }

    /** Banner the UI shows when the broker starts working the lead. */
    public record DuplicateAlert(boolean pendingReview, String message, List<DuplicateMatchView> matches) {
    }

    public record LeadDetail(LeadSummary lead, DuplicateAlert duplicateAlert) {
    }

    public record Interaction(
            Long id, InteractionType type, String description, Map<String, Object> metadata,
            UserRef actor, Instant createdAt
    ) {
        public static Interaction of(LeadInteraction i) {
            return new Interaction(i.getId(), i.getType(), i.getDescription(), i.getMetadata(),
                    UserRef.of(i.getActor()), i.getCreatedAt());
        }
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
        public static <T> PageResponse<T> of(Page<T> p) {
            return new PageResponse<>(p.getContent(), p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
        }
    }
}
