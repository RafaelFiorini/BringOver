package app.bringover.integration.meta;

import app.bringover.common.phone.PhoneNormalizer;
import app.bringover.domain.automation.AutomationJob;
import app.bringover.domain.automation.AutomationJobRepository;
import app.bringover.domain.automation.AutomationJobStatus;
import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.lead.timeline.InteractionType;
import app.bringover.domain.lead.timeline.TimelineService;
import app.bringover.domain.notification.NotificationEvent;
import app.bringover.domain.notification.RealtimeNotificationService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/webhooks/meta/whatsapp")
@Tag(name = "WhatsApp Cloud API Webhook", description = "Inbound messages and delivery/read status callbacks")
public class WhatsAppWebhookController {

    private final MetaSignatureVerifier signatureVerifier;
    private final PhoneNormalizer phoneNormalizer;
    private final LeadRepository leadRepository;
    private final AutomationJobRepository jobRepository;
    private final TimelineService timeline;
    private final RealtimeNotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public WhatsAppWebhookController(
            MetaSignatureVerifier signatureVerifier,
            PhoneNormalizer phoneNormalizer,
            LeadRepository leadRepository,
            AutomationJobRepository jobRepository,
            TimelineService timeline,
            RealtimeNotificationService notificationService,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.signatureVerifier = signatureVerifier;
        this.phoneNormalizer = phoneNormalizer;
        this.leadRepository = leadRepository;
        this.jobRepository = jobRepository;
        this.timeline = timeline;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Operation(summary = "WhatsApp Cloud API webhook verification challenge")
    @GetMapping(produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> verify(
            @RequestParam("hub.mode") String mode,
            @RequestParam("hub.verify_token") String verifyToken,
            @RequestParam("hub.challenge") String challenge
    ) {
        signatureVerifier.requireValidVerifyToken(mode, verifyToken);
        return ResponseEntity.ok(challenge);
    }

    @Operation(summary = "Receive inbound WhatsApp messages and outbound delivery/read statuses")
    @PostMapping
    @Transactional
    public ResponseEntity<Map<String, Object>> receive(
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestBody byte[] rawBody
    ) throws Exception {
        signatureVerifier.requireValidSignature(signature, rawBody);

        Map<String, Object> payload = objectMapper.readValue(rawBody, new TypeReference<>() {
        });

        int messagesProcessed = 0;
        int statusesProcessed = 0;

        if (payload.get("entry") instanceof Collection<?> entries) {
            for (Object entryObj : entries) {
                if (!(entryObj instanceof Map<?, ?> entry)) continue;
                if (!(entry.get("changes") instanceof Collection<?> changes)) continue;
                for (Object changeObj : changes) {
                    if (!(changeObj instanceof Map<?, ?> change)) continue;
                    if (!(change.get("value") instanceof Map<?, ?> value)) continue;

                    if (value.get("messages") instanceof Collection<?> messages) {
                        for (Object msgObj : messages) {
                            if (msgObj instanceof Map<?, ?> msg && handleInboundMessage(msg)) {
                                messagesProcessed++;
                            }
                        }
                    }
                    if (value.get("statuses") instanceof Collection<?> statuses) {
                        for (Object statusObj : statuses) {
                            if (statusObj instanceof Map<?, ?> st && handleStatusUpdate(st)) {
                                statusesProcessed++;
                            }
                        }
                    }
                }
            }
        }

        return ResponseEntity.ok(Map.of(
                "received", true,
                "messagesProcessed", messagesProcessed,
                "statusesProcessed", statusesProcessed
        ));
    }

    private boolean handleInboundMessage(Map<?, ?> msg) {
        Object fromObj = msg.get("from");
        if (fromObj == null) return false;

        String fromRaw = fromObj.toString().trim();
        String phoneE164;
        try {
            phoneE164 = phoneNormalizer.toE164(fromRaw.startsWith("+") ? fromRaw : "+" + fromRaw);
        } catch (Exception ex) {
            return false;
        }

        List<Lead> leads = leadRepository.findAllByPhoneE164OrderByCreatedAtDesc(phoneE164);
        if (leads.isEmpty()) {
            return false;
        }

        String textBody = extractTextBody(msg);
        String wamid = msg.get("id") != null ? msg.get("id").toString() : null;
        Instant now = Instant.now(clock);

        // Apply reply to the most recent active lead (or most recent overall)
        Lead target = leads.stream()
                .filter(l -> !l.getStatus().isClosed())
                .findFirst()
                .orElse(leads.get(0));

        LeadStatus previousStatus = target.getStatus();
        target.setLastInteractionAt(now);
        if (target.getFirstContactAt() == null) {
            target.setFirstContactAt(now);
        }
        if (previousStatus == LeadStatus.DORMANT || previousStatus == LeadStatus.NEW) {
            target.setStatus(LeadStatus.CONTACTED);
        }
        leadRepository.save(target);

        // Cancel pending inactivity jobs since the lead replied
        for (AutomationJob pending : jobRepository.findAllByLeadIdAndStatus(target.getId(), AutomationJobStatus.PENDING)) {
            pending.setStatus(AutomationJobStatus.CANCELLED);
            jobRepository.save(pending);
        }

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("from", phoneE164);
        if (wamid != null) meta.put("wamid", wamid);
        if (previousStatus != target.getStatus()) {
            meta.put("statusFrom", previousStatus.name());
            meta.put("statusTo", target.getStatus().name());
        }

        timeline.record(
                target,
                null,
                InteractionType.WHATSAPP_IN,
                textBody != null ? textBody : "Lead respondeu via WhatsApp.",
                meta
        );

        if (target.getAssignedBroker() != null) {
            notificationService.notifyUser(
                    target.getAssignedBroker().getId(),
                    new NotificationEvent(
                            "WHATSAPP_REPLY",
                            "Nova resposta de " + target.getFullName(),
                            textBody != null ? textBody : "O lead respondeu no WhatsApp.",
                            target.getId(),
                            target.getAssignedBroker().getId(),
                            now,
                            meta
                    )
            );
        }

        return true;
    }

    private boolean handleStatusUpdate(Map<?, ?> st) {
        Object idObj = st.get("id");
        Object statusObj = st.get("status");
        if (idObj == null || statusObj == null) return false;

        return jobRepository.findByExternalMessageId(idObj.toString()).map(job -> {
            Map<String, Object> payload = job.getPayloadJson() != null
                    ? new LinkedHashMap<>(job.getPayloadJson())
                    : new LinkedHashMap<>();
            payload.put("deliveryStatus", statusObj.toString());
            payload.put("deliveryUpdatedAt", Instant.now(clock).toString());
            job.setPayloadJson(payload);
            if ("failed".equalsIgnoreCase(statusObj.toString())) {
                job.setStatus(AutomationJobStatus.FAILED);
                job.setErrorMessage("WhatsApp delivery failed callback received.");
            }
            jobRepository.save(job);
            return true;
        }).orElse(false);
    }

    private String extractTextBody(Map<?, ?> msg) {
        if (msg.get("text") instanceof Map<?, ?> textMap && textMap.get("body") != null) {
            return textMap.get("body").toString().trim();
        }
        return null;
    }
}
