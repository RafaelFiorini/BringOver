package app.bringover.domain.analytics;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.domain.analytics.dto.AnalyticsDtos;
import app.bringover.domain.lead.DuplicateStatus;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.lead.dto.LeadFilter;
import app.bringover.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Analytics & Reports", description = "Conversion metrics, broker SLA leaderboard, and exportable lead status reports")
public class AnalyticsController {

    private static final MediaType XLSX_MEDIA_TYPE =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final MediaType CSV_MEDIA_TYPE = MediaType.parseMediaType("text/csv;charset=UTF-8");

    private final AnalyticsService analyticsService;
    private final LeadReportExportService exportService;

    public AnalyticsController(AnalyticsService analyticsService, LeadReportExportService exportService) {
        this.analyticsService = analyticsService;
        this.exportService = exportService;
    }

    @Operation(summary = "Dashboard overview: funnel by status, source breakdown, conversion rate, avg first-contact time")
    @GetMapping("/analytics/overview")
    public AnalyticsDtos.DashboardOverview overview(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(required = false) List<LeadStatus> status,
            @RequestParam(required = false) LeadSource source,
            @RequestParam(required = false) Long assignedBrokerId,
            @RequestParam(required = false) DuplicateStatus duplicateStatus,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo
    ) {
        LeadFilter filter = new LeadFilter(status, source, assignedBrokerId, null, duplicateStatus, region, null, createdFrom, createdTo);
        return analyticsService.getOverview(actor, filter);
    }

    @Operation(summary = "Broker performance and SLA breach leaderboard (RBAC-scoped)")
    @GetMapping("/analytics/brokers")
    public List<AnalyticsDtos.BrokerPerformance> brokerLeaderboard(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(required = false) LeadSource source,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo
    ) {
        LeadFilter filter = new LeadFilter(null, source, null, null, null, region, null, createdFrom, createdTo);
        return analyticsService.getBrokerLeaderboard(actor, filter);
    }

    @Operation(summary = "Lead status report in JSON (RBAC-scoped, filterable by status/period/broker/source)")
    @GetMapping("/reports/leads")
    public List<AnalyticsDtos.LeadStatusReportRow> leadStatusReport(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(required = false) List<LeadStatus> status,
            @RequestParam(required = false) LeadSource source,
            @RequestParam(required = false) Long assignedBrokerId,
            @RequestParam(required = false) DuplicateStatus duplicateStatus,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo
    ) {
        LeadFilter filter = new LeadFilter(status, source, assignedBrokerId, null, duplicateStatus, region, null, createdFrom, createdTo);
        return analyticsService.getLeadStatusReport(actor, filter);
    }

    @Operation(summary = "Export lead status report as CSV or XLSX (format=csv|xlsx)")
    @GetMapping("/reports/leads/export")
    public ResponseEntity<byte[]> exportLeadStatusReport(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestParam(defaultValue = "xlsx") String format,
            @RequestParam(required = false) List<LeadStatus> status,
            @RequestParam(required = false) LeadSource source,
            @RequestParam(required = false) Long assignedBrokerId,
            @RequestParam(required = false) DuplicateStatus duplicateStatus,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo
    ) {
        LeadFilter filter = new LeadFilter(status, source, assignedBrokerId, null, duplicateStatus, region, null, createdFrom, createdTo);
        List<AnalyticsDtos.LeadStatusReportRow> rows = analyticsService.getLeadStatusReport(actor, filter);

        String normalizedFormat = format.trim().toLowerCase();
        byte[] content;
        MediaType contentType;
        String fileName;

        if ("csv".equals(normalizedFormat)) {
            content = exportService.exportCsv(rows);
            contentType = CSV_MEDIA_TYPE;
            fileName = "relatorio-leads-status.csv";
        } else if ("xlsx".equals(normalizedFormat)) {
            content = exportService.exportXlsx(rows);
            contentType = XLSX_MEDIA_TYPE;
            fileName = "relatorio-leads-status.xlsx";
        } else {
            throw new BusinessRuleException("Formato de exportação inválido: use 'csv' ou 'xlsx'.");
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(contentType);
        headers.setContentDisposition(ContentDisposition.attachment().filename(fileName).build());
        return ResponseEntity.ok().headers(headers).body(content);
    }
}
