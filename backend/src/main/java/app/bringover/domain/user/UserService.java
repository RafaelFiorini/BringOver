package app.bringover.domain.user;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.common.exception.ResourceNotFoundException;
import app.bringover.common.phone.PhoneNormalizer;
import app.bringover.domain.user.dto.ChangePasswordRequest;
import app.bringover.domain.user.dto.CreateUserRequest;
import app.bringover.domain.user.dto.ResetPasswordRequest;
import app.bringover.domain.user.dto.UpdateAvailabilityRequest;
import app.bringover.domain.user.dto.UpdateUserRequest;
import app.bringover.domain.user.dto.UpdateUserStatusRequest;
import app.bringover.domain.user.dto.UserResponse;
import app.bringover.security.UserPrincipal;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PhoneNormalizer phoneNormalizer;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            PhoneNormalizer phoneNormalizer
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.phoneNormalizer = phoneNormalizer;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers(UserPrincipal actor, Role roleFilter, Boolean activeFilter, Long managerIdFilter) {
        List<User> result;
        if (actor.getRole() == Role.ADMIN) {
            result = userRepository.findAllFiltered(roleFilter, activeFilter, managerIdFilter);
        } else if (actor.getRole() == Role.MANAGER) {
            result = userRepository.findTeamFiltered(actor.getId(), roleFilter, activeFilter);
        } else {
            throw new AccessDeniedException("Brokers cannot list other users.");
        }
        return result.stream().map(UserResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public UserResponse getById(UserPrincipal actor, Long targetId) {
        User target = findUserOrThrow(targetId);
        enforceCanView(actor, target);
        return UserResponse.from(target);
    }

    @Transactional
    public UserResponse createUser(UserPrincipal actor, CreateUserRequest req) {
        if (actor.getRole() == Role.BROKER) {
            throw new AccessDeniedException("Brokers cannot create users.");
        }

        String normalizedEmail = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BusinessRuleException("Email is already registered: " + normalizedEmail);
        }

        Role targetRole = req.role();
        User assignedManager = null;

        if (actor.getRole() == Role.MANAGER) {
            if (targetRole != Role.BROKER) {
                throw new AccessDeniedException("Managers can only create BROKER accounts.");
            }
            assignedManager = findUserOrThrow(actor.getId());
        } else if (req.managerId() != null) {
            assignedManager = resolveValidManager(req.managerId());
        }

        validateWorkingHours(req.workStartTime(), req.workEndTime(), req.workTimezone());

        User entity = new User();
        entity.setFullName(req.fullName().trim());
        entity.setEmail(normalizedEmail);
        entity.setPhoneE164(normalizePhone(req.phoneE164()));
        entity.setPasswordHash(passwordEncoder.encode(req.password()));
        entity.setMustChangePassword(true);
        entity.setRole(targetRole);
        entity.setManager(assignedManager);
        entity.setActive(true);
        entity.setAvailabilityStatus(
                req.availabilityStatus() != null ? req.availabilityStatus() : AvailabilityStatus.ONLINE
        );
        entity.setMaxUncontactedLeads(
                req.maxUncontactedLeads() != null ? req.maxUncontactedLeads() : 10
        );
        entity.setWorkStartTime(req.workStartTime());
        entity.setWorkEndTime(req.workEndTime());
        if (req.workTimezone() != null && !req.workTimezone().isBlank()) {
            entity.setWorkTimezone(req.workTimezone().trim());
        }

        return UserResponse.from(userRepository.save(entity));
    }

    @Transactional
    public UserResponse updateUser(UserPrincipal actor, Long targetId, UpdateUserRequest req) {
        User target = findUserOrThrow(targetId);
        boolean isSelf = Objects.equals(actor.getId(), target.getId());

        if (actor.getRole() == Role.BROKER && !isSelf) {
            throw new AccessDeniedException("Brokers can only update their own profile.");
        }
        if (actor.getRole() == Role.MANAGER && !isSelf && !isManagedBy(target, actor.getId())) {
            throw new AccessDeniedException("Managers can only update members of their own team.");
        }

        if (req.fullName() != null) {
            target.setFullName(req.fullName().trim());
        }
        if (req.phoneE164() != null && !req.phoneE164().isBlank()) {
            target.setPhoneE164(normalizePhone(req.phoneE164()));
        }

        if (req.role() != null && req.role() != target.getRole()) {
            if (actor.getRole() != Role.ADMIN) {
                throw new AccessDeniedException("Only admins can change user roles.");
            }
            if (isSelf) {
                throw new BusinessRuleException("Admins cannot change their own role.");
            }
            target.setRole(req.role());
        }

        if (Boolean.TRUE.equals(req.clearManager())) {
            if (actor.getRole() != Role.ADMIN) {
                throw new AccessDeniedException("Only admins can clear a user's manager.");
            }
            target.setManager(null);
        } else if (req.managerId() != null) {
            if (actor.getRole() != Role.ADMIN) {
                throw new AccessDeniedException("Only admins can reassign managers.");
            }
            if (Objects.equals(req.managerId(), target.getId())) {
                throw new BusinessRuleException("A user cannot be their own manager.");
            }
            target.setManager(resolveValidManager(req.managerId()));
        }

        if (req.maxUncontactedLeads() != null) {
            if (actor.getRole() == Role.BROKER) {
                throw new AccessDeniedException("Brokers cannot change their own lead capacity.");
            }
            target.setMaxUncontactedLeads(req.maxUncontactedLeads());
        }

        var nextStart = req.workStartTime() != null ? req.workStartTime() : target.getWorkStartTime();
        var nextEnd = req.workEndTime() != null ? req.workEndTime() : target.getWorkEndTime();
        var nextTz = req.workTimezone() != null ? req.workTimezone().trim() : target.getWorkTimezone();
        validateWorkingHours(nextStart, nextEnd, nextTz);

        target.setWorkStartTime(nextStart);
        target.setWorkEndTime(nextEnd);
        if (nextTz != null && !nextTz.isBlank()) {
            target.setWorkTimezone(nextTz);
        }

        return UserResponse.from(userRepository.save(target));
    }

    @Transactional
    public UserResponse updateAvailability(UserPrincipal actor, Long targetId, UpdateAvailabilityRequest req) {
        User target = findUserOrThrow(targetId);
        enforceCanView(actor, target);
        target.setAvailabilityStatus(req.availabilityStatus());
        return UserResponse.from(userRepository.save(target));
    }

    @Transactional
    public UserResponse updateActiveStatus(UserPrincipal actor, Long targetId, UpdateUserStatusRequest req) {
        if (actor.getRole() == Role.BROKER) {
            throw new AccessDeniedException("Brokers cannot activate or deactivate accounts.");
        }
        User target = findUserOrThrow(targetId);
        if (Objects.equals(actor.getId(), target.getId()) && !req.active()) {
            throw new BusinessRuleException("Users cannot deactivate their own account.");
        }
        if (actor.getRole() == Role.MANAGER && !isManagedBy(target, actor.getId())) {
            throw new AccessDeniedException("Managers can only toggle status for brokers in their own team.");
        }

        target.setActive(req.active());
        if (!req.active()) {
            target.setAvailabilityStatus(AvailabilityStatus.OFFLINE);
        }
        return UserResponse.from(userRepository.save(target));
    }

    @Transactional
    public void changeOwnPassword(UserPrincipal actor, ChangePasswordRequest req) {
        User current = findUserOrThrow(actor.getId());
        if (current.getPasswordHash() == null || !passwordEncoder.matches(req.currentPassword(), current.getPasswordHash())) {
            throw new BusinessRuleException("Current password is incorrect.");
        }
        if (passwordEncoder.matches(req.newPassword(), current.getPasswordHash())) {
            throw new BusinessRuleException("New password must be different from the current password.");
        }
        current.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        current.setMustChangePassword(false);
        userRepository.save(current);
    }

    @Transactional
    public UserResponse resetPassword(UserPrincipal actor, Long targetId, ResetPasswordRequest req) {
        if (actor.getRole() == Role.BROKER) {
            throw new AccessDeniedException("Brokers cannot reset other users' passwords.");
        }
        User target = findUserOrThrow(targetId);
        if (Objects.equals(actor.getId(), target.getId())) {
            throw new BusinessRuleException("Use /api/users/me/password to change your own password.");
        }
        if (actor.getRole() == Role.MANAGER && !isManagedBy(target, actor.getId())) {
            throw new AccessDeniedException("Managers can only reset passwords for brokers in their own team.");
        }
        target.setPasswordHash(passwordEncoder.encode(req.temporaryPassword()));
        target.setMustChangePassword(true);
        return UserResponse.from(userRepository.save(target));
    }

    private String normalizePhone(String raw) {
        try {
            return phoneNormalizer.toE164(raw);
        } catch (PhoneNormalizer.InvalidPhoneException ex) {
            throw new BusinessRuleException("Telefone inválido. Informe DDD + número (ex.: (47) 99999-8888).");
        }
    }

    private User findUserOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    private User resolveValidManager(Long managerId) {
        User manager = findUserOrThrow(managerId);
        if (manager.getRole() == Role.BROKER) {
            throw new BusinessRuleException("Assigned manager must have MANAGER or ADMIN role.");
        }
        return manager;
    }

    private boolean isManagedBy(User target, Long managerId) {
        return target.getManagerId() != null && Objects.equals(target.getManagerId(), managerId);
    }

    private void enforceCanView(UserPrincipal actor, User target) {
        if (actor.getRole() == Role.ADMIN) {
            return;
        }
        if (Objects.equals(actor.getId(), target.getId())) {
            return;
        }
        if (actor.getRole() == Role.MANAGER && isManagedBy(target, actor.getId())) {
            return;
        }
        throw new AccessDeniedException("You do not have permission to access this user.");
    }

    private void validateWorkingHours(java.time.LocalTime start, java.time.LocalTime end, String timezone) {
        if ((start == null) != (end == null)) {
            throw new BusinessRuleException("Both workStartTime and workEndTime must be provided together.");
        }
        if (start != null && !end.isAfter(start)) {
            throw new BusinessRuleException("workEndTime must be after workStartTime.");
        }
        if (timezone != null && !timezone.isBlank()) {
            try {
                ZoneId.of(timezone.trim());
            } catch (Exception ex) {
                throw new BusinessRuleException("Invalid timezone identifier: " + timezone);
            }
        }
    }
}
