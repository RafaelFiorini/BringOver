package app.bringover.integration.meta;

import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class MetaGraphClient {

    private static final Logger log = LoggerFactory.getLogger(MetaGraphClient.class);

    private final RestClient restClient;
    private final String accessToken;

    public MetaGraphClient(
            @Value("${app.integrations.meta.graph-base-url:https://graph.facebook.com/v21.0}") String baseUrl,
            @Value("${app.integrations.meta.access-token:}") String accessToken
    ) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.accessToken = accessToken != null ? accessToken.trim() : "";
    }

    public Optional<Map<String, Object>> fetchLeadGenDetails(String leadgenId) {
        if (accessToken.isEmpty() || leadgenId == null || leadgenId.isBlank()) {
            return Optional.empty();
        }
        try {
            Map<String, Object> body = restClient.get()
                    .uri("/{leadgenId}?fields=id,created_time,field_data,campaign_name,ad_name", leadgenId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            return Optional.ofNullable(body);
        } catch (Exception ex) {
            log.warn("Failed to fetch Meta leadgen {}: {}", leadgenId, ex.getMessage());
            return Optional.empty();
        }
    }
}
