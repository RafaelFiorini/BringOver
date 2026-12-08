package app.bringover.domain.lead;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.common.exception.ResourceNotFoundException;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import app.bringover.security.UserPrincipal;
import jakarta.persistence.criteria.JoinType;
import java.util.Objects;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Who can see / act on which leads.
 * ADMIN: everything. MANAGER: unassigned queue + own leads + leads of brokers in the team. BROKER: own leads.
 */
@Component
public class LeadAccessPolicy {

    private final UserRepository userRepository;

    public LeadAccessPolicy(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public boolean canView(UserPrincipal actor, Lead lead) {
        User broker = lead.getAssignedBroker();
        return switch (actor.getRole()) {
            case ADMIN -> true;
            case BROKER -> broker != null && Objects.equals(broker.getId(), actor.getId());
            case MANAGER -> broker == null
                    || Objects.equals(broker.getId(), actor.getId())
                    || Objects.equals(broker.getManagerId(), actor.getId());
        };
    }

    public void requireView(UserPrincipal actor, Lead lead) {
        if (!canView(actor, lead)) {
            throw new AccessDeniedException("You do not have access to this lead.");
        }
    }

    public void requireSupervisor(UserPrincipal actor) {
        if (actor.getRole() == Role.BROKER) {
            throw new AccessDeniedException("Only managers and admins can perform this action.");
        }
    }

    /** Restricts a lead query to the actor's visibility scope. */
    public Specification<Lead> scope(UserPrincipal actor) {
        return (root, query, cb) -> switch (actor.getRole()) {
            case ADMIN -> cb.conjunction();
            case BROKER -> cb.equal(root.get("assignedBroker").get("id"), actor.getId());
            case MANAGER -> {
                var broker = root.join("assignedBroker", JoinType.LEFT);
                var brokerManager = broker.join("manager", JoinType.LEFT);
                yield cb.or(
                        cb.isNull(broker.get("id")),
                        cb.equal(broker.get("id"), actor.getId()),
                        cb.equal(brokerManager.get("id"), actor.getId()));
            }
        };
    }

    /**
     * Resolves who may receive a lead from this actor.
     * Brokers can only hold leads themselves; managers assign within their team; admins to anyone active.
     */
    public User resolveAssignee(UserPrincipal actor, Long brokerId) {
        User target = userRepository.findById(brokerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + brokerId));

        if (!target.isActive()) {
            throw new BusinessRuleException("Cannot assign leads to an inactive user.");
        }
        if (target.getRole() == Role.ADMIN) {
            throw new BusinessRuleException("Leads can only be assigned to brokers or managers.");
        }
        boolean self = Objects.equals(target.getId(), actor.getId());
        switch (actor.getRole()) {
            case BROKER -> {
                if (!self) throw new AccessDeniedException("Brokers can only assign leads to themselves.");
            }
            case MANAGER -> {
                if (!self && !Objects.equals(target.getManagerId(), actor.getId())) {
                    throw new AccessDeniedException("Managers can only assign leads within their own team.");
                }
            }
            case ADMIN -> { }
        }
        return target;
    }
}
