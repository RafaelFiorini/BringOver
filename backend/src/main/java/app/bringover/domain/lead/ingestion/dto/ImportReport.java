package app.bringover.domain.lead.ingestion.dto;

import app.bringover.domain.lead.LeadSource;
import java.util.List;

public record ImportReport(
        String fileName,
        LeadSource source,
        int totalRows,
        int createdCount,
        int updatedCount,
        int skippedCount,
        int flaggedDuplicateCount,
        int errorCount,
        List<Long> createdLeadIds,
        List<RowError> errors
) {
    public record RowError(int rowNumber, String message) {
    }
}
