import { apiFetch, tokenStorage } from '../../api/client';
import type { DuplicateStatus, LeadSource, LeadStatus } from '../leads/leadsApi';

export interface DashboardOverview {
  totalLeads: number;
  unassignedLeads: number;
  pendingDuplicateReviews: number;
  wonLeads: number;
  lostLeads: number;
  conversionRatePercent: number;
  averageFirstContactMinutes: number | null;
  byStatus: Record<LeadStatus, number>;
  bySource: Record<LeadSource, number>;
}

export interface BrokerPerformance {
  brokerId: number;
  brokerName: string;
  totalAssigned: number;
  uncontactedNew: number;
  wonCount: number;
  conversionRatePercent: number;
  averageFirstContactMinutes: number | null;
  slaBreachCount: number;
  totalReassignments: number;
}

export interface LeadStatusReportRow {
  id: number;
  fullName: string;
  phoneE164: string;
  email: string | null;
  status: LeadStatus;
  source: LeadSource;
  campaignName: string | null;
  propertyInterestType: string | null;
  targetRegion: string | null;
  budgetMin: number | null;
  budgetMax: number | null;
  assignedBrokerName: string | null;
  duplicateStatus: DuplicateStatus;
  reassignmentCount: number;
  createdAt: string;
  firstContactAt: string | null;
  lastInteractionAt: string | null;
  firstContactMinutes: number | null;
}

export interface AnalyticsFilterParams {
  status?: LeadStatus | '';
  source?: LeadSource | '';
  duplicateStatus?: DuplicateStatus | '';
  region?: string;
  createdFrom?: string;
  createdTo?: string;
}

function toQueryString(params: AnalyticsFilterParams): string {
  const qs = new URLSearchParams();
  if (params.status) qs.set('status', params.status);
  if (params.source) qs.set('source', params.source);
  if (params.duplicateStatus) qs.set('duplicateStatus', params.duplicateStatus);
  if (params.region) qs.set('region', params.region);
  if (params.createdFrom) qs.set('createdFrom', params.createdFrom);
  if (params.createdTo) qs.set('createdTo', params.createdTo);
  return qs.toString();
}

export function fetchOverview(params: AnalyticsFilterParams): Promise<DashboardOverview> {
  const qs = toQueryString(params);
  return apiFetch<DashboardOverview>(`/api/analytics/overview${qs ? `?${qs}` : ''}`);
}

export function fetchBrokerLeaderboard(params: AnalyticsFilterParams): Promise<BrokerPerformance[]> {
  const qs = toQueryString(params);
  return apiFetch<BrokerPerformance[]>(`/api/analytics/brokers${qs ? `?${qs}` : ''}`);
}

export function fetchLeadStatusReport(params: AnalyticsFilterParams): Promise<LeadStatusReportRow[]> {
  const qs = toQueryString(params);
  return apiFetch<LeadStatusReportRow[]>(`/api/reports/leads${qs ? `?${qs}` : ''}`);
}

export async function downloadLeadStatusReport(
  format: 'xlsx' | 'csv',
  params: AnalyticsFilterParams
): Promise<void> {
  const qs = toQueryString(params);
  const url = `/api/reports/leads/export?format=${format}${qs ? `&${qs}` : ''}`;
  const token = tokenStorage.getAccess();

  const res = await fetch(url, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  if (!res.ok) {
    throw new Error(`Erro ao exportar relatório (HTTP ${res.status})`);
  }

  const blob = await res.blob();
  const objectUrl = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = objectUrl;
  a.download = format === 'xlsx' ? 'relatorio-leads-status.xlsx' : 'relatorio-leads-status.csv';
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(objectUrl);
}
