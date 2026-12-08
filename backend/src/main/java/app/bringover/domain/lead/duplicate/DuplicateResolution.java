package app.bringover.domain.lead.duplicate;

public enum DuplicateResolution {
    /** Not reviewed yet. */
    PENDING,
    /** Same phone shared by a couple / family members - both leads stay active and linked. */
    SAME_HOUSEHOLD,
    /** The same person registered twice. */
    SAME_PERSON,
    /** Coincidence (recycled number, typo...). */
    DIFFERENT_PERSON
}
