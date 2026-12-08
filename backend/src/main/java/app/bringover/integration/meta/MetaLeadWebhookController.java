package app.bringover.integration.meta;

import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.ingestion.LeadIngestionRecord;
import app.bringover.domain.lead.ingestion.LeadIngestionService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/webhooks/meta/leads")
@Tag(name = "Meta Lead Ads Webhook", description = "Verification challenge and leadgen webhook for Meta Ads")
public class MetaLeadWebhookController {

    private static final Logger log = LoggerFactory.getLogger(MetaLeadWebhookController.class);

    private final MetaSignatureVerifier signatureVerifier;
    private final MetaGraphClient graphClient;
    private final LeadIngestionService ingestionService;
    private final ObjectMapper objectMapper;

    public MetaLeadWebhookController(
            MetaSignatureVerifier signatureVerifier,
            MetaGraphClient graphClient,
            LeadIngestionService ingestionService,
            ObjectMapper objectMapper
    ) {
        this.signatureVerifier = signatureVerifier;
        this.graphClient = graphClient;
        this.ingestionService = ingestionService;
        this.objectMapper = objectMapper;
    }

    @Operation(summary = "Meta Lead Ads webhook verification challenge")
    @GetMapping(produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> verify(
            @RequestParam("hub.mode") String mode,
            @RequestParam("hub.verify_token") String verifyToken,
            @RequestParam("hub.challenge") String challenge
    ) {
        signatureVerifier.requireValidVerifyToken(mode, verifyToken);
        return ResponseEntity.ok(challenge);
    }

    @Operation(summary = "Receive Meta Lead Ads leadgen webhook events")
    @PostMapping
    public ResponseEntity<Map<String, Object>> receive(
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestBody byte[] rawBody
    ) throws Exception {
        signatureVerifier.requireValidSignature(signature, rawBody);

        Map<String, Object> payload = objectMapper.readValue(rawBody, new TypeReference<>() {
        });
        int ingested = 0;

        if (payload.get("entry") instanceof Collection<?> entries) {
            for (Object entryObj : entries) {
                if (!(entryObj instanceof Map<?, ?> entry)) continue;
                if (!(entry.get("changes") instanceof Collection<?> changes)) continue;
                for (Object changeObj : changes) {
                    if (!(changeObj instanceof Map<?, ?> change)) continue;
                    if (!(change.get("value") instanceof Map<?, ?> value)) continue;
                    if (processLeadgenValue(value)) {
                        ingested++;
                    }
                }
            }
        }

        return ResponseEntity.ok(Map.of("received", true, "ingestedCount", ingested));
    }

    private boolean processLeadgenValue(Map<?, ?> value) {
        String leadgenId = value.get("leadgen_id") != null ? value.get("leadgen_id").toString() : null;
        Map<String, Object> graphDetails = graphClient.fetchLeadGenDetails(leadgenId).orElse(Map.of());

        Map<String, String> fields = new LinkedHashMap<>();
        extractFieldData(value.get("field_data"), fields);
        extractFieldData(graphDetails.get("field_data"), fields);

        String fullName = firstPresent(fields, "full_name", "nome", "nome_completo", "name");
        String phone = firstPresent(fields, "phone_number", "telefone", "celular", "whatsapp", "phone");
        if (fullName == null || phone == null) {
            log.warn("Meta leadgen {} skipped: missing full_name or phone_number.", leadgenId);
            return false;
        }

        String email = firstPresent(fields, "email", "e-mail");
        String region = firstPresent(fields, "city", "bairro", "regiao", "region", "cidade");
        String propertyType = firstPresent(fields, "property_type", "tipo_imovel", "interesse");
        String campaign = graphDetails.get("campaign_name") != null
                ? graphDetails.get("campaign_name").toString()
                : (value.get("campaign_name") != null ? value.get("campaign_name").toString() : null);

        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("leadgen_id", leadgenId);
        raw.put("fields", fields);
        if (!graphDetails.isEmpty()) {
            raw.put("graph", graphDetails);
        }

        ingestionService.ingestIsolated(
                new LeadIngestionRecord(
                        fullName,
                        phone,
                        email,
                        LeadSource.META_ADS,
                        leadgenId,
                        campaign,
                        propertyType,
                        region,
                        null,
                        null,
                        raw
                ),
                null
        );
        return true;
    }

    private void extractFieldData(Object fieldDataObj, Map<String, String> target) {
        if (!(fieldDataObj instanceof Collection<?> fieldData)) return;
        for (Object item : fieldData) {
            if (!(item instanceof Map<?, ?> field)) continue;
            Object nameObj = field.get("name");
            Object valuesObj = field.get("values");
            if (nameObj == null) continue;
            String key = nameObj.toString().trim().toLowerCase(Locale.ROOT);
            if (valuesObj instanceof List<?> vals && !vals.isEmpty() && vals.get(0) != null) {
                target.putIfAbsent(key, vals.get(0).toString().trim());
            } else if (field.get("value") != null) {
                target.putIfAbsent(key, field.get("value").toString().trim());
            }
        }
    }

    private String firstPresent(Map<String, String> fields, String... keys) {
        for (String key : keys) {
            String val = fields.get(key);
            if (val != null && !val.isBlank()) return val;
        }
        return null;
    }
}
