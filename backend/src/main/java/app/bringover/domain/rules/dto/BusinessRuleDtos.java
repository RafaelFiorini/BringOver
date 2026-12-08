package app.bringover.domain.rules.dto;

import app.bringover.domain.rules.BusinessRule;
import app.bringover.domain.rules.RuleCategory;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;

public final class BusinessRuleDtos {

    private BusinessRuleDtos() {
    }

    public record CreateRuleRequest(
            @NotBlank(message = "Rule name is required") @Size(max = 120) String name,
            @NotNull(message = "Rule category is required") RuleCategory ruleCategory,
            @Min(value = 1, message = "Priority must be >= 1") Integer priority,
            Boolean active,
            @NotNull(message = "conditionsJson is required") Map<String, Object> conditionsJson,
            @NotNull(message = "actionsJson is required") Map<String, Object> actionsJson
    ) {
    }

    public record UpdateRuleRequest(
            @Size(min = 1, max = 120) String name,
            @Min(value = 1, message = "Priority must be >= 1") Integer priority,
            Boolean active,
            Map<String, Object> conditionsJson,
            Map<String, Object> actionsJson
    ) {
    }

    public record ToggleActiveRequest(
            @NotNull(message = "Active flag is required") Boolean active
    ) {
    }

    public record RuleResponse(
            Long id,
            String name,
            RuleCategory ruleCategory,
            int priority,
            boolean active,
            Map<String, Object> conditionsJson,
            Map<String, Object> actionsJson,
            Long createdById,
            String createdByName,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static RuleResponse from(BusinessRule r) {
            return new RuleResponse(
                    r.getId(),
                    r.getName(),
                    r.getRuleCategory(),
                    r.getPriority(),
                    r.isActive(),
                    r.getConditionsJson(),
                    r.getActionsJson(),
                    r.getCreatedBy() != null ? r.getCreatedBy().getId() : null,
                    r.getCreatedBy() != null ? r.getCreatedBy().getFullName() : null,
                    r.getCreatedAt(),
                    r.getUpdatedAt()
            );
        }
    }
}
