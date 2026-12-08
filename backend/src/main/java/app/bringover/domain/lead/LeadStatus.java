package app.bringover.domain.lead;

public enum LeadStatus {
    NEW, CONTACTED, QUALIFIED, VISIT_SCHEDULED, NEGOTIATION, WON, LOST, DORMANT;

    public boolean isClosed() {
        return this == WON || this == LOST;
    }
}
