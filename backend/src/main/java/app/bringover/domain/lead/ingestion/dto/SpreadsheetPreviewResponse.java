package app.bringover.domain.lead.ingestion.dto;

import java.util.List;
import java.util.Map;

public record SpreadsheetPreviewResponse(
        String fileName,
        String fileType,
        int totalDataRows,
        List<String> headers,
        List<Map<String, String>> sampleRows,
        SpreadsheetColumnMapping suggestedMapping
) {
}
