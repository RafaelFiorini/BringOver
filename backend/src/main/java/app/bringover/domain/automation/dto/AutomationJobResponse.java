package app.bringover.domain.automation.dto;

import app.bringover.domain.automation.AutomationJob;
import app.bringover.domain.automation.AutomationJobStatus;
import app.bringover.domain.automation.AutomationJobType;
import java.time.Instant;
import java.util.Map;

public record AutomationJobResponse(
        Long id,
        Long leadId,
        String leadName,
        Long ruleId,
        String ruleName,
        AutomationJobType jobType,
        int stepNumber,
        String templateName,
        Map<String, Object> payloadJson,
        Instant scheduledFor,
        Instant executedAt,
        AutomationJobStatus status,
        String externalMessageId,
        String errorMessage,
        int retryCount,
        Instant createdAt
) {
    public static AutomationJobResponse from(AutomationJob job) {
        return new AutomationJobResponse(
                job.getId(),
                job.getLead().getId(),
                job.getLead().getFullName(),
                job.getRule().getId(),
                job.getRule().getName(),
                job.getJobType(),
                job.getStepNumber(),
                job.getTemplateName(),
                job.getPayloadJson(),
                job.getScheduledFor(),
                job.getExecutedAt(),
                job.getStatus(),
                job.getExternalMessageId(),
                job.getErrorMessage(),
                job.getRetryCount(),
                job.getCreatedAt()
        );
    }
}
