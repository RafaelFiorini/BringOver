package app.bringover.domain.lead.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Partial update: null fields are left untouched. */
public record UpdateLeadRequest(
        @Size(min = 1, max = 150) String fullName,
        @Size(min = 1, max = 40) String phone,
        @Email(message = "Invalid email format") @Size(max = 150) String email,
        @Size(max = 150) String campaignName,
        @Size(max = 100) String propertyInterestType,
        @Size(max = 100) String targetRegion,
        @PositiveOrZero BigDecimal budgetMin,
        @PositiveOrZero BigDecimal budgetMax
) {
}
