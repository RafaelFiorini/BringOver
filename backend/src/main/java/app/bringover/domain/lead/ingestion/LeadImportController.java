package app.bringover.domain.lead.ingestion;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.common.exception.ResourceNotFoundException;
import app.bringover.domain.lead.ingestion.dto.ImportReport;
import app.bringover.domain.lead.ingestion.dto.SpreadsheetColumnMapping;
import app.bringover.domain.lead.ingestion.dto.SpreadsheetPreviewResponse;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import app.bringover.security.UserPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/leads/import")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@Tag(name = "Lead Import", description = "Batch import of leads from CSV, XLS, XLSX spreadsheets and real-estate portal XML feeds")
public class LeadImportController {

    private final SpreadsheetImportService spreadsheetImportService;
    private final XmlPortalImportService xmlPortalImportService;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public LeadImportController(
            SpreadsheetImportService spreadsheetImportService,
            XmlPortalImportService xmlPortalImportService,
            UserRepository userRepository,
            ObjectMapper objectMapper
    ) {
        this.spreadsheetImportService = spreadsheetImportService;
        this.xmlPortalImportService = xmlPortalImportService;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    @Operation(summary = "Preview CSV/XLS/XLSX headers, sample rows, and suggested column mapping")
    @PostMapping(value = "/spreadsheet/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SpreadsheetPreviewResponse previewSpreadsheet(@RequestPart("file") MultipartFile file) {
        return spreadsheetImportService.preview(file);
    }

    @Operation(summary = "Import leads from CSV, XLS, or XLSX using user-defined column mapping (or auto-detection)")
    @PostMapping(value = "/spreadsheet", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportReport importSpreadsheet(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "mapping", required = false) String mappingJson
    ) {
        SpreadsheetColumnMapping mapping = parseMapping(mappingJson);
        User user = findUserOrThrow(actor.getId());
        return spreadsheetImportService.importFile(file, mapping, user);
    }

    @Operation(summary = "Import leads from a real-estate portal XML feed (ZAP/VivaReal/OLX)")
    @PostMapping(value = "/xml", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportReport importXml(
            @AuthenticationPrincipal UserPrincipal actor,
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "defaultCampaignName", required = false) String defaultCampaignName
    ) {
        User user = findUserOrThrow(actor.getId());
        return xmlPortalImportService.importXml(file, defaultCampaignName, user);
    }

    private SpreadsheetColumnMapping parseMapping(String mappingJson) {
        if (mappingJson == null || mappingJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(mappingJson, SpreadsheetColumnMapping.class);
        } catch (Exception ex) {
            throw new BusinessRuleException("JSON de mapeamento de colunas inválido: " + ex.getMessage());
        }
    }

    private User findUserOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }
}
