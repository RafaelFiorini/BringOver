package app.bringover.domain.rules;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BusinessRuleRepository extends JpaRepository<BusinessRule, Long> {

    List<BusinessRule> findAllByRuleCategoryAndActiveTrueOrderByPriorityAscIdAsc(RuleCategory ruleCategory);

    @Query("""
            SELECT r FROM BusinessRule r
            WHERE (:category IS NULL OR r.ruleCategory = :category)
              AND (:active IS NULL OR r.active = :active)
            ORDER BY r.priority ASC, r.id ASC
            """)
    List<BusinessRule> findAllFiltered(
            @Param("category") RuleCategory category,
            @Param("active") Boolean active
    );
}
