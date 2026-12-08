package app.bringover.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.bringover.config.RbacDataSeeder;
import app.bringover.domain.permission.AccessLevel;
import app.bringover.domain.permission.PermissionRepository;
import app.bringover.domain.permission.RolePermission;
import app.bringover.domain.permission.RolePermissionRepository;
import app.bringover.domain.user.Role;
import app.bringover.support.ApiTestSupport;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class RbacDataSeederTest extends ApiTestSupport {

    @Autowired RbacDataSeeder seeder;
    @Autowired PermissionRepository permissionRepository;
    @Autowired RolePermissionRepository rolePermissionRepository;

    private Map<String, AccessLevel> grantsOf(Role role) {
        return rolePermissionRepository.findAllByRoleOrderByPermissionIdAsc(role).stream()
                .collect(Collectors.toMap(rp -> rp.getPermission().getScreenKey(), RolePermission::getAccessLevel));
    }

    @Test
    void seedsEveryScreenAndLinksTheThreeProfiles() {
        assertThat(permissionRepository.count()).isEqualTo(8);

        assertThat(grantsOf(Role.ADMIN)).hasSize(8).allSatisfy((screen, level) ->
                assertThat(level).isEqualTo(AccessLevel.FULL));

        assertThat(grantsOf(Role.MANAGER))
                .hasSize(8)
                .containsEntry("settings", AccessLevel.READ_ONLY)
                .containsEntry("leads_pipeline", AccessLevel.TEAM)
                .containsEntry("users", AccessLevel.TEAM);

        assertThat(grantsOf(Role.BROKER))
                .hasSize(7)
                .doesNotContainKey("settings")
                .containsEntry("leads_pipeline", AccessLevel.OWN)
                .containsEntry("routing_rules", AccessLevel.READ_ONLY);
    }

    @Test
    void reseedingIsIdempotentAndRestoresDefaults() {
        var brokerPipeline = rolePermissionRepository.findAllByRoleOrderByPermissionIdAsc(Role.BROKER).stream()
                .filter(rp -> rp.getPermission().getScreenKey().equals("leads_pipeline"))
                .findFirst().orElseThrow();
        brokerPipeline.setAccessLevel(AccessLevel.FULL);
        rolePermissionRepository.save(brokerPipeline);

        long links = rolePermissionRepository.count();
        seeder.seedPermissionsAndRoles();
        seeder.seedPermissionsAndRoles();

        assertThat(permissionRepository.count()).isEqualTo(8);
        assertThat(rolePermissionRepository.count()).isEqualTo(links);
        assertThat(grantsOf(Role.BROKER)).containsEntry("leads_pipeline", AccessLevel.OWN);
    }

    @Test
    void permissionsEndpointsExposeRoleScreensAndAdminOnlyMatrix() throws Exception {
        var broker = newUser("corretor@bringover.app", Role.BROKER, null);
        var admin = newUser("admin@bringover.app", Role.ADMIN, null);

        mvc.perform(get("/api/permissions/me").header("Authorization", bearer(broker)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)));

        mvc.perform(get("/api/permissions/matrix").header("Authorization", bearer(broker)))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/permissions/matrix").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ADMIN", hasSize(8)))
                .andExpect(jsonPath("$.MANAGER", hasSize(8)))
                .andExpect(jsonPath("$.BROKER", hasSize(7)));
    }
}
