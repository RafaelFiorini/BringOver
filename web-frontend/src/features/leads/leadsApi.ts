import { apiFetch } from '../../api/client';
import type { UserResponse } from '../../api/types';

export type LeadStatus =
  | 'NEW'
  | 'CONTACTED'
  | 'QUALIFIED'
  | 'VISIT_SCHEDULED'
  | 'NEGOTIATION'
  | 'WON'
  | 'LOST'
  | 'DORMANT';

export type LeadSource =
  | 'WEB_FORM'
  | 'CSV_IMPORT'
  | 'XML_FEED'
  | 'META_ADS'
  | 'GOOGLE_ADS'
  | 'PORTAL'
  | 'MANUAL';

export type DuplicateStatus = 'NONE' | 'PENDING_REVIEW' | 'REVIEWED';
export type DuplicateResolution = 'PENDING' | 'SAME_HOUSEHOLD' | 'SAME_PERSON' | 'DIFFERENT_PERSON';
export type MatchField = 'PHONE' | 'EMAIL';

export interface UserRef {
  id: number;
  fullName: string;
}

export interface LeadSummary {
  id: number;
  fullName: string;
  phoneE164: string;
  email: string | null;
  source: LeadSource;
  status: LeadStatus;
  campaignName: string | null;
  propertyInterestType: string | null;
  targetRegion: string | null;
  budgetMin: number | null;
  budgetMax: number | null;
  assignedBroker: UserRef | null;
  assignedAt: string | null;
  firstContactAt: string | null;
  lastInteractionAt: string | null;
  slaDeadlineAt: string | null;
  duplicateStatus: DuplicateStatus;
  createdAt: string;
}

export interface DuplicateMatchView {
  matchId: number;
  matchField: MatchField;
  relatedLeadId: number;
  relatedLeadName: string;
  relatedLeadStatus: LeadStatus;
  relatedLeadBroker: UserRef | null;
  relatedLeadCreatedAt: string;
  relatedLeadIsOlder: boolean;
  resolution: DuplicateResolution;
  resolutionNote: string | null;
  resolvedBy: UserRef | null;
  resolvedAt: string | null;
}

export interface DuplicateAlert {
  pendingReview: boolean;
  message: string | null;
  matches: DuplicateMatchView[];
}

