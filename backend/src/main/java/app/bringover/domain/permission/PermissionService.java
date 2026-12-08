package app.bringover.domain.permission;

import app.bringover.domain.permission.dto.ScreenPermissionResponse;
import app.bringover.domain.user.Role;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PermissionService {

    private final RolePermissionRepository rolePermissionRepository;

    public PermissionService(RolePermissionRepository rolePermissionRepository) {
        this.rolePermissionRepository = rolePermissionRepository;
    }

    @Transactional(readOnly = true)
    public List<ScreenPermissionResponse> getPermissionsForRole(Role role) {
        return rolePermissionRepository.findAllByRoleOrderByPermissionIdAsc(role)
                .stream()
                .map(ScreenPermissionResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Role, List<ScreenPermissionResponse>> getFullMatrix() {
        Map<Role, List<ScreenPermissionResponse>> matrix = new EnumMap<>(Role.class);
        for (Role role : Role.values()) {
            matrix.put(role, getPermissionsForRole(role));
        }
        return matrix;
    }
}
