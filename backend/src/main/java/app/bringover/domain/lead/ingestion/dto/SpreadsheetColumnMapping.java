package app.bringover.domain.lead.ingestion.dto;

public record SpreadsheetColumnMapping(
        String fullNameColumn,
        String phoneColumn,
        String emailColumn,
        String campaignColumn,
        String propertyInterestTypeColumn,
        String targetRegionColumn,
        String budgetMinColumn,
        String budgetMaxColumn,
        String externalIdColumn,
        String defaultCampaignName,
        Boolean reprocessMode
) {
    public boolean isReprocessMode() {
        return Boolean.TRUE.equals(reprocessMode);
    }
}
