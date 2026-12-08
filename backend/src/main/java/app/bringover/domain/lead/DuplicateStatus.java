package app.bringover.domain.lead;

/** Whether a lead still carries an unreviewed "same phone/email" alert. */
public enum DuplicateStatus {
    NONE, PENDING_REVIEW, REVIEWED
}
