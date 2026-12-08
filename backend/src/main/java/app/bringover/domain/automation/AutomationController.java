package app.bringover.domain.automation;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.common.exception.ResourceNotFoundException;
import app.bringover.domain.automation.dto.AutomationJobResponse;
import app.bringover.domain.lead.dto.LeadViews;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/automations")
@Tag(name = "Automations", description = "SLA monitor, inactivity follow-up cadence, and automation job queue")
public class AutomationController {

    private final AutomationJobRepository jobRepository;
    private final SlaMonitorService slaMonitorService;
    private final InactivityScannerService inactivityScannerService;
    private final WhatsAppDispatchWorker whatsAppDispatchWorker;

    public AutomationController(
            AutomationJobRepository jobRepository,
            SlaMonitorService slaMonitorService,
            InactivityScannerService inactivityScannerService,
            WhatsAppDispatchWorker whatsAppDispatchWorker
    ) {
        this.jobRepository = jobRepository;
        this.slaMonitorService = slaMonitorService;
        this.inactivityScannerService = inactivityScannerService;
        this.whatsAppDispatchWorker = whatsAppDispatchWorker;
    }

    @Operation(summary = "List automation jobs (ADMIN/MANAGER)")
    @GetMapping("/jobs")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Transactional(readOnly = true)
    public LeadViews.PageResponse<AutomationJobResponse> listJobs(
            @RequestParam(required = false) AutomationJobStatus status,
            @RequestParam(required = false) AutomationJobType jobType,
            @RequestParam(required = false) Long leadId,
            @PageableDefault(size = 30) Pageable pageable
    ) {
        Page<AutomationJobResponse> page = jobRepository
                .findAllFiltered(status, jobType, leadId, pageable)
                .map(AutomationJobResponse::from);
        return LeadViews.PageResponse.of(page);
    }

    @Operation(summary = "Cancel a pending automation job (ADMIN/MANAGER)")
    @PostMapping("/jobs/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Transactional
    public AutomationJobResponse cancelJob(@PathVariable Long id) {
        AutomationJob job = jobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Automation job not found: " + id));
        if (job.getStatus() != AutomationJobStatus.PENDING) {
            throw new BusinessRuleException("Only PENDING jobs can be cancelled.");
        }
        job.setStatus(AutomationJobStatus.CANCELLED);
        return AutomationJobResponse.from(jobRepository.save(job));
    }

    @Operation(summary = "Manually trigger an SLA breach sweep (ADMIN only)")
    @PostMapping("/run/sla")
    @PreAuthorize("hasRole('ADMIN')")
    public SlaMonitorService.SlaSweepResult runSlaSweep() {
        return slaMonitorService.processBreachedSlas();
    }

    @Operation(summary = "Manually trigger an inactivity follow-up scan (ADMIN only)")
    @PostMapping("/run/inactivity")
    @PreAuthorize("hasRole('ADMIN')")
    public InactivityScannerService.InactivitySweepResult runInactivityScan() {
        return inactivityScannerService.scanInactiveLeads();
    }

    @Operation(summary = "Manually trigger due WhatsApp template dispatches (ADMIN only)")
    @PostMapping("/run/whatsapp")
    @PreAuthorize("hasRole('ADMIN')")
    public WhatsAppDispatchWorker.DispatchResult runWhatsAppDispatch() {
        return whatsAppDispatchWorker.processDueDispatches();
    }
}
