import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Activity,
  Clock,
  GitBranch,
  Play,
  Plus,
  Repeat,
  Trash2,
  XCircle,
} from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { fetchAssignableUsers } from '../leads/leadsApi';
import { RuleBuilderModal } from './RuleBuilderModal';
import {
  cancelAutomationJob,
  deleteRule,
  fetchAutomationJobs,
  fetchRules,
  runManualAutomation,
  toggleRuleActive,
  type AutomationJobStatus,
  type BusinessRule,
  type RuleCategory,
} from './rulesApi';

type TabKey = RuleCategory | 'JOBS';

function describeRuleActions(rule: BusinessRule): string {
  const a = rule.actionsJson || {};
  if (rule.ruleCategory === 'ROUTING') {
    const strategy = String(a.strategy ?? 'ROUND_ROBIN');
    const sla = a.sla_minutes ? `SLA ${a.sla_minutes} min` : 'SLA padrão';
    const users = Array.isArray(a.target_user_ids) ? `${a.target_user_ids.length} corretor(es)` : 'Todos corretores';
    return `${strategy} · ${sla} · ${users}`;
  }
  if (rule.ruleCategory === 'SLA_REASSIGNMENT') {
    return `Timeout ${a.timeout_minutes ?? 60} min · Máx. ${a.max_reassignments ?? 3} reatribuições`;
  }
  if (Array.isArray(a.steps)) {
    const summary = a.steps
      .map((s) => {
        const obj = s as Record<string, unknown>;
        return `${obj.after_days}d (${obj.whatsapp_template ?? 'template'})`;
      })
      .join(' → ');
    return `Cadência: ${summary} · Janela ${a.window_start ?? '09:00'}–${a.window_end ?? '19:00'}`;
  }
  return `Após ${a.inactive_days ?? 30} dias · Template: ${a.whatsapp_template ?? 'padrão'}`;
}

