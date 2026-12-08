package app.bringover.domain.lead.ingestion;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.domain.lead.DuplicateStatus;
import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.ingestion.dto.ImportReport;
import app.bringover.domain.lead.ingestion.dto.SpreadsheetColumnMapping;
import app.bringover.domain.lead.ingestion.dto.SpreadsheetPreviewResponse;
import app.bringover.domain.user.User;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class SpreadsheetImportService {

    private static final int PREVIEW_SAMPLE_SIZE = 5;

    private final SpreadsheetParser parser;
    private final LeadIngestionService ingestionService;

    public SpreadsheetImportService(SpreadsheetParser parser, LeadIngestionService ingestionService) {
        this.parser = parser;
        this.ingestionService = ingestionService;
    }

    public SpreadsheetPreviewResponse preview(MultipartFile file) {
        SpreadsheetParser.ParsedSheet sheet = parser.parse(file);
        List<Map<String, String>> sampleRows = sheet.rows().stream()
                .limit(PREVIEW_SAMPLE_SIZE)
                .map(SpreadsheetParser.ParsedRow::values)
                .toList();

        return new SpreadsheetPreviewResponse(
                file.getOriginalFilename(),
                sheet.fileType(),
                sheet.rows().size(),
                sheet.headers(),
                sampleRows,
                parser.suggestMapping(sheet.headers())
        );
    }

    public ImportReport importFile(MultipartFile file, SpreadsheetColumnMapping requestedMapping, User actor) {
        SpreadsheetParser.ParsedSheet sheet = parser.parse(file);
        SpreadsheetColumnMapping mapping = resolveMapping(sheet.headers(), requestedMapping);

        validateRequiredColumn(sheet.headers(), mapping.fullNameColumn(), "fullNameColumn");
        validateRequiredColumn(sheet.headers(), mapping.phoneColumn(), "phoneColumn");

        List<Long> createdIds = new ArrayList<>();
        List<ImportReport.RowError> errors = new ArrayList<>();
        int flaggedDuplicates = 0;

        for (SpreadsheetParser.ParsedRow row : sheet.rows()) {
            try {
                Map<String, String> vals = row.values();
                String fullName = getVal(vals, mapping.fullNameColumn());
                String phone = getVal(vals, mapping.phoneColumn());
                String email = getVal(vals, mapping.emailColumn());
                String campaign = getVal(vals, mapping.campaignColumn());
                if (campaign == null || campaign.isBlank()) {
                    campaign = mapping.defaultCampaignName();
                }
                String propertyType = getVal(vals, mapping.propertyInterestTypeColumn());
                String region = getVal(vals, mapping.targetRegionColumn());
                BigDecimal budgetMin = parser.parseMoney(getVal(vals, mapping.budgetMinColumn()));
                BigDecimal budgetMax = parser.parseMoney(getVal(vals, mapping.budgetMaxColumn()));
                String externalId = getVal(vals, mapping.externalIdColumn());

                Map<String, Object> rawPayload = new LinkedHashMap<>(vals);
                rawPayload.put("_fileName", file.getOriginalFilename());
                rawPayload.put("_fileType", sheet.fileType());
                rawPayload.put("_rowNumber", row.rowNumber());

                Lead saved = ingestionService.ingestIsolated(
                        new LeadIngestionRecord(
                                fullName,
                                phone,
                                email,
                                LeadSource.CSV_IMPORT,
                                externalId,
                                campaign,
                                propertyType,
                                region,
                                budgetMin,
                                budgetMax,
                                rawPayload
                        ),
                        actor
                );
                createdIds.add(saved.getId());
                if (saved.getDuplicateStatus() == DuplicateStatus.PENDING_REVIEW) {
                    flaggedDuplicates++;
                }
            } catch (Exception ex) {
                errors.add(new ImportReport.RowError(row.rowNumber(), ex.getMessage()));
            }
        }

        return new ImportReport(
                file.getOriginalFilename(),
                LeadSource.CSV_IMPORT,
                sheet.rows().size(),
                createdIds.size(),
                flaggedDuplicates,
                errors.size(),
                createdIds,
                errors
        );
    }

    private SpreadsheetColumnMapping resolveMapping(List<String> headers, SpreadsheetColumnMapping requested) {
        if (requested == null) {
            return parser.suggestMapping(headers);
        }
        return requested;
    }

    private void validateRequiredColumn(List<String> headers, String column, String fieldName) {
        if (column == null || column.isBlank()) {
            throw new BusinessRuleException("Mapeamento obrigatório ausente: informe " + fieldName + ".");
        }
        if (!headers.contains(column)) {
            throw new BusinessRuleException("Coluna '" + column + "' (" + fieldName + ") não encontrada na planilha.");
        }
    }

    private String getVal(Map<String, String> row, String column) {
        if (column == null || column.isBlank()) return null;
        String val = row.get(column);
        return (val == null || val.isBlank()) ? null : val.trim();
    }
}
