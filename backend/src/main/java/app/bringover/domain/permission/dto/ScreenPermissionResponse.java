package app.bringover.domain.permission.dto;

import app.bringover.domain.permission.AccessLevel;
import app.bringover.domain.permission.RolePermission;

public record ScreenPermissionResponse(
        String code,
        String screenKey,
        String name,
        String description,
        AccessLevel accessLevel
) {
    public static ScreenPermissionResponse from(RolePermission rp) {
        var p = rp.getPermission();
        return new ScreenPermissionResponse(
                p.getCode(),
                p.getScreenKey(),
                p.getName(),
                p.getDescription(),
                rp.getAccessLevel()
        );
    }
}
