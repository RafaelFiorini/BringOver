package app.bringover.domain.settings;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
@Tag(name = "Platform Settings", description = "Global platform routing window, queue policy, and default SLA")
public class SettingsController {

    private final PlatformSettingsService settingsService;

    public SettingsController(PlatformSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @Operation(summary = "Get global platform routing and SLA settings (ADMIN/MANAGER)")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public PlatformSettingsService.SettingsResponse getSettings() {
        return settingsService.getSettings();
    }

    @Operation(summary = "Update global platform routing window and default SLA (ADMIN only)")
    @PatchMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PlatformSettingsService.SettingsResponse updateSettings(
            @Valid @RequestBody PlatformSettingsService.UpdateSettingsRequest request
    ) {
        return settingsService.updateSettings(request);
    }
}
