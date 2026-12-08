import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  Edit3,
  GitBranch,
  MessageCircle,
  Phone,
  Send,
  StickyNote,
  UserCheck,
} from 'lucide-react';
import { ApiError } from '../../api/client';
import { useAuth } from '../auth/AuthContext';
import { DuplicateAlertBanner } from './DuplicateAlertBanner';
import {
  assignLead,
  changeLeadStatus,
  fetchAssignableUsers,
  fetchLeadDetail,
  fetchLeadInteractions,
  formatCurrency,
  getSlaInfo,
  LEAD_SOURCE_LABELS,
  LEAD_STATUS_META,
  LEAD_STATUS_ORDER,
  logLeadInteraction,
  resolveLeadDuplicate,
  routeLead,
  updateLead,
  type InteractionType,
  type LeadStatus,
  type ManualInteractionType,
} from './leadsApi';

const INTERACTION_META: Record<InteractionType, { label: string; color: string }> = {
  CREATED: { label: 'Criado', color: 'bg-slate-100 text-slate-700' },
  ASSIGNED: { label: 'Atribuído', color: 'bg-sky-100 text-sky-700' },
  REASSIGNED: { label: 'Reatribuído', color: 'bg-indigo-100 text-indigo-700' },
  STATUS_CHANGE: { label: 'Mudança de Estágio', color: 'bg-violet-100 text-violet-700' },
  CALL: { label: 'Ligação', color: 'bg-emerald-100 text-emerald-700' },
  WHATSAPP_OUT: { label: 'WhatsApp Enviado', color: 'bg-green-100 text-green-700' },
  WHATSAPP_IN: { label: 'WhatsApp Recebido', color: 'bg-teal-100 text-teal-800' },
  NOTE: { label: 'Nota', color: 'bg-amber-100 text-amber-800' },
  SLA_BREACH: { label: 'SLA Estourado', color: 'bg-rose-100 text-rose-700' },
  DUPLICATE_FLAGGED: { label: 'Duplicidade Detectada', color: 'bg-amber-100 text-amber-800' },
  DUPLICATE_RESOLVED: { label: 'Duplicidade Revisada', color: 'bg-emerald-100 text-emerald-700' },
  UPDATED: { label: 'Atualizado', color: 'bg-slate-100 text-slate-600' },
};

