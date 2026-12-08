package app.bringover.domain.permission;

import app.bringover.domain.user.Role;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RolePermissionRepository extends JpaRepository<RolePermission, Long> {

    List<RolePermission> findAllByRoleOrderByPermissionIdAsc(Role role);

    Optional<RolePermission> findByRoleAndPermissionId(Role role, Long permissionId);
}
