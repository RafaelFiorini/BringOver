package app.bringover.domain.lead.timeline;

import app.bringover.domain.lead.Lead;
import app.bringover.domain.user.User;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Appends audit entries to a lead's timeline. */
@Service
public class TimelineService {

    private final LeadInteractionRepository repository;
    private final Clock clock;

    public TimelineService(LeadInteractionRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public LeadInteraction record(Lead lead, User actor, InteractionType type, String description) {
        return record(lead, actor, type, description, null);
    }

    public LeadInteraction record(Lead lead, User actor, InteractionType type, String description,
                                  Map<String, Object> metadata) {
        return repository.save(new LeadInteraction(lead, actor, type, description, metadata, Instant.now(clock)));
    }
}
