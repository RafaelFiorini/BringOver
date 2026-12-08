package app.bringover.integration.meta;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Meta WhatsApp Cloud API client for sending approved HSM template messages.
 * Supports dry-run mode when credentials are not configured (safe for local Docker & tests).
 */
@Component
public class WhatsAppCloudClient {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppCloudClient.class);

    private final RestClient restClient;
    private final String accessToken;
    private final String phoneNumberId;
    private final String defaultLanguage;
    private final boolean dryRun;

    public WhatsAppCloudClient(
            @Value("${app.integrations.meta.graph-base-url:https://graph.facebook.com/v21.0}") String baseUrl,
            @Value("${app.integrations.meta.access-token:}") String accessToken,
            @Value("${app.integrations.whatsapp.phone-number-id:}") String phoneNumberId,
            @Value("${app.integrations.whatsapp.default-language:pt_BR}") String defaultLanguage,
            @Value("${app.integrations.whatsapp.dry-run:true}") boolean dryRun
    ) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.accessToken = accessToken != null ? accessToken.trim() : "";
        this.phoneNumberId = phoneNumberId != null ? phoneNumberId.trim() : "";
        this.defaultLanguage = defaultLanguage;
        this.dryRun = dryRun;
    }

    public String sendTemplateMessage(String phoneE164, String templateName, List<String> bodyParameters) {
        String recipientDigits = phoneE164.replaceAll("\\D", "");
        if (dryRun || accessToken.isEmpty() || phoneNumberId.isEmpty()) {
            String simulatedId = "wamid.dryrun." + UUID.randomUUID();
            log.info("[WhatsApp DRY-RUN] Sent template '{}' to {} (params={}) -> {}",
                    templateName, phoneE164, bodyParameters, simulatedId);
            return simulatedId;
        }

        List<Map<String, Object>> parameters = bodyParameters.stream()
                .map(val -> Map.<String, Object>of("type", "text", "text", val))
                .toList();

        Map<String, Object> template = new LinkedHashMap<>();
        template.put("name", templateName);
        template.put("language", Map.of("code", defaultLanguage));
        if (!parameters.isEmpty()) {
            template.put("components", List.of(Map.of("type", "body", "parameters", parameters)));
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("messaging_product", "whatsapp");
        body.put("to", recipientDigits);
        body.put("type", "template");
        body.put("template", template);

        Map<String, Object> response = restClient.post()
                .uri("/{phoneNumberId}/messages", phoneNumberId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });

        if (response != null && response.get("messages") instanceof List<?> messages && !messages.isEmpty()) {
            Object first = messages.get(0);
            if (first instanceof Map<?, ?> msgMap && msgMap.get("id") != null) {
                return msgMap.get("id").toString();
            }
        }
        throw new IllegalStateException("WhatsApp Cloud API did not return a message id (WAMID).");
    }
}
