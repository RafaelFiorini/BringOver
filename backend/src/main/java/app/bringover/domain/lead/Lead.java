package app.bringover.domain.lead;

import app.bringover.domain.user.User;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "leads")
public class Lead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "external_id", length = 100)
    private String externalId;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(length = 150)
    private String email;

    @Column(name = "phone_e164", nullable = false, length = 20)
    private String phoneE164;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition =
            "ENUM('WEB_FORM','CSV_IMPORT','XML_FEED','META_ADS','GOOGLE_ADS','PORTAL','MANUAL')")
    private LeadSource source = LeadSource.MANUAL;

    @Column(name = "campaign_name", length = 150)
    private String campaignName;

    @Column(name = "property_interest_type", length = 100)
    private String propertyInterestType;

    @Column(name = "target_region", length = 100)
    private String targetRegion;

    @Column(name = "budget_min", precision = 15, scale = 2)
    private BigDecimal budgetMin;

    @Column(name = "budget_max", precision = 15, scale = 2)
    private BigDecimal budgetMax;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition =
            "ENUM('NEW','CONTACTED','QUALIFIED','VISIT_SCHEDULED','NEGOTIATION','WON','LOST','DORMANT')")
    private LeadStatus status = LeadStatus.NEW;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_broker_id")
    private User assignedBroker;

    @Column(name = "assigned_at")
    private Instant assignedAt;

    @Column(name = "first_contact_at")
    private Instant firstContactAt;

    @Column(name = "last_interaction_at")
    private Instant lastInteractionAt;

    @Column(name = "sla_deadline_at")
    private Instant slaDeadlineAt;

    @Column(name = "sla_warning_sent_at")
    private Instant slaWarningSentAt;

    @Column(name = "reassignment_count", nullable = false)
    private int reassignmentCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "duplicate_status", nullable = false,
            columnDefinition = "ENUM('NONE','PENDING_REVIEW','REVIEWED')")
    private DuplicateStatus duplicateStatus = DuplicateStatus.NONE;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload")
    private Map<String, Object> rawPayload;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    // --- accessors ---------------------------------------------------------

    public Long getId() { return id; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String v) { externalId = v; }
    public String getFullName() { return fullName; }
    public void setFullName(String v) { fullName = v; }
    public String getEmail() { return email; }
    public void setEmail(String v) { email = v; }
    public String getPhoneE164() { return phoneE164; }
    public void setPhoneE164(String v) { phoneE164 = v; }
    public LeadSource getSource() { return source; }
    public void setSource(LeadSource v) { source = v; }
    public String getCampaignName() { return campaignName; }
    public void setCampaignName(String v) { campaignName = v; }
    public String getPropertyInterestType() { return propertyInterestType; }
    public void setPropertyInterestType(String v) { propertyInterestType = v; }
    public String getTargetRegion() { return targetRegion; }
    public void setTargetRegion(String v) { targetRegion = v; }
    public BigDecimal getBudgetMin() { return budgetMin; }
    public void setBudgetMin(BigDecimal v) { budgetMin = v; }
    public BigDecimal getBudgetMax() { return budgetMax; }
    public void setBudgetMax(BigDecimal v) { budgetMax = v; }
    public LeadStatus getStatus() { return status; }
    public void setStatus(LeadStatus v) { status = v; }
    public User getAssignedBroker() { return assignedBroker; }
    public void setAssignedBroker(User v) { assignedBroker = v; }
    public Instant getAssignedAt() { return assignedAt; }
    public void setAssignedAt(Instant v) { assignedAt = v; }
    public Instant getFirstContactAt() { return firstContactAt; }
    public void setFirstContactAt(Instant v) { firstContactAt = v; }
    public Instant getLastInteractionAt() { return lastInteractionAt; }
    public void setLastInteractionAt(Instant v) { lastInteractionAt = v; }
    public Instant getSlaDeadlineAt() { return slaDeadlineAt; }
    public void setSlaDeadlineAt(Instant v) { slaDeadlineAt = v; }
    public Instant getSlaWarningSentAt() { return slaWarningSentAt; }
    public void setSlaWarningSentAt(Instant v) { slaWarningSentAt = v; }
    public int getReassignmentCount() { return reassignmentCount; }
    public void setReassignmentCount(int v) { reassignmentCount = v; }
    public DuplicateStatus getDuplicateStatus() { return duplicateStatus; }
    public void setDuplicateStatus(DuplicateStatus v) { duplicateStatus = v; }
    public Map<String, Object> getRawPayload() { return rawPayload; }
    public void setRawPayload(Map<String, Object> v) { rawPayload = v; }
    public User getCreatedBy() { return createdBy; }
    public void setCreatedBy(User v) { createdBy = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
