package app.bringover.domain.lead.dto;

import app.bringover.domain.lead.LeadSource;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Only name and phone are mandatory; everything else is enrichment. */
public record CreateLeadRequest(
        @NotBlank(message = "Name is required") @Size(max = 150) String fullName,
        @NotBlank(message = "Phone is required") @Size(max = 40) String phone,
        @Email(message = "Invalid email format") @Size(max = 150) String email,
        LeadSource source,
        @Size(max = 100) String externalId,
        @Size(max = 150) String campaignName,
        @Size(max = 100) String propertyInterestType,
        @Size(max = 100) String targetRegion,
        @PositiveOrZero BigDecimal budgetMin,
        @PositiveOrZero BigDecimal budgetMax,
        Long assignedBrokerId
) {
}
