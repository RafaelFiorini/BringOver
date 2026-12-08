package app.bringover.domain.lead.timeline;

import app.bringover.domain.lead.Lead;
import app.bringover.domain.user.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "lead_interactions")
public class LeadInteraction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lead_id", nullable = false)
    private Lead lead;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    private User actor;

    @Enumerated(EnumType.STRING)
    @Column(name = "interaction_type", nullable = false, columnDefinition =
            "ENUM('CREATED','ASSIGNED','REASSIGNED','STATUS_CHANGE','CALL','WHATSAPP_OUT','WHATSAPP_IN',"
                    + "'NOTE','SLA_BREACH','DUPLICATE_FLAGGED','DUPLICATE_RESOLVED','UPDATED')")
    private InteractionType type;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata")
    private Map<String, Object> metadata;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LeadInteraction() {
    }

    public LeadInteraction(Lead lead, User actor, InteractionType type, String description,
                           Map<String, Object> metadata, Instant createdAt) {
        this.lead = lead;
        this.actor = actor;
        this.type = type;
        this.description = description;
        this.metadata = metadata;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Lead getLead() { return lead; }
    public User getActor() { return actor; }
    public InteractionType getType() { return type; }
    public String getDescription() { return description; }
    public Map<String, Object> getMetadata() { return metadata; }
    public Instant getCreatedAt() { return createdAt; }
}
