import { apiFetch } from '../../api/client';
import type { LeadSource } from '../leads/leadsApi';

export interface SpreadsheetColumnMapping {
  fullNameColumn: string | null;
  phoneColumn: string | null;
  emailColumn: string | null;
  campaignColumn: string | null;
  propertyInterestTypeColumn: string | null;
  targetRegionColumn: string | null;
  budgetMinColumn: string | null;
  budgetMaxColumn: string | null;
  externalIdColumn: string | null;
  defaultCampaignName: string | null;
  reprocessMode?: boolean;
}

export interface SpreadsheetPreviewResponse {
  fileName: string;
  fileType: string;
  totalDataRows: number;
  headers: string[];
  sampleRows: Record<string, string>[];
  suggestedMapping: SpreadsheetColumnMapping;
}

export interface ImportRowError {
  rowNumber: number;
  message: string;
}

export interface ImportReport {
  fileName: string;
  source: LeadSource;
  totalRows: number;
  createdCount: number;
  updatedCount: number;
  skippedCount: number;
  flaggedDuplicateCount: number;
  errorCount: number;
  createdLeadIds: number[];
  errors: ImportRowError[];
}

export function previewSpreadsheet(file: File): Promise<SpreadsheetPreviewResponse> {
  const formData = new FormData();
  formData.append('file', file);
  return apiFetch<SpreadsheetPreviewResponse>('/api/leads/import/spreadsheet/preview', {
    method: 'POST',
    body: formData,
  });
}

export function importSpreadsheet(
  file: File,
  mapping: SpreadsheetColumnMapping
): Promise<ImportReport> {
  const formData = new FormData();
  formData.append('file', file);
  formData.append('mapping', JSON.stringify(mapping));
  return apiFetch<ImportReport>('/api/leads/import/spreadsheet', {
    method: 'POST',
    body: formData,
  });
}

export function importXmlFeed(file: File, defaultCampaignName?: string): Promise<ImportReport> {
  const formData = new FormData();
  formData.append('file', file);
  if (defaultCampaignName && defaultCampaignName.trim()) {
    formData.append('defaultCampaignName', defaultCampaignName.trim());
  }
  return apiFetch<ImportReport>('/api/leads/import/xml', {
    method: 'POST',
    body: formData,
  });
}
