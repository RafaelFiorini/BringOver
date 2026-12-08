package app.bringover.domain.automation;

import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.timeline.InteractionType;
import app.bringover.domain.lead.timeline.TimelineService;
import app.bringover.integration.meta.WhatsAppCloudClient;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consumes due PENDING WHATSAPP_DISPATCH jobs from automation_jobs, sends templates via
 * WhatsApp Cloud API, records WAMID and WHATSAPP_OUT timeline entries, and handles retries.
 */
@Service
public class WhatsAppDispatchWorker {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppDispatchWorker.class);

    public record DispatchResult(int processedCount, int sentCount, int failedCount) {
    }

    private final AutomationJobRepository jobRepository;
    private final WhatsAppCloudClient whatsAppClient;
    private final TimelineService timeline;
    private final Clock clock;
    private final boolean automationEnabled;
    private final int maxRetries;

    public WhatsAppDispatchWorker(
            AutomationJobRepository jobRepository,
            WhatsAppCloudClient whatsAppClient,
            TimelineService timeline,
            Clock clock,
            @Value("${app.automation.enabled:true}") boolean automationEnabled,
            @Value("${app.automation.max-retries:3}") int maxRetries
    ) {
        this.jobRepository = jobRepository;
        this.whatsAppClient = whatsAppClient;
        this.timeline = timeline;
        this.clock = clock;
        this.automationEnabled = automationEnabled;
        this.maxRetries = maxRetries;
    }

    @Scheduled(fixedDelayString = "${app.automation.whatsapp-dispatch-interval-ms:30000}")
    @Transactional
    public void scheduledDispatch() {
        if (!automationEnabled) {
            return;
        }
        DispatchResult result = processDueDispatches();
        if (result.processedCount() > 0) {
            log.info("WhatsApp dispatch processed {} job(s): {} sent, {} failed/retried.",
                    result.processedCount(), result.sentCount(), result.failedCount());
        }
    }

    @Transactional
    public DispatchResult processDueDispatches() {
        Instant now = Instant.now(clock);
        List<AutomationJob> dueJobs = jobRepository.findDueJobs(AutomationJobType.WHATSAPP_DISPATCH, now);
        if (dueJobs.isEmpty()) {
            return new DispatchResult(0, 0, 0);
        }

        int sent = 0;
        int failed = 0;

        for (AutomationJob job : dueJobs) {
            Lead lead = job.getLead();
            if (lead.getStatus().isClosed()) {
                job.setStatus(AutomationJobStatus.CANCELLED);
                jobRepository.save(job);
                continue;
            }

            job.setStatus(AutomationJobStatus.PROCESSING);
            jobRepository.save(job);

            String template = job.getTemplateName() != null ? job.getTemplateName() : "reengagement_default";
            String regionParam = lead.getTargetRegion() != null && !lead.getTargetRegion().isBlank()
                    ? lead.getTargetRegion()
                    : "sua região";

            try {
                String wamid = whatsAppClient.sendTemplateMessage(
                        lead.getPhoneE164(),
                        template,
                        List.of(lead.getFullName(), regionParam)
                );

                job.setExternalMessageId(wamid);
                job.setExecutedAt(now);
                job.setStatus(AutomationJobStatus.COMPLETED);
                job.setErrorMessage(null);
                jobRepository.save(job);

                Map<String, Object> meta = new LinkedHashMap<>();
                meta.put("jobId", job.getId());
                meta.put("stepNumber", job.getStepNumber());
                meta.put("templateName", template);
                meta.put("wamid", wamid);

                timeline.record(
                        lead,
                        null,
                        InteractionType.WHATSAPP_OUT,
                        "Mensagem automática WhatsApp enviada (template: " + template + ", etapa " + job.getStepNumber() + ").",
                        meta
                );
                sent++;
            } catch (Exception ex) {
                int nextRetry = job.getRetryCount() + 1;
                job.setRetryCount(nextRetry);
                job.setErrorMessage(ex.getMessage());
                if (nextRetry < maxRetries) {
                    job.setStatus(AutomationJobStatus.PENDING);
                    job.setScheduledFor(now.plus(5L * nextRetry, ChronoUnit.MINUTES));
                } else {
                    job.setStatus(AutomationJobStatus.FAILED);
                    job.setExecutedAt(now);
                }
                jobRepository.save(job);
                failed++;
            }
        }

        return new DispatchResult(dueJobs.size(), sent, failed);
    }
}
