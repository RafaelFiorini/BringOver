package app.bringover.domain.user;

import app.bringover.domain.user.dto.ChangePasswordRequest;
import app.bringover.domain.user.dto.CreateUserRequest;
import app.bringover.domain.user.dto.ResetPasswordRequest;
import app.bringover.domain.user.dto.UpdateAvailabilityRequest;
import app.bringover.domain.user.dto.UpdateUserRequest;
import app.bringover.domain.user.dto.UpdateUserStatusRequest;
import app.bringover.domain.user.dto.UserResponse;
import app.bringover.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Corretores, gerentes e administradores do CRM BringOver.
 * Toda regra de escopo (ADMIN / time do MANAGER / próprio BROKER) vive no UserService.
 */
@RestController
@RequestMapping("/api/users")
@Tag(name = "Users", description = "Gestão de usuários, equipes e disponibilidade de corretores")
public class UserController {

    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @Operation(summary = "Listar usuários visíveis ao perfil logado")
    @GetMapping
    public List<UserResponse> list(@AuthenticationPrincipal UserPrincipal me,
                                   @RequestParam(required = false) Role role,
                                   @RequestParam(required = false) Boolean active,
                                   @RequestParam(required = false) Long managerId) {
        return users.listUsers(me, role, active, managerId);
    }

    @Operation(summary = "Detalhar um usuário")
    @GetMapping("/{id}")
    public UserResponse detail(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id) {
        return users.getById(me, id);
    }

    @Operation(summary = "Cadastrar usuário (ADMIN qualquer perfil; MANAGER apenas corretores do seu time)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@AuthenticationPrincipal UserPrincipal me,
                               @Valid @RequestBody CreateUserRequest body) {
        return users.createUser(me, body);
    }

    @Operation(summary = "Atualizar dados, equipe, capacidade ou expediente")
    @PatchMapping("/{id}")
    public UserResponse update(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id,
                               @Valid @RequestBody UpdateUserRequest body) {
        return users.updateUser(me, id, body);
    }

    @Operation(summary = "Alterar disponibilidade (ONLINE / BUSY / OFFLINE)")
    @PatchMapping("/{id}/availability")
    public UserResponse availability(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id,
                                     @Valid @RequestBody UpdateAvailabilityRequest body) {
        return users.updateAvailability(me, id, body);
    }

    @Operation(summary = "Ativar ou desativar conta")
    @PatchMapping("/{id}/status")
    public UserResponse activeFlag(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id,
                                   @Valid @RequestBody UpdateUserStatusRequest body) {
        return users.updateActiveStatus(me, id, body);
    }

    @Operation(summary = "Trocar a própria senha (remove pendência de primeiro acesso)")
    @PostMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal UserPrincipal me,
                               @Valid @RequestBody ChangePasswordRequest body) {
        users.changeOwnPassword(me, body);
    }

    @Operation(summary = "Definir senha temporária e exigir troca no próximo acesso (ADMIN/MANAGER)")
    @PostMapping("/{id}/reset-password")
    public UserResponse resetPassword(@AuthenticationPrincipal UserPrincipal me,
                                      @PathVariable Long id,
                                      @Valid @RequestBody ResetPasswordRequest body) {
        return users.resetPassword(me, id, body);
    }
}
