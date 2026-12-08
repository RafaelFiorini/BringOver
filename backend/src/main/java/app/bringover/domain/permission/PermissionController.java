package app.bringover.domain.permission;

import app.bringover.domain.permission.dto.ScreenPermissionResponse;
import app.bringover.domain.user.Role;
import app.bringover.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/permissions")
@Tag(name = "Permissions", description = "Screen-level RBAC permissions linked to user roles")
public class PermissionController {

    private final PermissionService permissionService;

    public PermissionController(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @GetMapping("/me")
    @Operation(summary = "List screen permissions granted to the authenticated user's role")
    public ResponseEntity<List<ScreenPermissionResponse>> myPermissions(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(permissionService.getPermissionsForRole(principal.getRole()));
    }

    @GetMapping("/matrix")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Retrieve the full RBAC screen permission matrix across all roles (ADMIN only)")
    public ResponseEntity<Map<Role, List<ScreenPermissionResponse>>> fullMatrix() {
        return ResponseEntity.ok(permissionService.getFullMatrix());
    }
}
