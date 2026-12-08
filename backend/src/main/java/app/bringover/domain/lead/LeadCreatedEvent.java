package app.bringover.domain.lead;

/** Published right after a new lead is persisted so the routing engine can auto-assign it. */
public record LeadCreatedEvent(Long leadId) {
}
