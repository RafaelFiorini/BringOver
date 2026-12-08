import React, { useState } from 'react';
import { Plus, Trash2, X } from 'lucide-react';
import { ApiError } from '../../api/client';
import type { UserResponse } from '../../api/types';
import { LEAD_SOURCE_LABELS, type LeadSource } from '../leads/leadsApi';
import {
  createRule,
  type RoutingStrategy,
  type RuleCategory,
} from './rulesApi';

interface RuleBuilderModalProps {
  open: boolean;
  defaultCategory: RuleCategory;
  users: UserResponse[];
  onClose: () => void;
  onCreated: () => void;
}

interface CadenceStepDraft {
  afterDays: number;
  template: string;
}

const ALL_SOURCES = Object.keys(LEAD_SOURCE_LABELS) as LeadSource[];

export function RuleBuilderModal({
  open,
  defaultCategory,
  users,
  onClose,
  onCreated,
}: RuleBuilderModalProps) {
  const [name, setName] = useState('');
  const [category, setCategory] = useState<RuleCategory>(defaultCategory);
  const [priority, setPriority] = useState(50);

  // Conditions
  const [selectedSources, setSelectedSources] = useState<LeadSource[]>([]);
  const [regionsCsv, setRegionsCsv] = useState('');
  const [budgetMin, setBudgetMin] = useState('');

  // ROUTING actions
  const [strategy, setStrategy] = useState<RoutingStrategy>('ROUND_ROBIN');
  const [slaMinutes, setSlaMinutes] = useState(60);
  const [respectWorkingHours, setRespectWorkingHours] = useState(true);
  const [selectedUserIds, setSelectedUserIds] = useState<number[]>([]);
  const [weights, setWeights] = useState<Record<number, number>>({});

  // SLA_REASSIGNMENT actions
  const [timeoutMinutes, setTimeoutMinutes] = useState(60);
  const [maxReassignments, setMaxReassignments] = useState(3);
  const [fallbackManagerId, setFallbackManagerId] = useState('');

  // INACTIVITY_FOLLOWUP actions
  const [windowStart, setWindowStart] = useState('09:00');
  const [windowEnd, setWindowEnd] = useState('19:00');
  const [steps, setSteps] = useState<CadenceStepDraft[]>([
    { afterDays: 7, template: 'followup_7d' },
    { afterDays: 30, template: 'followup_30d' },
  ]);

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!open) return null;

  const brokersAndManagers = users.filter((u) => u.active && u.role !== 'ADMIN');
  const managersAndAdmins = users.filter((u) => u.active && (u.role === 'MANAGER' || u.role === 'ADMIN'));

  function toggleSource(src: LeadSource) {
    setSelectedSources((prev) =>
      prev.includes(src) ? prev.filter((s) => s !== src) : [...prev, src]
    );
  }

  function toggleUser(id: number) {
    setSelectedUserIds((prev) =>
      prev.includes(id) ? prev.filter((u) => u !== id) : [...prev, id]
    );
  }

  function addStep() {
    const lastDays = steps.length > 0 ? steps[steps.length - 1].afterDays : 7;
    setSteps((prev) => [
      ...prev,
      { afterDays: lastDays + 30, template: `followup_${lastDays + 30}d` },
    ]);
  }

  function removeStep(idx: number) {
    setSteps((prev) => prev.filter((_, i) => i !== idx));
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setSubmitting(true);

    const conditionsJson: Record<string, unknown> = {};
    if (selectedSources.length > 0) conditionsJson.source = selectedSources;
    const regions = regionsCsv
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean);
    if (regions.length > 0) conditionsJson.region = regions;
    if (budgetMin) conditionsJson.budget_min = Number(budgetMin);

    let actionsJson: Record<string, unknown> = {};
    if (category === 'ROUTING') {
      actionsJson = {
        strategy,
        sla_minutes: Number(slaMinutes),
        respect_working_hours: respectWorkingHours,
      };
      if (selectedUserIds.length > 0) {
        actionsJson.target_user_ids = selectedUserIds;
      }
      if (strategy === 'WEIGHTED' && selectedUserIds.length > 0) {
        const w: Record<string, number> = {};
        for (const id of selectedUserIds) {
          w[String(id)] = weights[id] ?? 1;
        }
        actionsJson.weights = w;
      }
    } else if (category === 'SLA_REASSIGNMENT') {
      actionsJson = {
        timeout_minutes: Number(timeoutMinutes),
        max_reassignments: Number(maxReassignments),
        respect_working_hours: respectWorkingHours,
      };
      if (fallbackManagerId) actionsJson.fallback_manager_id = Number(fallbackManagerId);
      if (selectedUserIds.length > 0) actionsJson.target_user_ids = selectedUserIds;
    } else {
      actionsJson = {
        exclude_statuses: ['WON', 'LOST'],
        window_start: windowStart,
        window_end: windowEnd,
        timezone: 'America/Sao_Paulo',
        steps: steps.map((s, idx) => ({
          step: idx + 1,
          after_days: Number(s.afterDays),
          whatsapp_template: s.template.trim() || `followup_step_${idx + 1}`,
        })),
      };
    }

    try {
      await createRule({
        name: name.trim(),
        ruleCategory: category,
        priority: Number(priority),
        active: true,
        conditionsJson,
        actionsJson,
      });
      onCreated();
      onClose();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível criar a regra.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4 overflow-y-auto">
      <div className="w-full max-w-2xl bg-white rounded-2xl shadow-xl border border-slate-200 my-8 overflow-hidden">
        <div className="px-6 py-4 border-b border-slate-100 flex items-center justify-between">
          <div>
            <h2 className="text-lg font-bold text-slate-900">Nova Regra de Negócio</h2>
            <p className="text-xs text-slate-500">Configure condições e ações sem editar JSON.</p>
          </div>
          <button onClick={onClose} className="p-1.5 rounded-lg text-slate-400 hover:bg-slate-100">
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-6 space-y-5 max-h-[80vh] overflow-y-auto">
          {error && (
            <div className="rounded-lg bg-rose-50 border border-rose-200 px-3 py-2 text-sm text-rose-700">
              {error}
            </div>
          )}

          {/* Basics */}
          <div className="grid grid-cols-1 sm:grid-cols-6 gap-3">
            <div className="sm:col-span-3">
              <label className="block text-xs font-semibold text-slate-700 mb-1">Nome da regra *</label>
              <input
                required
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="Ex.: Leads Meta Ads -> Time Sênior"
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm"
              />
            </div>
            <div className="sm:col-span-2">
              <label className="block text-xs font-semibold text-slate-700 mb-1">Categoria</label>
              <select
                value={category}
                onChange={(e) => setCategory(e.target.value as RuleCategory)}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm bg-white"
              >
                <option value="ROUTING">Roteamento</option>
                <option value="SLA_REASSIGNMENT">Política de SLA</option>
                <option value="INACTIVITY_FOLLOWUP">Cadência de Inatividade</option>
              </select>
            </div>
            <div className="sm:col-span-1">
              <label className="block text-xs font-semibold text-slate-700 mb-1">Prioridade</label>
              <input
                type="number"
                min={1}
                required
                value={priority}
                onChange={(e) => setPriority(Number(e.target.value))}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm"
              />
            </div>
          </div>

          {/* Conditions */}
          <div className="rounded-xl bg-slate-50 border border-slate-200 p-4 space-y-3">
            <h3 className="text-xs font-bold uppercase tracking-wider text-slate-500">
              Condições (deixe vazio para aplicar a todos os leads)
            </h3>

            <div>
              <label className="block text-xs font-medium text-slate-600 mb-1.5">Origens</label>
              <div className="flex flex-wrap gap-1.5">
                {ALL_SOURCES.map((src) => {
                  const active = selectedSources.includes(src);
                  return (
                    <button
                      type="button"
                      key={src}
                      onClick={() => toggleSource(src)}
                      className={`px-2.5 py-1 rounded-full text-xs font-medium border transition-colors ${
                        active
                          ? 'bg-brand-600 text-white border-brand-600'
                          : 'bg-white text-slate-600 border-slate-300 hover:bg-slate-100'
                      }`}
                    >
                      {LEAD_SOURCE_LABELS[src]}
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">
                  Regiões / Bairros (separados por vírgula)
                </label>
                <input
                  value={regionsCsv}
                  onChange={(e) => setRegionsCsv(e.target.value)}
                  placeholder="Ex.: Jardins, Pinheiros, Moema"
                  className="w-full px-3 py-2 rounded-lg border border-slate-300 bg-white text-xs"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">
                  Orçamento mínimo do lead (R$)
                </label>
                <input
                  type="number"
                  min={0}
                  value={budgetMin}
                  onChange={(e) => setBudgetMin(e.target.value)}
                  placeholder="Ex.: 800000"
                  className="w-full px-3 py-2 rounded-lg border border-slate-300 bg-white text-xs"
                />
              </div>
            </div>
          </div>

          {/* Category-specific actions */}
          {category === 'ROUTING' && (
            <div className="rounded-xl border border-brand-100 bg-brand-50/40 p-4 space-y-3">
              <h3 className="text-xs font-bold uppercase tracking-wider text-brand-700">
                Ação de Roteamento
              </h3>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">Estratégia</label>
                  <select
                    value={strategy}
                    onChange={(e) => setStrategy(e.target.value as RoutingStrategy)}
                    className="w-full px-3 py-2 rounded-lg border border-slate-300 bg-white text-sm"
                  >
                    <option value="ROUND_ROBIN">Round-Robin (revezamento justo)</option>
                    <option value="WEIGHTED">Ponderado (por peso)</option>
                    <option value="TERRITORY">Território / Região</option>
                    <option value="MANUAL_QUEUE">Fila Manual (sem atribuir)</option>
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    SLA inicial (minutos)
                  </label>
                  <input
                    type="number"
                    min={1}
                    value={slaMinutes}
                    onChange={(e) => setSlaMinutes(Number(e.target.value))}
                    className="w-full px-3 py-2 rounded-lg border border-slate-300 bg-white text-sm"
                  />
                </div>
              </div>

              {strategy !== 'MANUAL_QUEUE' && (
                <>
                  <label className="inline-flex items-center gap-2 text-xs text-slate-700 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={respectWorkingHours}
                      onChange={(e) => setRespectWorkingHours(e.target.checked)}
                      className="rounded border-slate-300"
                    />
                    Respeitar horário de expediente dos corretores
                  </label>

                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1.5">
                      Pool de corretores (opcional para Admin; obrigatório para Gerente)
                    </label>
                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 max-h-40 overflow-y-auto">
                      {brokersAndManagers.map((u) => {
                        const checked = selectedUserIds.includes(u.id);
                        return (
                          <div
                            key={u.id}
                            className="flex items-center justify-between gap-2 bg-white border border-slate-200 rounded-lg px-2.5 py-1.5 text-xs"
                          >
                            <label className="flex items-center gap-2 cursor-pointer truncate">
                              <input
                                type="checkbox"
                                checked={checked}
                                onChange={() => toggleUser(u.id)}
                              />
                              <span className="truncate">{u.fullName}</span>
                            </label>
                            {checked && strategy === 'WEIGHTED' && (
                              <input
                                type="number"
                                min={1}
                                max={20}
                                value={weights[u.id] ?? 1}
                                onChange={(e) =>
                                  setWeights((prev) => ({ ...prev, [u.id]: Number(e.target.value) }))
                                }
                                title="Peso"
                                className="w-14 px-1.5 py-0.5 border border-slate-300 rounded text-center"
                              />
                            )}
                          </div>
                        );
                      })}
                    </div>
                  </div>
                </>
              )}
            </div>
          )}

          {category === 'SLA_REASSIGNMENT' && (
            <div className="rounded-xl border border-amber-200 bg-amber-50/40 p-4 space-y-3">
              <h3 className="text-xs font-bold uppercase tracking-wider text-amber-800">
                Política de SLA & Escalonamento
              </h3>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Prazo SLA (minutos) *
                  </label>
                  <input
                    type="number"
                    min={1}
                    required
                    value={timeoutMinutes}
                    onChange={(e) => setTimeoutMinutes(Number(e.target.value))}
                    className="w-full px-3 py-2 rounded-lg border border-slate-300 bg-white text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Máx. reatribuições
                  </label>
                  <input
                    type="number"
                    min={0}
                    required
                    value={maxReassignments}
                    onChange={(e) => setMaxReassignments(Number(e.target.value))}
                    className="w-full px-3 py-2 rounded-lg border border-slate-300 bg-white text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Escalar para Gerente
                  </label>
                  <select
                    value={fallbackManagerId}
                    onChange={(e) => setFallbackManagerId(e.target.value)}
                    className="w-full px-3 py-2 rounded-lg border border-slate-300 bg-white text-sm"
                  >
                    <option value="">(Gerente do corretor)</option>
                    {managersAndAdmins.map((u) => (
                      <option key={u.id} value={u.id}>
                        {u.fullName}
                      </option>
                    ))}
                  </select>
                </div>
              </div>
            </div>
          )}

          {category === 'INACTIVITY_FOLLOWUP' && (
            <div className="rounded-xl border border-emerald-200 bg-emerald-50/40 p-4 space-y-3">
              <div className="flex items-center justify-between">
                <h3 className="text-xs font-bold uppercase tracking-wider text-emerald-800">
                  Cadência Multi-Etapas de Follow-up
                </h3>
                <button
                  type="button"
                  onClick={addStep}
                  className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700 hover:text-emerald-900"
                >
                  <Plus className="h-3.5 w-3.5" /> Adicionar etapa
                </button>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Janela comercial — Início
                  </label>
                  <input
                    type="time"
                    value={windowStart}
                    onChange={(e) => setWindowStart(e.target.value)}
                    className="w-full px-3 py-1.5 rounded-lg border border-slate-300 bg-white text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Janela comercial — Fim
                  </label>
                  <input
                    type="time"
                    value={windowEnd}
                    onChange={(e) => setWindowEnd(e.target.value)}
                    className="w-full px-3 py-1.5 rounded-lg border border-slate-300 bg-white text-sm"
                  />
                </div>
              </div>

              <div className="space-y-2">
                {steps.map((step, idx) => (
                  <div
                    key={idx}
                    className="flex flex-wrap items-center gap-2 bg-white border border-slate-200 rounded-lg p-2.5 text-xs"
                  >
                    <span className="font-bold text-emerald-700 w-16">Etapa {idx + 1}</span>
                    <span className="text-slate-500">após</span>
                    <input
                      type="number"
                      min={1}
                      required
                      value={step.afterDays}
                      onChange={(e) =>
                        setSteps((prev) =>
                          prev.map((s, i) => (i === idx ? { ...s, afterDays: Number(e.target.value) } : s))
                        )
                      }
                      className="w-16 px-2 py-1 rounded border border-slate-300 text-center"
                    />
                    <span className="text-slate-500">dias → template</span>
                    <input
                      type="text"
                      required
                      value={step.template}
                      onChange={(e) =>
                        setSteps((prev) =>
                          prev.map((s, i) => (i === idx ? { ...s, template: e.target.value } : s))
                        )
                      }
                      className="flex-1 min-w-[140px] px-2 py-1 rounded border border-slate-300 font-mono"
                    />
                    {steps.length > 1 && (
                      <button
                        type="button"
                        onClick={() => removeStep(idx)}
                        className="p-1 text-rose-500 hover:bg-rose-50 rounded"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                ))}
              </div>
            </div>
          )}

          <div className="flex justify-end gap-2 pt-3 border-t border-slate-100">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2 rounded-lg border border-slate-300 text-slate-700 text-sm font-medium"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="px-5 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 disabled:opacity-50 text-white text-sm font-semibold"
            >
              {submitting ? 'Salvando...' : 'Criar Regra'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
