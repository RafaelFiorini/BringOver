package app.bringover.domain.lead;

import app.bringover.domain.lead.dto.CreateLeadRequest;
import app.bringover.domain.lead.dto.LeadCommands;
import app.bringover.domain.lead.dto.LeadFilter;
import app.bringover.domain.lead.dto.LeadViews;
import app.bringover.domain.lead.dto.UpdateLeadRequest;
import app.bringover.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/leads")
@Tag(name = "Leads", description = "Gestão de leads, funil, timeline de interações e alertas de duplicidade")
public class LeadController {

    private final LeadService leadService;

    public LeadController(LeadService leadService) {
        this.leadService = leadService;
    }

    @Operation(summary = "Listar leads paginados com filtros e escopo RBAC")
    @GetMapping
    public LeadViews.PageResponse<LeadViews.LeadSummary> list(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(required = false) List<LeadStatus> status,
            @RequestParam(required = false) LeadSource source,
            @RequestParam(required = false) Long assignedBrokerId,
            @RequestParam(required = false) Boolean unassigned,
            @RequestParam(required = false) DuplicateStatus duplicateStatus,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        LeadFilter filter = new LeadFilter(
                status, source, assignedBrokerId, unassigned, duplicateStatus, region, q, createdFrom, createdTo
        );
        return leadService.listLeads(actor, filter, pageable);
    }

    @Operation(summary = "Cadastrar lead (apenas nome e telefone obrigatórios; retorna alerta de duplicidade se houver)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LeadViews.LeadDetail create(
            @AuthenticationPrincipal UserPrincipal actor,
            @Valid @RequestBody CreateLeadRequest request
    ) {
        return leadService.createLead(actor, request);
    }

    @Operation(summary = "Detalhar lead com banner/lista de alertas de duplicidade")
    @GetMapping("/{id}")
    public LeadViews.LeadDetail detail(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id
    ) {
        return leadService.getDetail(actor, id);
    }

    @Operation(summary = "Atualizar dados do lead")
    @PatchMapping("/{id}")
    public LeadViews.LeadDetail update(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id,
            @Valid @RequestBody UpdateLeadRequest request
    ) {
        return leadService.updateLead(actor, id, request);
    }

    @Operation(summary = "Alterar estágio do funil (marca firstContactAt ao sair de NEW)")
    @PatchMapping("/{id}/status")
    public LeadViews.LeadDetail changeStatus(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id,
            @Valid @RequestBody LeadCommands.ChangeStatus command
    ) {
        return leadService.changeStatus(actor, id, command);
    }

    @Operation(summary = "Atribuir ou reatribuir lead a um corretor (MANAGER/ADMIN)")
    @PatchMapping("/{id}/assign")
    public LeadViews.LeadDetail reassign(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id,
            @Valid @RequestBody LeadCommands.Reassign command
    ) {
        return leadService.reassignLead(actor, id, command);
    }

    @Operation(summary = "Listar timeline de interações do lead")
    @GetMapping("/{id}/interactions")
    public LeadViews.PageResponse<LeadViews.Interaction> listInteractions(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id,
            @PageableDefault(size = 30) Pageable pageable
    ) {
        return leadService.listInteractions(actor, id, pageable);
    }

    @Operation(summary = "Registrar interação manual (CALL, WHATSAPP_OUT ou NOTE)")
    @PostMapping("/{id}/interactions")
    @ResponseStatus(HttpStatus.CREATED)
    public LeadViews.Interaction logInteraction(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id,
            @Valid @RequestBody LeadCommands.LogInteraction command
    ) {
        return leadService.logInteraction(actor, id, command);
    }

    @Operation(summary = "Executar motor de roteamento automático no lead (MANAGER/ADMIN)")
    @PostMapping("/{id}/route")
    public LeadViews.LeadDetail routeLead(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id
    ) {
        return leadService.triggerRouting(actor, id);
    }

    @Operation(summary = "Classificar alerta de duplicidade (SAME_HOUSEHOLD, SAME_PERSON ou DIFFERENT_PERSON)")
    @PatchMapping("/{id}/duplicates/{matchId}")
    public LeadViews.LeadDetail resolveDuplicate(
            @AuthenticationPrincipal UserPrincipal actor,
            @PathVariable Long id,
            @PathVariable Long matchId,
            @Valid @RequestBody LeadCommands.ResolveDuplicate command
    ) {
        return leadService.resolveDuplicate(actor, id, matchId, command);
    }
}
