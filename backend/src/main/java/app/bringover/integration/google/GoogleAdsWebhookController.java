package app.bringover.integration.google;

import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.ingestion.LeadIngestionRecord;
import app.bringover.domain.lead.ingestion.LeadIngestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/webhooks/google-ads")
@Tag(name = "Google Ads Webhook", description = "Google Ads Lead Form Extension webhook receiver")
public class GoogleAdsWebhookController {

    private final LeadIngestionService ingestionService;
    private final byte[] expectedGoogleKey;

    public GoogleAdsWebhookController(
            LeadIngestionService ingestionService,
            @Value("${app.integrations.google.webhook-key}") String webhookKey
    ) {
        this.ingestionService = ingestionService;
        this.expectedGoogleKey = webhookKey.getBytes(StandardCharsets.UTF_8);
    }

    @Operation(summary = "Receive Google Ads Lead Form Extension webhook payload")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> receive(@RequestBody Map<String, Object> payload) {
        Object keyObj = payload.get("google_key");
        if (keyObj == null || !MessageDigest.isEqual(
                keyObj.toString().getBytes(StandardCharsets.UTF_8), expectedGoogleKey
        )) {
            throw new BadCredentialsException("Invalid or missing google_key.");
        }

        Map<String, String> columns = new LinkedHashMap<>();
        if (payload.get("user_column_data") instanceof Collection<?> cols) {
            for (Object item : cols) {
                if (!(item instanceof Map<?, ?> col)) continue;
                Object colId = col.get("column_id");
                Object strVal = col.get("string_value");
                if (colId != null && strVal != null && !strVal.toString().isBlank()) {
                    columns.put(colId.toString().trim().toUpperCase(Locale.ROOT), strVal.toString().trim());
                }
            }
        }

        String fullName = firstPresent(columns, "FULL_NAME", "FIRST_NAME", "NOME");
        String phone = firstPresent(columns, "PHONE_NUMBER", "TELEFONE", "WHATSAPP");
        String email = firstPresent(columns, "EMAIL");
        String region = firstPresent(columns, "CITY", "REGION", "BAIRRO");
        String externalId = payload.get("lead_id") != null ? payload.get("lead_id").toString() : null;
        String campaign = payload.get("campaign_id") != null ? "google_campaign_" + payload.get("campaign_id") : null;

        Lead saved = ingestionService.ingest(
                new LeadIngestionRecord(
                        fullName,
                        phone,
                        email,
                        LeadSource.GOOGLE_ADS,
                        externalId,
                        campaign,
                        null,
                        region,
                        null,
                        null,
                        payload
                ),
                null
        );

        return Map.of("received", true, "leadId", saved.getId());
    }

    private String firstPresent(Map<String, String> map, String... keys) {
        for (String key : keys) {
            String val = map.get(key);
            if (val != null && !val.isBlank()) return val;
        }
        return null;
    }
}
