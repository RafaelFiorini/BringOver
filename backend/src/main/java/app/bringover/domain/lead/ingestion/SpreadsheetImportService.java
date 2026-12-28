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
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class SpreadsheetImportService {

    private static final int PREVIEW_SAMPLE_SIZE = 5;
    private static final Set<String> NULL_PLACEHOLDERS = Set.of("null", "n/a", "#n/a", "none", "nan", "-");
    private static final List<String> PHONE_HEADER_HINTS = List.of(
            "whatsapp", "celular", "telefone", "fone", "tel", "phone", "mobile"
    );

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

        List<String> fallbackPhoneColumns = sheet.headers().stream()
                .filter(h -> !h.equals(mapping.phoneColumn()))
                .filter(this::isPhoneLikeHeader)
                .toList();

        boolean reprocessMode = mapping.isReprocessMode();
        List<Long> createdIds = new ArrayList<>();
        List<ImportReport.RowError> errors = new ArrayList<>();
        int updatedCount = 0;
        int skippedCount = 0;
        int flaggedDuplicates = 0;

        for (SpreadsheetParser.ParsedRow row : sheet.rows()) {
            try {
                Map<String, String> vals = row.values();
                String fullName = getVal(vals, mapping.fullNameColumn());
                String phone = resolveRowPhone(vals, mapping.phoneColumn(), fallbackPhoneColumns);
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

                LeadIngestionRecord record = new LeadIngestionRecord(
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
                );

                if (reprocessMode) {
                    LeadIngestionService.ReprocessOutcome outcome = ingestionService.reprocessIsolated(record, actor);
                    switch (outcome.action()) {
                        case CREATED -> {
                            createdIds.add(outcome.lead().getId());
                            if (outcome.lead().getDuplicateStatus() == DuplicateStatus.PENDING_REVIEW) {
                                flaggedDuplicates++;
                            }
                        }
                        case UPDATED -> updatedCount++;
                        case SKIPPED -> skippedCount++;
                    }
                } else {
                    Lead saved = ingestionService.ingestIsolated(record, actor);
                    createdIds.add(saved.getId());
                    if (saved.getDuplicateStatus() == DuplicateStatus.PENDING_REVIEW) {
                        flaggedDuplicates++;
                    }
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
                updatedCount,
                skippedCount,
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

    private String resolveRowPhone(Map<String, String> vals, String primaryColumn, List<String> fallbackColumns) {
        String primary = getVal(vals, primaryColumn);
        if (primary != null) {
            return primary;
        }
        for (String fallbackCol : fallbackColumns) {
            String candidate = getVal(vals, fallbackCol);
            if (candidate != null) {
                return candidate;
            }
        }
        return null;
    }

    private boolean isPhoneLikeHeader(String header) {
        String norm = Normalizer.normalize(header.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return PHONE_HEADER_HINTS.stream().anyMatch(norm::contains);
    }

    private String getVal(Map<String, String> row, String column) {
        if (column == null || column.isBlank()) return null;
        String val = row.get(column);
        if (val == null || val.isBlank()) return null;
        String trimmed = val.trim();
        if (NULL_PLACEHOLDERS.contains(trimmed.toLowerCase(Locale.ROOT))) {
            return null;
        }
        return trimmed;
    }
}
