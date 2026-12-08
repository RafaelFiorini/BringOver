package app.bringover.domain.lead.duplicate;

import app.bringover.domain.lead.Lead;
import app.bringover.domain.user.User;
import jakarta.persistence.*;
import java.time.Instant;

/** "Lead X shares a phone/email with older lead Y" - kept until someone reviews it. */
@Entity
@Table(name = "lead_duplicate_matches")
public class LeadDuplicateMatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lead_id", nullable = false)
    private Lead lead;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "matched_lead_id", nullable = false)
    private Lead matchedLead;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_field", nullable = false, columnDefinition = "ENUM('PHONE','EMAIL')")
    private MatchField matchField;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition =
            "ENUM('PENDING','SAME_HOUSEHOLD','SAME_PERSON','DIFFERENT_PERSON')")
    private DuplicateResolution resolution = DuplicateResolution.PENDING;

    @Column(name = "resolution_note", length = 255)
    private String resolutionNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by")
    private User resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LeadDuplicateMatch() {
    }

    public LeadDuplicateMatch(Lead lead, Lead matchedLead, MatchField matchField, Instant createdAt) {
        this.lead = lead;
        this.matchedLead = matchedLead;
        this.matchField = matchField;
        this.createdAt = createdAt;
    }

    public void resolve(DuplicateResolution resolution, String note, User by, Instant at) {
        this.resolution = resolution;
        this.resolutionNote = note;
        this.resolvedBy = by;
        this.resolvedAt = at;
    }

    public boolean isPending() { return resolution == DuplicateResolution.PENDING; }

    public Long getId() { return id; }
    public Lead getLead() { return lead; }
    public Lead getMatchedLead() { return matchedLead; }
    public MatchField getMatchField() { return matchField; }
    public DuplicateResolution getResolution() { return resolution; }
    public String getResolutionNote() { return resolutionNote; }
    public User getResolvedBy() { return resolvedBy; }
    public Instant getResolvedAt() { return resolvedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