export interface LeadDetail {
  lead: LeadSummary;
  duplicateAlert: DuplicateAlert;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface LeadQueryParams {
  q?: string;
  status?: LeadStatus | '';
  source?: LeadSource | '';
  duplicateStatus?: DuplicateStatus | '';
  unassigned?: boolean;
  region?: string;
  page?: number;
  size?: number;
}

export interface CreateLeadPayload {
  fullName: string;
  phone: string;
  email?: string;
  campaignName?: string;
  propertyInterestType?: string;
  targetRegion?: string;
  budgetMin?: number;
  budgetMax?: number;
}

export interface UpdateLeadPayload {
  fullName?: string;
  phone?: string;
  email?: string;
  campaignName?: string;
  propertyInterestType?: string;
  targetRegion?: string;
  budgetMin?: number;
  budgetMax?: number;
}

export type InteractionType =
  | 'CREATED'
  | 'ASSIGNED'
  | 'REASSIGNED'
  | 'STATUS_CHANGE'
  | 'CALL'
  | 'WHATSAPP_OUT'
  | 'WHATSAPP_IN'
  | 'NOTE'
  | 'SLA_BREACH'
  | 'DUPLICATE_FLAGGED'
  | 'DUPLICATE_RESOLVED'
  | 'UPDATED';

export type ManualInteractionType = 'CALL' | 'WHATSAPP_OUT' | 'NOTE';

export interface LeadInteraction {
  id: number;
  type: InteractionType;
  description: string;
  metadata: Record<string, unknown> | null;
  actor: UserRef | null;
  createdAt: string;
}

export const LEAD_STATUS_ORDER: LeadStatus[] = [
  'NEW',
  'CONTACTED',
  'QUALIFIED',
  'VISIT_SCHEDULED',
  'NEGOTIATION',
  'WON',
  'LOST',
  'DORMANT',
];

export const LEAD_STATUS_META: Record<
  LeadStatus,
  { label: string; badge: string; columnBorder: string }
> = {
  NEW: { label: 'Novo', badge: 'bg-sky-50 text-sky-700 border-sky-200', columnBorder: 'border-t-sky-500' },
  CONTACTED: { label: 'Contatado', badge: 'bg-indigo-50 text-indigo-700 border-indigo-200', columnBorder: 'border-t-indigo-500' },
  QUALIFIED: { label: 'Qualificado', badge: 'bg-violet-50 text-violet-700 border-violet-200', columnBorder: 'border-t-violet-500' },
  VISIT_SCHEDULED: { label: 'Visita Agendada', badge: 'bg-amber-50 text-amber-700 border-amber-200', columnBorder: 'border-t-amber-500' },
  NEGOTIATION: { label: 'Negociação', badge: 'bg-orange-50 text-orange-700 border-orange-200', columnBorder: 'border-t-orange-500' },
  WON: { label: 'Ganho', badge: 'bg-emerald-50 text-emerald-700 border-emerald-200', columnBorder: 'border-t-emerald-500' },
  LOST: { label: 'Perdido', badge: 'bg-rose-50 text-rose-700 border-rose-200', columnBorder: 'border-t-rose-500' },
  DORMANT: { label: 'Inativo', badge: 'bg-slate-100 text-slate-600 border-slate-200', columnBorder: 'border-t-slate-400' },
};

export const LEAD_SOURCE_LABELS: Record<LeadSource, string> = {
  MANUAL: 'Manual',
  WEB_FORM: 'Formulário Web',
  CSV_IMPORT: 'Planilha',
  XML_FEED: 'Portal XML',
  META_ADS: 'Meta Ads',
  GOOGLE_ADS: 'Google Ads',
  PORTAL: 'Portal',
};

export function fetchLeads(params: LeadQueryParams): Promise<PageResponse<LeadSummary>> {
  const qs = new URLSearchParams();
  if (params.q) qs.set('q', params.q);
  if (params.status) qs.set('status', params.status);
  if (params.source) qs.set('source', params.source);
  if (params.duplicateStatus) qs.set('duplicateStatus', params.duplicateStatus);
  if (params.unassigned) qs.set('unassigned', 'true');
  if (params.region) qs.set('region', params.region);
  qs.set('page', String(params.page ?? 0));
  qs.set('size', String(params.size ?? 50));
  return apiFetch<PageResponse<LeadSummary>>(`/api/leads?${qs.toString()}`);
}

export function createLead(payload: CreateLeadPayload): Promise<LeadDetail> {
  return apiFetch<LeadDetail>('/api/leads', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function changeLeadStatus(id: number, status: LeadStatus, reason?: string): Promise<LeadDetail> {
  return apiFetch<LeadDetail>(`/api/leads/${id}/status`, {
    method: 'PATCH',
    body: JSON.stringify({ status, reason }),
  });
}

export function fetchLeadDetail(id: number): Promise<LeadDetail> {
  return apiFetch<LeadDetail>(`/api/leads/${id}`);
}

export function updateLead(id: number, payload: UpdateLeadPayload): Promise<LeadDetail> {
  return apiFetch<LeadDetail>(`/api/leads/${id}`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });
}

export function fetchLeadInteractions(id: number): Promise<PageResponse<LeadInteraction>> {
  return apiFetch<PageResponse<LeadInteraction>>(`/api/leads/${id}/interactions?size=50`);
}

export function logLeadInteraction(
  id: number,
  type: ManualInteractionType,
  description: string
): Promise<LeadInteraction> {
  return apiFetch<LeadInteraction>(`/api/leads/${id}/interactions`, {
    method: 'POST',
    body: JSON.stringify({ type, description }),
  });
}

export function resolveLeadDuplicate(
  leadId: number,
  matchId: number,
  resolution: Exclude<DuplicateResolution, 'PENDING'>,
  note?: string
): Promise<LeadDetail> {
  return apiFetch<LeadDetail>(`/api/leads/${leadId}/duplicates/${matchId}`, {
    method: 'PATCH',
    body: JSON.stringify({ resolution, note: note || undefined }),
  });
}

export function assignLead(leadId: number, brokerId: number, reason?: string): Promise<LeadDetail> {
  return apiFetch<LeadDetail>(`/api/leads/${leadId}/assign`, {
    method: 'PATCH',
    body: JSON.stringify({ brokerId, reason: reason || undefined }),
  });
}

export function routeLead(leadId: number): Promise<LeadDetail> {
  return apiFetch<LeadDetail>(`/api/leads/${leadId}/route`, {
    method: 'POST',
  });
}

export function fetchAssignableUsers(): Promise<UserResponse[]> {
  return apiFetch<UserResponse[]>('/api/users?active=true');
}

export function formatCurrency(value: number | null): string | null {
  if (value == null) return null;
  return new Intl.NumberFormat('pt-BR', {
    style: 'currency',
    currency: 'BRL',
    maximumFractionDigits: 0,
  }).format(value);
}

export function getSlaInfo(lead: LeadSummary): {
  state: 'none' | 'done' | 'ok' | 'warning' | 'breached';
  label: string;
} {
  if (lead.firstContactAt) {
    return { state: 'done', label: '1º contato feito' };
  }
  if (!lead.slaDeadlineAt || lead.status !== 'NEW') {
    return { state: 'none', label: '' };
  }
  const diffMin = Math.round((new Date(lead.slaDeadlineAt).getTime() - Date.now()) / 60000);
  if (diffMin <= 0) {
    const overdue = Math.abs(diffMin);
    return { state: 'breached', label: overdue < 60 ? `SLA vencido há ${overdue}m` : `SLA vencido há ${Math.floor(overdue / 60)}h` };
  }
  if (diffMin <= 15) {
    return { state: 'warning', label: `SLA: ${diffMin}m restantes` };
  }
  return { state: 'ok', label: diffMin < 60 ? `SLA: ${diffMin}m` : `SLA: ${Math.floor(diffMin / 60)}h ${diffMin % 60}m` };
}