export function RulesPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const canWrite = user?.role === 'ADMIN' || user?.role === 'MANAGER';
  const isAdmin = user?.role === 'ADMIN';

  const [tab, setTab] = useState<TabKey>('ROUTING');
  const [modalOpen, setModalOpen] = useState(false);
  const [jobStatusFilter, setJobStatusFilter] = useState<AutomationJobStatus | ''>('');
  const [runFeedback, setRunFeedback] = useState<string | null>(null);

  const rulesQuery = useQuery({
    queryKey: ['rules', tab],
    queryFn: () => fetchRules(tab === 'JOBS' ? undefined : tab),
    enabled: tab !== 'JOBS',
  });

  const jobsQuery = useQuery({
    queryKey: ['automation-jobs', jobStatusFilter],
    queryFn: () => fetchAutomationJobs(jobStatusFilter),
    enabled: tab === 'JOBS' && canWrite,
  });

  const usersQuery = useQuery({
    queryKey: ['assignable-users'],
    queryFn: fetchAssignableUsers,
    enabled: canWrite,
  });

  const toggleMutation = useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) => toggleRuleActive(id, active),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['rules'] }),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteRule(id),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['rules'] }),
  });

  const cancelJobMutation = useMutation({
    mutationFn: (id: number) => cancelAutomationJob(id),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['automation-jobs'] }),
  });

  const manualRunMutation = useMutation({
    mutationFn: (kind: 'sla' | 'inactivity' | 'whatsapp') => runManualAutomation(kind),
    onSuccess: (res, kind) => {
      setRunFeedback(`Execução '${kind}' concluída: ${JSON.stringify(res)}`);
      void queryClient.invalidateQueries({ queryKey: ['automation-jobs'] });
    },
  });

  return (
    <div className="space-y-5 max-w-6xl">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Regras de Negócio & Automações</h1>
          <p className="text-sm text-slate-500">
            Configure distribuição automática, SLAs, cadência multi-etapas de inatividade e monitore a fila de jobs.
          </p>
        </div>

        {canWrite && (
          <button
            onClick={() => setModalOpen(true)}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white text-sm font-semibold shadow-sm"
          >
            <Plus className="h-4 w-4" />
            Nova Regra
          </button>
        )}
      </div>

      {/* Tabs */}
      <div className="flex flex-wrap gap-1.5 bg-white border border-slate-200 rounded-xl p-1.5 shadow-sm">
        <button
          onClick={() => setTab('ROUTING')}
          className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg text-xs font-semibold ${
            tab === 'ROUTING' ? 'bg-brand-600 text-white' : 'text-slate-600 hover:bg-slate-100'
          }`}
        >
          <GitBranch className="h-4 w-4" /> Roteamento
        </button>
        <button
          onClick={() => setTab('SLA_REASSIGNMENT')}
          className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg text-xs font-semibold ${
            tab === 'SLA_REASSIGNMENT' ? 'bg-brand-600 text-white' : 'text-slate-600 hover:bg-slate-100'
          }`}
        >
          <Clock className="h-4 w-4" /> Políticas de SLA
        </button>
        <button
          onClick={() => setTab('INACTIVITY_FOLLOWUP')}
          className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg text-xs font-semibold ${
            tab === 'INACTIVITY_FOLLOWUP' ? 'bg-brand-600 text-white' : 'text-slate-600 hover:bg-slate-100'
          }`}
        >
          <Repeat className="h-4 w-4" /> Cadência de Inatividade
        </button>
        {canWrite && (
          <button
            onClick={() => setTab('JOBS')}
            className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg text-xs font-semibold ${
              tab === 'JOBS' ? 'bg-slate-900 text-white' : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            <Activity className="h-4 w-4" /> Fila de Jobs
          </button>
        )}
      </div>

      {tab === 'JOBS' ? (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2 bg-white rounded-xl border border-slate-200 p-3">
            <select
              value={jobStatusFilter}
              onChange={(e) => setJobStatusFilter(e.target.value as AutomationJobStatus | '')}
              className="px-3 py-1.5 rounded-lg border border-slate-300 text-xs bg-white"
            >
              <option value="">Todos os status</option>
              <option value="PENDING">PENDING</option>
              <option value="COMPLETED">COMPLETED</option>
              <option value="FAILED">FAILED</option>
              <option value="CANCELLED">CANCELLED</option>
            </select>

            {isAdmin && (
              <div className="flex flex-wrap gap-2">
                <button
                  disabled={manualRunMutation.isPending}
                  onClick={() => manualRunMutation.mutate('sla')}
                  className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-amber-50 text-amber-800 border border-amber-200 hover:bg-amber-100 text-xs font-semibold"
                >
                  <Play className="h-3.5 w-3.5" /> Rodar SLA agora
                </button>
                <button
                  disabled={manualRunMutation.isPending}
                  onClick={() => manualRunMutation.mutate('inactivity')}
                  className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-emerald-50 text-emerald-800 border border-emerald-200 hover:bg-emerald-100 text-xs font-semibold"
                >
                  <Play className="h-3.5 w-3.5" /> Rodar Inatividade
                </button>
                <button
                  disabled={manualRunMutation.isPending}
                  onClick={() => manualRunMutation.mutate('whatsapp')}
                  className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-brand-50 text-brand-700 border border-brand-200 hover:bg-brand-100 text-xs font-semibold"
                >
                  <Play className="h-3.5 w-3.5" /> Disparar WhatsApp
                </button>
              </div>
            )}
          </div>

          {runFeedback && (
            <div className="rounded-lg bg-slate-900 text-slate-100 px-4 py-2.5 text-xs font-mono">
              {runFeedback}
            </div>
          )}

          <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="bg-slate-50 border-b border-slate-200 text-slate-500 uppercase">
                  <tr>
                    <th className="px-4 py-3">Job</th>
                    <th className="px-4 py-3">Lead</th>
                    <th className="px-4 py-3">Regra / Etapa</th>
                    <th className="px-4 py-3">Template</th>
                    <th className="px-4 py-3">Agendado para</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3">Ação</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {(jobsQuery.data?.content.length ?? 0) === 0 ? (
                    <tr>
                      <td colSpan={7} className="px-4 py-8 text-center text-slate-400">
                        Nenhum job encontrado.
                      </td>
                    </tr>
                  ) : (
                    jobsQuery.data?.content.map((job) => (
                      <tr key={job.id}>
                        <td className="px-4 py-2.5 font-mono">
                          #{job.id} · {job.jobType}
                        </td>
                        <td className="px-4 py-2.5 font-medium text-slate-900">
                          {job.leadName} (#{job.leadId})
                        </td>
                        <td className="px-4 py-2.5">
                          {job.ruleName} · Etapa {job.stepNumber}
                        </td>
                        <td className="px-4 py-2.5 font-mono text-slate-600">{job.templateName || '—'}</td>
                        <td className="px-4 py-2.5 text-slate-600">
                          {new Date(job.scheduledFor).toLocaleString('pt-BR')}
                        </td>
                        <td className="px-4 py-2.5 font-semibold">{job.status}</td>
                        <td className="px-4 py-2.5">
                          {job.status === 'PENDING' ? (
                            <button
                              onClick={() => cancelJobMutation.mutate(job.id)}
                              className="inline-flex items-center gap-1 text-rose-600 hover:underline font-medium"
                            >
                              <XCircle className="h-3.5 w-3.5" /> Cancelar
                            </button>
                          ) : (
                            <span className="text-slate-400">—</span>
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      ) : (
        /* Rules List */
        <div className="space-y-3">
          {rulesQuery.isLoading ? (
            <div className="bg-white rounded-xl border border-slate-200 p-8 text-center text-sm text-slate-400">
              Carregando regras...
            </div>
          ) : (rulesQuery.data?.length ?? 0) === 0 ? (
            <div className="bg-white rounded-xl border border-dashed border-slate-300 p-10 text-center text-sm text-slate-500">
              Nenhuma regra cadastrada nesta categoria ainda.
            </div>
          ) : (
            rulesQuery.data?.map((rule) => (
              <div
                key={rule.id}
                className={`bg-white rounded-xl border p-4 shadow-sm flex flex-wrap items-center justify-between gap-4 ${
                  rule.active ? 'border-slate-200' : 'border-slate-200 opacity-60'
                }`}
              >
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="text-xs font-mono font-bold px-2 py-0.5 rounded bg-slate-100 text-slate-700">
                      P{rule.priority}
                    </span>
                    <h3 className="text-sm font-bold text-slate-900">{rule.name}</h3>
                    <span
                      className={`text-[11px] font-semibold px-2 py-0.5 rounded-full ${
                        rule.active ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-500'
                      }`}
                    >
                      {rule.active ? 'Ativa' : 'Inativa'}
                    </span>
                  </div>
                  <p className="text-xs text-slate-600">{describeRuleActions(rule)}</p>
                  <p className="text-[11px] text-slate-400 font-mono">
                    Condições: {Object.keys(rule.conditionsJson).length === 0 ? 'Todos os leads' : JSON.stringify(rule.conditionsJson)}
                  </p>
                </div>

                {canWrite && (
                  <div className="flex items-center gap-2">
                    <button
                      onClick={() => toggleMutation.mutate({ id: rule.id, active: !rule.active })}
                      className="px-3 py-1.5 rounded-lg border border-slate-300 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                    >
                      {rule.active ? 'Desativar' : 'Ativar'}
                    </button>
                    {isAdmin && (
                      <button
                        onClick={() => deleteMutation.mutate(rule.id)}
                        className="p-1.5 rounded-lg text-rose-600 hover:bg-rose-50"
                        title="Excluir regra"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    )}
                  </div>
                )}
              </div>
            ))
          )}
        </div>
      )}

      <RuleBuilderModal
        open={modalOpen}
        defaultCategory={tab === 'JOBS' ? 'ROUTING' : tab}
        users={usersQuery.data ?? []}
        onClose={() => setModalOpen(false)}
        onCreated={() => void queryClient.invalidateQueries({ queryKey: ['rules'] })}
      />
    </div>
  );
}
