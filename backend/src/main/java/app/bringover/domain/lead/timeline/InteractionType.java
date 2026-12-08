package app.bringover.domain.lead.timeline;

import java.util.EnumSet;
import java.util.Set;

public enum InteractionType {
    CREATED, ASSIGNED, REASSIGNED, STATUS_CHANGE, CALL, WHATSAPP_OUT, WHATSAPP_IN,
    NOTE, SLA_BREACH, DUPLICATE_FLAGGED, DUPLICATE_RESOLVED, UPDATED;

    /** Types a user may log by hand on the timeline. */
    public static final Set<InteractionType> MANUAL = EnumSet.of(CALL, WHATSAPP_OUT, NOTE);

    /** Types that count as the broker actively reaching the lead (stop the SLA clock). */
    public static final Set<InteractionType> ACTIVE_CONTACT = EnumSet.of(CALL, WHATSAPP_OUT);
}
