package app.bringover.domain.rules;

import app.bringover.domain.rules.dto.BusinessRuleDtos;
import app.bringover.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rules")
@Tag(name = "Business Rules", description = "Dynamic routing, SLA reassignment, and inactivity follow-up rules")
public class BusinessRuleController {

    private final BusinessRuleService ruleService;

    public BusinessRuleController(BusinessRuleService ruleService) {
        this.ruleService = ruleService;
    }

    @Operation(summary = "List business rules ordered by priority")
    @GetMapping
    public List<BusinessRuleDtos.RuleResponse> list(
            @RequestParam(required = false) RuleCategory category,
            @RequestParam(required = false) Boolean active
    ) {
        return ruleService.listRules(category, active);
    }

    @Operation(summary = "Get business rule details")
    @GetMapping("/{id}")
    public BusinessRuleDtos.RuleResponse detail(@PathVariable Long id) {
        return ruleService.getRule(id);
    }

    @Operation(summary = "Create a business rule (ADMIN global; MANAGER team scope)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BusinessRuleDtos.RuleResponse create(
            @AuthenticationPrincipal UserPrincipal actor,
            @Valid @RequestBody BusinessRuleDtos.CreateRuleRequest request
    ) {
        return ruleService.createRule(actor, request);
    }

    @Operation(summary = "Update a business rule")
    @PatchMapping("/{id}")
    public BusinessRuleDtos.RuleResponse update(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id,
            @Valid @RequestBody BusinessRuleDtos.UpdateRuleRequest request
    ) {
        return ruleService.updateRule(actor, id, request);
    }

    @Operation(summary = "Enable or disable a business rule")
    @PatchMapping("/{id}/active")
    public BusinessRuleDtos.RuleResponse toggleActive(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id,
            @Valid @RequestBody BusinessRuleDtos.ToggleActiveRequest request
    ) {
        return ruleService.toggleActive(actor, id, request.active());
    }

    @Operation(summary = "Delete a business rule (ADMIN only)")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id
    ) {
        ruleService.deleteRule(actor, id);
    }
}
