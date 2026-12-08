import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, Clock, TrendingUp, Users, UserX } from 'lucide-react';
import {
  LEAD_SOURCE_LABELS,
  LEAD_STATUS_META,
  LEAD_STATUS_ORDER,
  type LeadSource,
} from '../leads/leadsApi';
import { fetchBrokerLeaderboard, fetchOverview } from './analyticsApi';

export function DashboardPage() {
  const [createdFrom, setCreatedFrom] = useState('');
  const [createdTo, setCreatedTo] = useState('');
  const [source, setSource] = useState<LeadSource | ''>('');

  const filter = {
    createdFrom: createdFrom || undefined,
    createdTo: createdTo || undefined,
    source: source || undefined,
  };

  const overviewQuery = useQuery({
    queryKey: ['analytics-overview', filter],
    queryFn: () => fetchOverview(filter),
  });

  const brokersQuery = useQuery({
    queryKey: ['analytics-brokers', filter],
    queryFn: () => fetchBrokerLeaderboard(filter),
  });

  const overview = overviewQuery.data;
  const maxStatusCount = overview
    ? Math.max(1, ...LEAD_STATUS_ORDER.map((s) => overview.byStatus[s] ?? 0))
    : 1;

  return (
    <div className="space-y-5 max-w-6xl">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Dashboard Analytics</h1>
          <p className="text-sm text-slate-500">
            Funil de conversão, tempo médio de 1º contato e ranking de atendimento/SLA.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2 bg-white border border-slate-200 rounded-xl p-2 shadow-sm">
          <input
            type="date"
            value={createdFrom}
            onChange={(e) => setCreatedFrom(e.target.value)}
            aria-label="Data inicial"
            className="px-2.5 py-1.5 rounded-lg border border-slate-300 text-xs"
          />
          <span className="text-xs text-slate-400">até</span>
          <input
            type="date"
            value={createdTo}
            onChange={(e) => setCreatedTo(e.target.value)}
            aria-label="Data final"
            className="px-2.5 py-1.5 rounded-lg border border-slate-300 text-xs"
          />
          <select
            value={source}
            onChange={(e) => setSource(e.target.value as LeadSource | '')}
            className="px-2.5 py-1.5 rounded-lg border border-slate-300 text-xs bg-white"
          >
            <option value="">Todas as origens</option>
            {(Object.keys(LEAD_SOURCE_LABELS) as LeadSource[]).map((s) => (
              <option key={s} value={s}>
                {LEAD_SOURCE_LABELS[s]}
              </option>
            ))}
          </select>
        </div>
      </div>

      {/* KPIs */}
      <div className="grid grid-cols-2 lg:grid-cols-5 gap-3">
        <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-sm">
          <div className="flex items-center gap-1.5 text-xs text-slate-500">
            <Users className="h-3.5 w-3.5 text-brand-600" /> Total de Leads
          </div>
          <div className="text-2xl font-bold text-slate-900 mt-1">{overview?.totalLeads ?? '—'}</div>
        </div>
        <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-sm">
          <div className="flex items-center gap-1.5 text-xs text-slate-500">
            <TrendingUp className="h-3.5 w-3.5 text-emerald-600" /> Conversão (Ganhos)
          </div>
          <div className="text-2xl font-bold text-emerald-700 mt-1">
            {overview ? `${overview.conversionRatePercent}%` : '—'}
          </div>
        </div>
        <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-sm">
          <div className="flex items-center gap-1.5 text-xs text-slate-500">
            <Clock className="h-3.5 w-3.5 text-sky-600" /> 1º Contato Médio
          </div>
          <div className="text-2xl font-bold text-slate-900 mt-1">
            {overview?.averageFirstContactMinutes != null
              ? `${overview.averageFirstContactMinutes} min`
              : '—'}
          </div>
        </div>
        <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-sm">
          <div className="flex items-center gap-1.5 text-xs text-slate-500">
            <AlertTriangle className="h-3.5 w-3.5 text-amber-600" /> Duplicidades
          </div>
          <div className="text-2xl font-bold text-amber-700 mt-1">
            {overview?.pendingDuplicateReviews ?? '—'}
          </div>
        </div>
        <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-sm">
          <div className="flex items-center gap-1.5 text-xs text-slate-500">
            <UserX className="h-3.5 w-3.5 text-slate-500" /> Sem Corretor
          </div>
          <div className="text-2xl font-bold text-slate-900 mt-1">{overview?.unassignedLeads ?? '—'}</div>
        </div>
      </div>

      {/* Funnel & Sources */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
        <div className="lg:col-span-2 bg-white rounded-xl border border-slate-200 p-5 shadow-sm space-y-3">
          <h2 className="text-sm font-bold text-slate-900">Funil de Leads por Status</h2>
          <div className="space-y-2.5">
            {LEAD_STATUS_ORDER.map((st) => {
              const count = overview?.byStatus[st] ?? 0;
              const pct = Math.round((count / maxStatusCount) * 100);
              const meta = LEAD_STATUS_META[st];
              return (
                <div key={st} className="space-y-1">
                  <div className="flex justify-between text-xs">
                    <span className="font-medium text-slate-700">{meta.label}</span>
                    <span className="font-bold text-slate-900">{count}</span>
                  </div>
                  <div className="h-2.5 w-full rounded-full bg-slate-100 overflow-hidden">
                    <div
                      className="h-full rounded-full bg-brand-600 transition-all"
                      style={{ width: `${pct}%` }}
                    />
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <div className="bg-white rounded-xl border border-slate-200 p-5 shadow-sm space-y-3">
          <h2 className="text-sm font-bold text-slate-900">Leads por Origem</h2>
          <div className="divide-y divide-slate-100 text-sm">
            {(Object.keys(LEAD_SOURCE_LABELS) as LeadSource[]).map((src) => (
              <div key={src} className="py-2 flex items-center justify-between">
                <span className="text-xs text-slate-600">{LEAD_SOURCE_LABELS[src]}</span>
                <span className="text-xs font-bold text-slate-900">{overview?.bySource[src] ?? 0}</span>
              </div>
            ))}
          </div>
        </div>
      </div>

      {/* Broker Leaderboard */}
      <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-100">
          <h2 className="text-sm font-bold text-slate-900">Ranking de Corretores & Quebras de SLA</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="bg-slate-50 border-b border-slate-200 text-slate-500 uppercase">
              <tr>
                <th className="px-4 py-3">Corretor</th>
                <th className="px-4 py-3 text-right">Atribuídos</th>
                <th className="px-4 py-3 text-right">Novos s/ Contato</th>
                <th className="px-4 py-3 text-right">Ganhos</th>
                <th className="px-4 py-3 text-right">Conversão</th>
                <th className="px-4 py-3 text-right">1º Contato Médio</th>
                <th className="px-4 py-3 text-right">Quebras de SLA</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {(brokersQuery.data?.length ?? 0) === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-slate-400">
                    Nenhum lead atribuído no período selecionado.
                  </td>
                </tr>
              ) : (
                brokersQuery.data?.map((b) => (
                  <tr key={b.brokerId}>
                    <td className="px-4 py-2.5 font-semibold text-slate-900">{b.brokerName}</td>
                    <td className="px-4 py-2.5 text-right">{b.totalAssigned}</td>
                    <td className="px-4 py-2.5 text-right">{b.uncontactedNew}</td>
                    <td className="px-4 py-2.5 text-right font-semibold text-emerald-700">{b.wonCount}</td>
                    <td className="px-4 py-2.5 text-right">{b.conversionRatePercent}%</td>
                    <td className="px-4 py-2.5 text-right">
                      {b.averageFirstContactMinutes != null ? `${b.averageFirstContactMinutes} min` : '—'}
                    </td>
                    <td className="px-4 py-2.5 text-right">
                      <span
                        className={`font-bold ${b.slaBreachCount > 0 ? 'text-rose-600' : 'text-slate-500'}`}
                      >
                        {b.slaBreachCount}
                      </span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
