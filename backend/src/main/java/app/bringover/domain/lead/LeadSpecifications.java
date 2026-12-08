package app.bringover.domain.lead;

import app.bringover.domain.lead.dto.LeadFilter;
import jakarta.persistence.criteria.Predicate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

public final class LeadSpecifications {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Sao_Paulo");

    private LeadSpecifications() {
    }

    public static Specification<Lead> matching(LeadFilter f) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (f == null) return cb.conjunction();

            if (f.status() != null && !f.status().isEmpty()) {
                p.add(root.get("status").in(f.status()));
            }
            if (f.source() != null) {
                p.add(cb.equal(root.get("source"), f.source()));
            }
            if (f.assignedBrokerId() != null) {
                p.add(cb.equal(root.get("assignedBroker").get("id"), f.assignedBrokerId()));
            }
            if (Boolean.TRUE.equals(f.unassigned())) {
                p.add(cb.isNull(root.get("assignedBroker")));
            }
            if (f.duplicateStatus() != null) {
                p.add(cb.equal(root.get("duplicateStatus"), f.duplicateStatus()));
            }
            if (hasText(f.region())) {
                p.add(cb.like(cb.lower(root.get("targetRegion")), "%" + f.region().trim().toLowerCase() + "%"));
            }
            if (hasText(f.q())) {
                String term = "%" + f.q().trim().toLowerCase() + "%";
                String digits = f.q().replaceAll("\\D", "");
                List<Predicate> any = new ArrayList<>();
                any.add(cb.like(cb.lower(root.get("fullName")), term));
                any.add(cb.like(cb.lower(root.get("email")), term));
                if (digits.length() >= 4) {
                    any.add(cb.like(root.get("phoneE164"), "%" + digits + "%"));
                }
                p.add(cb.or(any.toArray(Predicate[]::new)));
            }
            if (f.createdFrom() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("createdAt"),
                        f.createdFrom().atStartOfDay(BUSINESS_ZONE).toInstant()));
            }
            if (f.createdTo() != null) {
                p.add(cb.lessThan(root.get("createdAt"),
                        f.createdTo().plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
