package app.bringover.domain.automation;

import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.rules.LeadRoutingService;
import app.bringover.domain.settings.PlatformSettings;
import app.bringover.domain.settings.PlatformSettingsService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Releases queued (unassigned) NEW leads in FIFO order whenever the platform routing window
 * opens or whenever an ONLINE broker becomes available (if allowAfterHoursIfOnline is true).
 */
@Service
public class QueuedLeadReleaseWorker {

    private static final Logger log = LoggerFactory.getLogger(QueuedLeadReleaseWorker.class);

    private final LeadRepository leadRepository;
    private final LeadRoutingService routingService;
    private final PlatformSettingsService settingsService;
    private final Clock clock;
    private final boolean automationEnabled;

    public QueuedLeadReleaseWorker(
            LeadRepository leadRepository,
            LeadRoutingService routingService,
            PlatformSettingsService settingsService,
            Clock clock,
            @Value("${app.automation.enabled:true}") boolean automationEnabled
    ) {
        this.leadRepository = leadRepository;
        this.routingService = routingService;
        this.settingsService = settingsService;
        this.clock = clock;
        this.automationEnabled = automationEnabled;
    }

    @Scheduled(fixedDelayString = "${app.automation.queue-release-interval-ms:60000}")
    @Transactional
    public void scheduledRelease() {
        if (!automationEnabled) {
            return;
        }
        int released = releaseQueuedLeads();
        if (released > 0) {
            log.info("QueuedLeadReleaseWorker routed {} previously queued lead(s).", released);
        }
    }

    @Transactional
    public int releaseQueuedLeads() {
        Instant now = Instant.now(clock);
        PlatformSettings settings = settingsService.getEntity();
        boolean withinWindow = settingsService.isWithinRoutingWindow(settings, now);
        if (!withinWindow && !settings.isAllowAfterHoursIfOnline()) {
            return 0;
        }

        List<Lead> queued = leadRepository.findAllByStatusAndAssignedBrokerIsNullOrderByCreatedAtAsc(LeadStatus.NEW);
        int routedCount = 0;
        for (Lead lead : queued) {
            if (routingService.routeLead(lead).isPresent()) {
                routedCount++;
            }
        }
        return routedCount;
    }
}
