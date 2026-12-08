package app.bringover.domain.rules;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.common.exception.ResourceNotFoundException;
import app.bringover.domain.rules.dto.BusinessRuleDtos;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import app.bringover.security.UserPrincipal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BusinessRuleService {

    private final BusinessRuleRepository ruleRepository;
    private final UserRepository userRepository;

    public BusinessRuleService(BusinessRuleRepository ruleRepository, UserRepository userRepository) {
        this.ruleRepository = ruleRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<BusinessRuleDtos.RuleResponse> listRules(RuleCategory category, Boolean active) {
        return ruleRepository.findAllFiltered(category, active).stream()
                .map(BusinessRuleDtos.RuleResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public BusinessRuleDtos.RuleResponse getRule(Long id) {
        return BusinessRuleDtos.RuleResponse.from(findRuleOrThrow(id));
    }

    @Transactional
    public BusinessRuleDtos.RuleResponse createRule(UserPrincipal actor, BusinessRuleDtos.CreateRuleRequest req) {
        requireWriter(actor);
        validateActions(actor, req.ruleCategory(), req.actionsJson());

        User creator = userRepository.findById(actor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actor.getId()));

        BusinessRule rule = new BusinessRule();
        rule.setName(req.name().trim());
        rule.setRuleCategory(req.ruleCategory());
        rule.setPriority(req.priority() != null ? req.priority() : 100);
        rule.setActive(req.active() == null || req.active());
        rule.setConditionsJson(new LinkedHashMap<>(req.conditionsJson()));
        rule.setActionsJson(new LinkedHashMap<>(req.actionsJson()));
        rule.setCreatedBy(creator);

        return BusinessRuleDtos.RuleResponse.from(ruleRepository.save(rule));
    }

    @Transactional
    public BusinessRuleDtos.RuleResponse updateRule(UserPrincipal actor, Long id, BusinessRuleDtos.UpdateRuleRequest req) {
        requireWriter(actor);
        BusinessRule rule = findRuleOrThrow(id);
        enforceCanModify(actor, rule);

        if (req.name() != null) {
            rule.setName(req.name().trim());
        }
        if (req.priority() != null) {
            rule.setPriority(req.priority());
        }
        if (req.active() != null) {
            rule.setActive(req.active());
        }
        if (req.conditionsJson() != null) {
            rule.setConditionsJson(new LinkedHashMap<>(req.conditionsJson()));
        }
        if (req.actionsJson() != null) {
            validateActions(actor, rule.getRuleCategory(), req.actionsJson());
            rule.setActionsJson(new LinkedHashMap<>(req.actionsJson()));
        }

        return BusinessRuleDtos.RuleResponse.from(ruleRepository.save(rule));
    }

    @Transactional
    public BusinessRuleDtos.RuleResponse toggleActive(UserPrincipal actor, Long id, boolean active) {
        requireWriter(actor);
        BusinessRule rule = findRuleOrThrow(id);
        enforceCanModify(actor, rule);
        rule.setActive(active);
        return BusinessRuleDtos.RuleResponse.from(ruleRepository.save(rule));
    }

    @Transactional
    public void deleteRule(UserPrincipal actor, Long id) {
        if (actor.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Only admins can delete business rules.");
        }
        BusinessRule rule = findRuleOrThrow(id);
        ruleRepository.delete(rule);
    }

    private void requireWriter(UserPrincipal actor) {
        if (actor.getRole() == Role.BROKER) {
            throw new AccessDeniedException("Brokers have read-only access to business rules.");
        }
    }

    private void enforceCanModify(UserPrincipal actor, BusinessRule rule) {
        if (actor.getRole() == Role.ADMIN) {
            return;
        }
        if (rule.getCreatedBy() == null || !Objects.equals(rule.getCreatedBy().getId(), actor.getId())) {
            throw new AccessDeniedException("Managers can only modify rules they created for their team.");
        }
    }

    private void validateActions(UserPrincipal actor, RuleCategory category, Map<String, Object> actions) {
        if (actions == null || actions.isEmpty()) {
            throw new BusinessRuleException("actionsJson cannot be empty.");
        }
        switch (category) {
            case ROUTING -> validateRoutingActions(actor, actions);
            case SLA_REASSIGNMENT -> validateSlaActions(actions);
            case INACTIVITY_FOLLOWUP -> validateInactivityActions(actions);
        }
    }

    private void validateRoutingActions(UserPrincipal actor, Map<String, Object> actions) {
        Object strategyRaw = actions.get("strategy");
        if (strategyRaw != null) {
            try {
                RoutingStrategy.valueOf(strategyRaw.toString().trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new BusinessRuleException("Invalid routing strategy: " + strategyRaw);
            }
        }

        if (actions.containsKey("sla_minutes")) {
            long sla = parseLong(actions.get("sla_minutes"), "sla_minutes");
            if (sla <= 0) {
                throw new BusinessRuleException("sla_minutes must be > 0.");
            }
        }

        List<Long> targetIds = extractUserIds(actions.get("target_user_ids"));
        if (actor.getRole() == Role.MANAGER && targetIds.isEmpty()) {
            throw new BusinessRuleException("Managers must explicitly specify target_user_ids within their team.");
        }
        for (Long userId : targetIds) {
            User target = userRepository.findById(userId)
                    .orElseThrow(() -> new BusinessRuleException("Target user not found: " + userId));
            if (actor.getRole() == Role.MANAGER
                    && !Objects.equals(target.getId(), actor.getId())
                    && !Objects.equals(target.getManagerId(), actor.getId())) {
                throw new AccessDeniedException("Managers can only include users from their own team in routing rules.");
            }
        }
    }

    private void validateSlaActions(Map<String, Object> actions) {
        long timeout = parseLong(actions.get("timeout_minutes"), "timeout_minutes");
        if (timeout <= 0) {
            throw new BusinessRuleException("timeout_minutes must be > 0.");
        }
        if (actions.containsKey("max_reassignments")) {
            long maxReassign = parseLong(actions.get("max_reassignments"), "max_reassignments");
            if (maxReassign < 0) {
                throw new BusinessRuleException("max_reassignments must be >= 0.");
            }
        }
        if (actions.containsKey("fallback_manager_id") && actions.get("fallback_manager_id") != null) {
            long managerId = parseLong(actions.get("fallback_manager_id"), "fallback_manager_id");
            User manager = userRepository.findById(managerId)
                    .orElseThrow(() -> new BusinessRuleException("fallback_manager_id not found: " + managerId));
            if (manager.getRole() == Role.BROKER) {
                throw new BusinessRuleException("fallback_manager_id must reference a MANAGER or ADMIN.");
            }
        }
    }

    private void validateInactivityActions(Map<String, Object> actions) {
        if (actions.containsKey("steps") && actions.get("steps") != null) {
            if (!(actions.get("steps") instanceof Collection<?> steps) || steps.isEmpty()) {
                throw new BusinessRuleException("steps must be a non-empty array of follow-up stages.");
            }
            for (Object item : steps) {
                if (!(item instanceof Map<?, ?> stepMap)) {
                    throw new BusinessRuleException("Each element in steps must be an object.");
                }
                long afterDays = parseLong(stepMap.get("after_days"), "steps[].after_days");
                if (afterDays <= 0) {
                    throw new BusinessRuleException("steps[].after_days must be > 0.");
                }
            }
        } else {
            long days = parseLong(actions.get("inactive_days"), "inactive_days");
            if (days <= 0) {
                throw new BusinessRuleException("inactive_days must be > 0.");
            }
        }
        if (actions.containsKey("cooldown_days") && actions.get("cooldown_days") != null) {
            long cooldown = parseLong(actions.get("cooldown_days"), "cooldown_days");
            if (cooldown <= 0) {
                throw new BusinessRuleException("cooldown_days must be > 0.");
            }
        }
    }

    private List<Long> extractUserIds(Object raw) {
        if (raw == null) return List.of();
        if (!(raw instanceof Collection<?> col)) {
            throw new BusinessRuleException("target_user_ids must be an array of user IDs.");
        }
        List<Long> ids = new ArrayList<>();
        for (Object item : col) {
            ids.add(parseLong(item, "target_user_ids"));
        }
        return ids;
    }

    private long parseLong(Object value, String fieldName) {
        if (value == null) {
            throw new BusinessRuleException("Missing required action field: " + fieldName);
        }
        try {
            return value instanceof Number n ? n.longValue() : Long.parseLong(value.toString().trim());
        } catch (NumberFormatException ex) {
            throw new BusinessRuleException("Field '" + fieldName + "' must be numeric.");
        }
    }

    private BusinessRule findRuleOrThrow(Long id) {
        return ruleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Business rule not found with id: " + id));
    }
}
