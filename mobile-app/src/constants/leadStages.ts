import { LeadSource, LeadStatus } from '../types/api';

export interface StageConfig {
  key: LeadStatus;
  label: string;
  shortLabel: string;
  color: string;
  bg: string;
}

export const KANBAN_STAGES: StageConfig[] = [
  { key: 'NEW', label: 'Novos', shortLabel: 'Novos', color: '#2563EB', bg: '#EFF6FF' },
  { key: 'CONTACTED', label: 'Em Contato', shortLabel: 'Contato', color: '#0284C7', bg: '#E0F2FE' },
  { key: 'QUALIFIED', label: 'Qualificado', shortLabel: 'Qualif.', color: '#7C3AED', bg: '#F3E8FF' },
  { key: 'VISIT_SCHEDULED', label: 'Visita Agendada', shortLabel: 'Visita', color: '#D97706', bg: '#FEF3C7' },
  { key: 'NEGOTIATION', label: 'Negociação', shortLabel: 'Negoc.', color: '#EA580C', bg: '#FFEDD5' },
  { key: 'WON', label: 'Ganho', shortLabel: 'Ganho', color: '#16A34A', bg: '#DCFCE7' },
];

export const ALL_STAGES: StageConfig[] = [
  ...KANBAN_STAGES,
  { key: 'LOST', label: 'Perdido', shortLabel: 'Perdido', color: '#DC2626', bg: '#FEE2E2' },
  { key: 'DORMANT', label: 'Inativo', shortLabel: 'Inativo', color: '#64748B', bg: '#F1F5F9' },
];

export function getStageConfig(status: LeadStatus): StageConfig {
  return ALL_STAGES.find((s) => s.key === status) ?? ALL_STAGES[0];
}

export const SOURCE_LABELS: Record<LeadSource, string> = {
  WEB_FORM: 'Site',
  CSV_IMPORT: 'Planilha',
  XML_FEED: 'Portal XML',
  META_ADS: 'Meta Ads',
  GOOGLE_ADS: 'Google Ads',
  PORTAL: 'Portal',
  MANUAL: 'Manual',
};

export function formatRelativeTime(isoDate: string): string {
  const diffMs = Date.now() - new Date(isoDate).getTime();
  const mins = Math.max(0, Math.floor(diffMs / 60_000));
  if (mins < 1) return 'agora';
  if (mins < 60) return `há ${mins}m`;
  const hours = Math.floor(mins / 60);
  if (hours < 24) return `há ${hours}h`;
  const days = Math.floor(hours / 24);
  return `há ${days}d`;
}
