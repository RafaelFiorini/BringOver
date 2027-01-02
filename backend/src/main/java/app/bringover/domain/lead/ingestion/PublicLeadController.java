package app.bringover.domain.lead.ingestion;

import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.ingestion.dto.WebFormLeadRequest;
import app.bringover.domain.lead.ingestion.dto.WebFormLeadResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/leads")
@Tag(name = "Public Ingestion", description = "Public lead capture endpoints protected by API Key")
public class PublicLeadController {

    public static final String API_KEY_HEADER = "X-API-Key";

    private final LeadIngestionService ingestionService;
    private final byte[] expectedApiKey;

    public PublicLeadController(
            LeadIngestionService ingestionService,
            @Value("${app.ingestion.web-form-api-key}") String apiKey
    ) {
        this.ingestionService = ingestionService;
        this.expectedApiKey = apiKey.getBytes(StandardCharsets.UTF_8);
    }

    @Operation(summary = "Capture a lead from a public website form (requires X-API-Key header)")
    @PostMapping("/web-form")
    @ResponseStatus(HttpStatus.CREATED)
    public WebFormLeadResponse captureWebForm(
            @RequestHeader(value = API_KEY_HEADER, required = false) String apiKey,
            @Valid @RequestBody WebFormLeadRequest req
    ) {
        if (apiKey == null || !MessageDigest.isEqual(apiKey.getBytes(StandardCharsets.UTF_8), expectedApiKey)) {
            throw new BadCredentialsException("Invalid or missing API key.");
        }
        return ingestPublicForm(req);
    }

    @Operation(summary = "Capture a lead from a built-in BringOver property landing page (/imovel/:slug)")
    @PostMapping("/landing-page")
    @ResponseStatus(HttpStatus.CREATED)
    public WebFormLeadResponse captureLandingPage(@Valid @RequestBody WebFormLeadRequest req) {
        return ingestPublicForm(req);
    }

    private WebFormLeadResponse ingestPublicForm(WebFormLeadRequest req) {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("fullName", req.fullName());
        raw.put("phone", req.phone());
        if (req.email() != null) raw.put("email", req.email());
        if (req.utmSource() != null) raw.put("utmSource", req.utmSource());
        if (req.utmMedium() != null) raw.put("utmMedium", req.utmMedium());
        if (req.utmCampaign() != null) raw.put("utmCampaign", req.utmCampaign());
        if (req.pageUrl() != null) raw.put("pageUrl", req.pageUrl());
        if (req.extraFields() != null && !req.extraFields().isEmpty()) raw.put("extraFields", req.extraFields());

        String campaign = req.campaignName() != null ? req.campaignName() : req.utmCampaign();

        Lead saved = ingestionService.ingest(
                new LeadIngestionRecord(
                        req.fullName(),
                        req.phone(),
                        req.email(),
                        LeadSource.WEB_FORM,
                        null,
                        campaign,
                        req.propertyInterestType(),
                        req.targetRegion(),
                        req.budgetMin(),
                        req.budgetMax(),
                        raw
                ),
                null
        );

        return WebFormLeadResponse.from(saved);
    }
}