export function LeadDetailPage() {
  const { id } = useParams();
  const leadId = Number(id);
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const isSupervisor = user?.role === 'ADMIN' || user?.role === 'MANAGER';

  const [interactionType, setInteractionType] = useState<ManualInteractionType>('CALL');
  const [interactionText, setInteractionText] = useState('');
  const [selectedBrokerId, setSelectedBrokerId] = useState('');
  const [reassignReason, setReassignReason] = useState('');
  const [editing, setEditing] = useState(false);
  const [editForm, setEditForm] = useState({
    fullName: '',
    phone: '',
    email: '',
    targetRegion: '',
    propertyInterestType: '',
    campaignName: '',
    budgetMin: '',
    budgetMax: '',
  });
  const [actionError, setActionError] = useState<string | null>(null);

  const detailQuery = useQuery({
    queryKey: ['lead', leadId],
    queryFn: () => fetchLeadDetail(leadId),
    enabled: Number.isFinite(leadId),
  });

  const interactionsQuery = useQuery({
    queryKey: ['lead-interactions', leadId],
    queryFn: () => fetchLeadInteractions(leadId),
    enabled: Number.isFinite(leadId),
  });

  const usersQuery = useQuery({
    queryKey: ['assignable-users'],
    queryFn: fetchAssignableUsers,
    enabled: isSupervisor,
  });

  function refreshAll() {
    void queryClient.invalidateQueries({ queryKey: ['lead', leadId] });
    void queryClient.invalidateQueries({ queryKey: ['lead-interactions', leadId] });
    void queryClient.invalidateQueries({ queryKey: ['leads'] });
  }

  function handleError(err: unknown) {
    setActionError(err instanceof ApiError ? err.message : 'Ocorreu um erro ao executar a ação.');
  }

  const statusMutation = useMutation({
    mutationFn: (status: LeadStatus) => changeLeadStatus(leadId, status),
    onSuccess: () => {
      setActionError(null);
      refreshAll();
    },
    onError: handleError,
  });

  const interactionMutation = useMutation({
    mutationFn: () => logLeadInteraction(leadId, interactionType, interactionText.trim()),
    onSuccess: () => {
      setActionError(null);
      setInteractionText('');
      refreshAll();
    },
    onError: handleError,
  });

  const duplicateMutation = useMutation({
    mutationFn: ({
      matchId,
      resolution,
      note,
    }: {
      matchId: number;
      resolution: 'SAME_HOUSEHOLD' | 'SAME_PERSON' | 'DIFFERENT_PERSON';
      note?: string;
    }) => resolveLeadDuplicate(leadId, matchId, resolution, note),
    onSuccess: () => {
      setActionError(null);
      refreshAll();
    },
    onError: handleError,
  });

  const assignMutation = useMutation({
    mutationFn: () => assignLead(leadId, Number(selectedBrokerId), reassignReason),
    onSuccess: () => {
      setActionError(null);
      setReassignReason('');
      refreshAll();
    },
    onError: handleError,
  });

  const routeMutation = useMutation({
    mutationFn: () => routeLead(leadId),
    onSuccess: () => {
      setActionError(null);
      refreshAll();
    },
    onError: handleError,
  });

  const updateMutation = useMutation({
    mutationFn: () =>
      updateLead(leadId, {
        fullName: editForm.fullName.trim() || undefined,
        phone: editForm.phone.trim() || undefined,
        email: editForm.email.trim() || undefined,
        targetRegion: editForm.targetRegion.trim() || undefined,
        propertyInterestType: editForm.propertyInterestType.trim() || undefined,
        campaignName: editForm.campaignName.trim() || undefined,
        budgetMin: editForm.budgetMin ? Number(editForm.budgetMin) : undefined,
        budgetMax: editForm.budgetMax ? Number(editForm.budgetMax) : undefined,
      }),
    onSuccess: () => {
      setActionError(null);
      setEditing(false);
      refreshAll();
    },
    onError: handleError,
  });

  if (detailQuery.isLoading) {
    return (
      <div className="bg-white rounded-xl border border-slate-200 p-12 text-center text-slate-400 text-sm">
        Carregando detalhes do lead...
      </div>
    );
  }

  if (detailQuery.error || !detailQuery.data) {
    return (
      <div className="max-w-xl bg-white rounded-xl border border-slate-200 p-6 space-y-3">
        <p className="text-sm text-rose-700 font-medium">
          Não foi possível carregar este lead (verifique se você tem permissão).
        </p>
        <Link to="/leads" className="inline-flex items-center gap-1.5 text-sm text-brand-600 hover:underline">
          <ArrowLeft className="h-4 w-4" /> Voltar para Leads
        </Link>
      </div>
    );
  }

  const { lead, duplicateAlert } = detailQuery.data;
  const sla = getSlaInfo(lead);
  const statusMeta = LEAD_STATUS_META[lead.status];
  const digitsOnly = lead.phoneE164.replace(/\D/g, '');

  function startEditing() {
    setEditForm({
      fullName: lead.fullName,
      phone: lead.phoneE164,
      email: lead.email ?? '',
      targetRegion: lead.targetRegion ?? '',
      propertyInterestType: lead.propertyInterestType ?? '',
      campaignName: lead.campaignName ?? '',
      budgetMin: lead.budgetMin != null ? String(lead.budgetMin) : '',
      budgetMax: lead.budgetMax != null ? String(lead.budgetMax) : '',
    });
    setEditing(true);
  }

  function handleLogSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (!interactionText.trim()) return;
    interactionMutation.mutate();
  }

  const assignableBrokers = (usersQuery.data ?? []).filter((u) => u.role !== 'ADMIN');

  return (
    <div className="space-y-5 max-w-6xl">
      {/* Header */}
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="space-y-1">
          <Link
            to="/leads"
            className="inline-flex items-center gap-1 text-xs font-medium text-slate-500 hover:text-slate-800"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Voltar ao pipeline
          </Link>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-bold text-slate-900">{lead.fullName}</h1>
            <span className="text-xs font-mono text-slate-400">#{lead.id}</span>
            {sla.state !== 'none' && (
              <span
                className={`inline-flex items-center gap-1 text-xs font-semibold px-2.5 py-0.5 rounded-full border ${
                  sla.state === 'done'
                    ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                    : sla.state === 'breached'
                    ? 'bg-rose-50 text-rose-700 border-rose-200'
                    : sla.state === 'warning'
                    ? 'bg-amber-50 text-amber-700 border-amber-200'
                    : 'bg-sky-50 text-sky-700 border-sky-200'
                }`}
              >
                {sla.state === 'done' ? <CheckCircle2 className="h-3.5 w-3.5" /> : <Clock className="h-3.5 w-3.5" />}
                {sla.label}
              </span>
            )}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <a
            href={`https://wa.me/${digitsOnly}`}
            target="_blank"
            rel="noreferrer"
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold"
          >
            <MessageCircle className="h-4 w-4" />
            WhatsApp
          </a>
          <a
            href={`tel:${lead.phoneE164}`}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg border border-slate-300 bg-white hover:bg-slate-50 text-slate-700 text-xs font-semibold"
          >
            <Phone className="h-4 w-4" />
            Ligar
          </a>
          <select
            value={lead.status}
            disabled={statusMutation.isPending}
            onChange={(e) => statusMutation.mutate(e.target.value as LeadStatus)}
            className={`text-xs font-semibold px-3 py-2 rounded-lg border cursor-pointer focus:outline-none ${statusMeta.badge}`}
          >
            {LEAD_STATUS_ORDER.map((s) => (
              <option key={s} value={s}>
                {LEAD_STATUS_META[s].label}
              </option>
            ))}
          </select>
        </div>
      </div>

      {actionError && (
        <div className="rounded-lg bg-rose-50 border border-rose-200 px-4 py-2.5 text-sm text-rose-700 flex items-center gap-2">
          <AlertTriangle className="h-4 w-4 shrink-0" />
          <span>{actionError}</span>
        </div>
      )}

      {/* Duplicate Alert Banner */}
      <DuplicateAlertBanner
        alert={duplicateAlert}
        resolving={duplicateMutation.isPending}
        onResolve={(matchId, resolution, note) =>
          duplicateMutation.mutate({ matchId, resolution, note })
        }
      />

      {/* Main 2-column grid */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
        {/* Left: Lead info & Assignment */}
        <div className="space-y-5">
          <div className="bg-white rounded-xl border border-slate-200 p-5 shadow-sm space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-bold text-slate-900">Dados do Lead</h2>
              {!editing && (
                <button
                  onClick={startEditing}
                  className="inline-flex items-center gap-1 text-xs font-medium text-brand-600 hover:text-brand-700"
                >
                  <Edit3 className="h-3.5 w-3.5" />
                  Editar
                </button>
              )}
            </div>

            {editing ? (
              <div className="space-y-3 text-sm">
                <div>
                  <label className="block text-xs text-slate-500 mb-1">Nome</label>
                  <input
                    value={editForm.fullName}
                    onChange={(e) => setEditForm({ ...editForm, fullName: e.target.value })}
                    className="w-full px-2.5 py-1.5 rounded-lg border border-slate-300"
                  />
                </div>
                <div>
                  <label className="block text-xs text-slate-500 mb-1">Telefone</label>
                  <input
                    value={editForm.phone}
                    onChange={(e) => setEditForm({ ...editForm, phone: e.target.value })}
                    className="w-full px-2.5 py-1.5 rounded-lg border border-slate-300"
                  />
                </div>
                <div>
                  <label className="block text-xs text-slate-500 mb-1">E-mail</label>
                  <input
                    value={editForm.email}
                    onChange={(e) => setEditForm({ ...editForm, email: e.target.value })}
                    className="w-full px-2.5 py-1.5 rounded-lg border border-slate-300"
                  />
                </div>
                <div>
                  <label className="block text-xs text-slate-500 mb-1">Região</label>
                  <input
                    value={editForm.targetRegion}
                    onChange={(e) => setEditForm({ ...editForm, targetRegion: e.target.value })}
                    className="w-full px-2.5 py-1.5 rounded-lg border border-slate-300"
                  />
                </div>
                <div>
                  <label className="block text-xs text-slate-500 mb-1">Tipo de Imóvel</label>
                  <input
                    value={editForm.propertyInterestType}
                    onChange={(e) => setEditForm({ ...editForm, propertyInterestType: e.target.value })}
                    className="w-full px-2.5 py-1.5 rounded-lg border border-slate-300"
                  />
                </div>
                <div className="grid grid-cols-2 gap-2">
                  <div>
                    <label className="block text-xs text-slate-500 mb-1">Orç. Mín</label>
                    <input
                      type="number"
                      value={editForm.budgetMin}
                      onChange={(e) => setEditForm({ ...editForm, budgetMin: e.target.value })}
                      className="w-full px-2.5 py-1.5 rounded-lg border border-slate-300"
                    />
                  </div>
                  <div>
                    <label className="block text-xs text-slate-500 mb-1">Orç. Máx</label>
                    <input
                      type="number"
                      value={editForm.budgetMax}
                      onChange={(e) => setEditForm({ ...editForm, budgetMax: e.target.value })}
                      className="w-full px-2.5 py-1.5 rounded-lg border border-slate-300"
                    />
                  </div>
                </div>
                <div className="flex justify-end gap-2 pt-2">
                  <button
                    onClick={() => setEditing(false)}
                    className="px-3 py-1.5 rounded-lg border border-slate-300 text-xs font-medium"
                  >
                    Cancelar
                  </button>
                  <button
                    disabled={updateMutation.isPending}
                    onClick={() => updateMutation.mutate()}
                    className="px-3 py-1.5 rounded-lg bg-brand-600 text-white text-xs font-semibold"
                  >
                    Salvar
                  </button>
                </div>
              </div>
            ) : (
              <dl className="space-y-2.5 text-sm">
                <div>
                  <dt className="text-xs text-slate-400">Telefone</dt>
                  <dd className="font-mono font-medium text-slate-800">{lead.phoneE164}</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-400">E-mail</dt>
                  <dd className="text-slate-800">{lead.email || '—'}</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-400">Origem / Campanha</dt>
                  <dd className="text-slate-800">
                    {LEAD_SOURCE_LABELS[lead.source]}
                    {lead.campaignName ? ` · ${lead.campaignName}` : ''}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-400">Região / Imóvel</dt>
                  <dd className="text-slate-800">
                    {lead.targetRegion || '—'}
                    {lead.propertyInterestType ? ` · ${lead.propertyInterestType}` : ''}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-400">Orçamento</dt>
                  <dd className="text-slate-800">
                    {lead.budgetMin || lead.budgetMax
                      ? `${formatCurrency(lead.budgetMin) ?? '—'} até ${formatCurrency(lead.budgetMax) ?? '—'}`
                      : '—'}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-400">Corretor Responsável</dt>
                  <dd className="font-medium text-slate-800">
                    {lead.assignedBroker ? lead.assignedBroker.fullName : 'Sem corretor'}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-400">Criado em</dt>
                  <dd className="text-xs text-slate-600">
                    {new Date(lead.createdAt).toLocaleString('pt-BR')}
                  </dd>
                </div>
              </dl>
            )}
          </div>

          {isSupervisor && (
            <div className="bg-white rounded-xl border border-slate-200 p-5 shadow-sm space-y-3">
              <div className="flex items-center gap-2">
                <UserCheck className="h-4 w-4 text-slate-500" />
                <h2 className="text-sm font-bold text-slate-900">Atribuição & Roteamento</h2>
              </div>

              <select
                value={selectedBrokerId}
                onChange={(e) => setSelectedBrokerId(e.target.value)}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm bg-white"
              >
                <option value="">Selecionar corretor...</option>
                {assignableBrokers.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.fullName} ({u.availabilityStatus})
                  </option>
                ))}
              </select>

              <input
                type="text"
                value={reassignReason}
                onChange={(e) => setReassignReason(e.target.value)}
                placeholder="Motivo da transferência (opcional)"
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-xs"
              />

              <div className="flex gap-2">
                <button
                  type="button"
                  disabled={!selectedBrokerId || assignMutation.isPending}
                  onClick={() => assignMutation.mutate()}
                  className="flex-1 px-3 py-2 rounded-lg bg-slate-900 hover:bg-slate-800 disabled:opacity-40 text-white text-xs font-semibold"
                >
                  Atribuir / Transferir
                </button>
                <button
                  type="button"
                  disabled={routeMutation.isPending}
                  onClick={() => routeMutation.mutate()}
                  title="Executar regras automáticas de roteamento"
                  className="inline-flex items-center gap-1 px-3 py-2 rounded-lg border border-brand-200 bg-brand-50 hover:bg-brand-100 text-brand-700 text-xs font-semibold"
                >
                  <GitBranch className="h-3.5 w-3.5" />
                  Auto-Rotear
                </button>
              </div>
            </div>
          )}
        </div>

        {/* Right: Interaction Logger & Timeline */}
        <div className="lg:col-span-2 space-y-5">
          {/* Quick Interaction Form */}
          <form
            onSubmit={handleLogSubmit}
            className="bg-white rounded-xl border border-slate-200 p-5 shadow-sm space-y-3"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-sm font-bold text-slate-900">Registrar Interação</h2>
              <div className="inline-flex rounded-lg border border-slate-200 p-0.5 bg-slate-50">
                <button
                  type="button"
                  onClick={() => setInteractionType('CALL')}
                  className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-md text-xs font-semibold ${
                    interactionType === 'CALL' ? 'bg-emerald-600 text-white' : 'text-slate-600'
                  }`}
                >
                  <Phone className="h-3.5 w-3.5" /> Ligação
                </button>
                <button
                  type="button"
                  onClick={() => setInteractionType('WHATSAPP_OUT')}
                  className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-md text-xs font-semibold ${
                    interactionType === 'WHATSAPP_OUT' ? 'bg-green-600 text-white' : 'text-slate-600'
                  }`}
                >
                  <MessageCircle className="h-3.5 w-3.5" /> WhatsApp
                </button>
                <button
                  type="button"
                  onClick={() => setInteractionType('NOTE')}
                  className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-md text-xs font-semibold ${
                    interactionType === 'NOTE' ? 'bg-amber-500 text-white' : 'text-slate-600'
                  }`}
                >
                  <StickyNote className="h-3.5 w-3.5" /> Nota
                </button>
              </div>
            </div>

            {!lead.firstContactAt && (interactionType === 'CALL' || interactionType === 'WHATSAPP_OUT') && (
              <p className="text-xs text-emerald-700 bg-emerald-50 border border-emerald-200 rounded-lg px-3 py-1.5">
                Registrar Ligação ou WhatsApp marca o <strong>1º contato</strong>, encerra o cronômetro de SLA e move o lead para <strong>Contatado</strong>.
              </p>
            )}

            <textarea
              rows={3}
              required
              value={interactionText}
              onChange={(e) => setInteractionText(e.target.value)}
              placeholder={
                interactionType === 'NOTE'
                  ? 'Adicione uma observação interna sobre este lead...'
                  : 'Descreva o que foi conversado com o cliente...'
              }
              className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
            />

            <div className="flex justify-end">
              <button
                type="submit"
                disabled={interactionMutation.isPending || !interactionText.trim()}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 disabled:opacity-50 text-white text-xs font-semibold"
              >
                <Send className="h-3.5 w-3.5" />
                {interactionMutation.isPending ? 'Registrando...' : 'Registrar na Timeline'}
              </button>
            </div>
          </form>

          {/* Timeline */}
          <div className="bg-white rounded-xl border border-slate-200 p-5 shadow-sm space-y-4">
            <h2 className="text-sm font-bold text-slate-900">Histórico / Timeline</h2>

            {interactionsQuery.isLoading ? (
              <p className="text-xs text-slate-400">Carregando histórico...</p>
            ) : (interactionsQuery.data?.content.length ?? 0) === 0 ? (
              <p className="text-xs text-slate-400">Nenhuma interação registrada ainda.</p>
            ) : (
              <ol className="relative border-l border-slate-200 ml-2 space-y-4">
                {interactionsQuery.data?.content.map((item) => {
                  const meta = INTERACTION_META[item.type] ?? {
                    label: item.type,
                    color: 'bg-slate-100 text-slate-700',
                  };
                  return (
                    <li key={item.id} className="pl-5 relative">
                      <span className="h-2.5 w-2.5 rounded-full bg-brand-600 ring-4 ring-white absolute -left-[5px] top-1.5" />
                      <div className="flex flex-wrap items-center gap-2 mb-1">
                        <span className={`text-[11px] font-semibold px-2 py-0.5 rounded-full ${meta.color}`}>
                          {meta.label}
                        </span>
                        <span className="text-xs text-slate-400">
                          {new Date(item.createdAt).toLocaleString('pt-BR')}
                        </span>
                        <span className="text-xs text-slate-500">
                          · {item.actor ? item.actor.fullName : 'Automação do Sistema'}
                        </span>
                      </div>
                      <p className="text-sm text-slate-700 whitespace-pre-line">{item.description}</p>
                    </li>
                  );
                })}
              </ol>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
