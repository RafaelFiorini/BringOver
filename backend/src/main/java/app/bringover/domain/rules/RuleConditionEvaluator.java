package app.bringover.domain.rules;

import app.bringover.domain.lead.Lead;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Evaluates a rule's JSON conditions against a Lead.
 * An empty conditions map matches every lead (catch-all rule).
 *
 * Supported keys:
 * - source: ["META_ADS", "WEB_FORM"]
 * - region / target_region: ["Centro", "Praia"]
 * - property_interest_type / property_type: ["Apartamento", "Casa"]
 * - campaign_name: ["Lancamento"]
 * - budget_min: 500000
 * - budget_max: 1500000
 */
@Component
public class RuleConditionEvaluator {

    public boolean matches(Map<String, Object> conditions, Lead lead) {
        if (conditions == null || conditions.isEmpty()) {
            return true;
        }

        if (!matchesExactList(conditions.get("source"), lead.getSource() != null ? lead.getSource().name() : null)) {
            return false;
        }

        Object regionCond = conditions.containsKey("region") ? conditions.get("region") : conditions.get("target_region");
        if (!matchesContainsList(regionCond, lead.getTargetRegion())) {
            return false;
        }

        Object propCond = conditions.containsKey("property_interest_type")
                ? conditions.get("property_interest_type")
                : conditions.get("property_type");
        if (!matchesContainsList(propCond, lead.getPropertyInterestType())) {
            return false;
        }

        if (!matchesContainsList(conditions.get("campaign_name"), lead.getCampaignName())) {
            return false;
        }

        BigDecimal minRequired = toBigDecimal(conditions.get("budget_min"));
        if (minRequired != null) {
            BigDecimal leadHigh = lead.getBudgetMax() != null ? lead.getBudgetMax() : lead.getBudgetMin();
            if (leadHigh == null || leadHigh.compareTo(minRequired) < 0) {
                return false;
            }
        }

        BigDecimal maxAllowed = toBigDecimal(conditions.get("budget_max"));
        if (maxAllowed != null) {
            BigDecimal leadLow = lead.getBudgetMin() != null ? lead.getBudgetMin() : lead.getBudgetMax();
            if (leadLow == null || leadLow.compareTo(maxAllowed) > 0) {
                return false;
            }
        }

        return true;
    }

    private boolean matchesExactList(Object conditionValue, String actual) {
        List<String> allowed = toStringList(conditionValue);
        if (allowed.isEmpty()) return true;
        if (actual == null || actual.isBlank()) return false;
        String normActual = normalize(actual);
        return allowed.stream().anyMatch(item -> normalize(item).equals(normActual));
    }

    private boolean matchesContainsList(Object conditionValue, String actual) {
        List<String> allowed = toStringList(conditionValue);
        if (allowed.isEmpty()) return true;
        if (actual == null || actual.isBlank()) return false;
        String normActual = normalize(actual);
        return allowed.stream().anyMatch(item -> {
            String normItem = normalize(item);
            return normActual.equals(normItem) || normActual.contains(normItem);
        });
    }

    private List<String> toStringList(Object value) {
        if (value == null) return List.of();
        List<String> list = new ArrayList<>();
        if (value instanceof Collection<?> col) {
            for (Object item : col) {
                if (item != null && !item.toString().isBlank()) {
                    list.add(item.toString());
                }
            }
        } else if (!value.toString().isBlank()) {
            list.add(value.toString());
        }
        return list;
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value == null) return null;
        if (value instanceof BigDecimal bd) return bd;
        if (value instanceof Number num) return BigDecimal.valueOf(num.doubleValue());
        String str = value.toString().trim();
        return str.isEmpty() ? null : new BigDecimal(str);
    }

    private String normalize(String value) {
        String nfd = Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return nfd.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }
}
