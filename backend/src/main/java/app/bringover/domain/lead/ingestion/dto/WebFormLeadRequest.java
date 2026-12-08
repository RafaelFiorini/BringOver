package app.bringover.domain.lead.ingestion.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Map;

public record WebFormLeadRequest(
        @NotBlank(message = "Name is required") @Size(max = 150) String fullName,
        @NotBlank(message = "Phone is required") @Size(max = 40) String phone,
        @Email(message = "Invalid email format") @Size(max = 150) String email,
        @Size(max = 150) String campaignName,
        @Size(max = 100) String propertyInterestType,
        @Size(max = 100) String targetRegion,
        @PositiveOrZero BigDecimal budgetMin,
        @PositiveOrZero BigDecimal budgetMax,
        @Size(max = 100) String utmSource,
        @Size(max = 100) String utmMedium,
        @Size(max = 150) String utmCampaign,
        @Size(max = 500) String pageUrl,
        Map<String, Object> extraFields
) {
}
