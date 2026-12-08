import { apiFetch } from '../../api/client';
import type { PageResponse } from '../leads/leadsApi';

export type RuleCategory = 'ROUTING' | 'SLA_REASSIGNMENT' | 'INACTIVITY_FOLLOWUP';
export type RoutingStrategy = 'ROUND_ROBIN' | 'WEIGHTED' | 'TERRITORY' | 'MANUAL_QUEUE';
export type AutomationJobType = 'SLA_CHECK' | 'WHATSAPP_DISPATCH';
export type AutomationJobStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';

export interface BusinessRule {
  id: number;
  name: string;
  ruleCategory: RuleCategory;
  priority: number;
  active: boolean;
  conditionsJson: Record<string, unknown>;
  actionsJson: Record<string, unknown>;
  createdById: number | null;
  createdByName: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateRulePayload {
  name: string;
  ruleCategory: RuleCategory;
  priority: number;
  active?: boolean;
  conditionsJson: Record<string, unknown>;
  actionsJson: Record<string, unknown>;
}

export interface AutomationJob {
  id: number;
  leadId: number;
  leadName: string;
  ruleId: number;
  ruleName: string;
  jobType: AutomationJobType;
  stepNumber: number;
  templateName: string | null;
  payloadJson: Record<string, unknown> | null;
  scheduledFor: string;
  executedAt: string | null;
  status: AutomationJobStatus;
  externalMessageId: string | null;
  errorMessage: string | null;
  retryCount: number;
  createdAt: string;
}

export function fetchRules(category?: RuleCategory): Promise<BusinessRule[]> {
  const qs = category ? `?category=${category}` : '';
  return apiFetch<BusinessRule[]>(`/api/rules${qs}`);
}

export function createRule(payload: CreateRulePayload): Promise<BusinessRule> {
  return apiFetch<BusinessRule>('/api/rules', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function toggleRuleActive(id: number, active: boolean): Promise<BusinessRule> {
  return apiFetch<BusinessRule>(`/api/rules/${id}/active`, {
    method: 'PATCH',
    body: JSON.stringify({ active }),
  });
}

export function deleteRule(id: number): Promise<void> {
  return apiFetch<void>(`/api/rules/${id}`, { method: 'DELETE' });
}

export function fetchAutomationJobs(status?: AutomationJobStatus | ''): Promise<PageResponse<AutomationJob>> {
  const qs = status ? `?status=${status}&size=50` : '?size=50';
  return apiFetch<PageResponse<AutomationJob>>(`/api/automations/jobs${qs}`);
}

export function cancelAutomationJob(id: number): Promise<AutomationJob> {
  return apiFetch<AutomationJob>(`/api/automations/jobs/${id}/cancel`, { method: 'POST' });
}

export function runManualAutomation(kind: 'sla' | 'inactivity' | 'whatsapp'): Promise<Record<string, number>> {
  return apiFetch<Record<string, number>>(`/api/automations/run/${kind}`, { method: 'POST' });
}
