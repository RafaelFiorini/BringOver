import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Download, FileSpreadsheet } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import {
  LEAD_SOURCE_LABELS,
  LEAD_STATUS_META,
  LEAD_STATUS_ORDER,
  type DuplicateStatus,
  type LeadSource,
  type LeadStatus,
} from '../leads/leadsApi';
import { downloadLeadStatusReport, fetchLeadStatusReport } from './analyticsApi';

export function ReportsPage() {
  const navigate = useNavigate();

  const [status, setStatus] = useState<LeadStatus | ''>('');
  const [source, setSource] = useState<LeadSource | ''>('');
  const [duplicateStatus, setDuplicateStatus] = useState<DuplicateStatus | ''>('');
  const [region, setRegion] = useState('');
  const [createdFrom, setCreatedFrom] = useState('');
  const [createdTo, setCreatedTo] = useState('');
  const [exporting, setExporting] = useState<'xlsx' | 'csv' | null>(null);
  const [exportError, setExportError] = useState<string | null>(null);

  const filter = {
    status: status || undefined,
    source: source || undefined,
    duplicateStatus: duplicateStatus || undefined,
    region: region.trim() || undefined,
    createdFrom: createdFrom || undefined,
    createdTo: createdTo || undefined,
  };

  const reportQuery = useQuery({
    queryKey: ['lead-status-report', filter],
    queryFn: () => fetchLeadStatusReport(filter),
  });

  async function handleExport(format: 'xlsx' | 'csv') {
    setExportError(null);
    setExporting(format);
    try {
      await downloadLeadStatusReport(format, filter);
    } catch (err) {
      setExportError(err instanceof Error ? err.message : 'Erro ao exportar relatório.');
    } finally {
      setExporting(null);
    }
  }

  return (
    <div className="space-y-5 max-w-6xl">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Relatórios de Leads com Status</h1>
          <p className="text-sm text-slate-500">
            Filtre por status, período, origem ou duplicidade e exporte em Excel (.xlsx) ou CSV (.csv).
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            disabled={exporting !== null}
            onClick={() => void handleExport('csv')}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg border border-slate-300 bg-white hover:bg-slate-50 text-slate-700 text-xs font-semibold"
          >
            <Download className="h-4 w-4" />
            {exporting === 'csv' ? 'Gerando...' : 'Baixar CSV'}
          </button>
          <button
            disabled={exporting !== null}
            onClick={() => void handleExport('xlsx')}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold shadow-sm"
          >
            <FileSpreadsheet className="h-4 w-4" />
            {exporting === 'xlsx' ? 'Gerando...' : 'Baixar Excel (.xlsx)'}
          </button>
        </div>
      </div>

      {exportError && (
        <div className="rounded-lg bg-rose-50 border border-rose-200 px-4 py-2.5 text-xs text-rose-700">
          {exportError}
        </div>
      )}

      {/* Filters */}
      <div className="bg-white rounded-xl border border-slate-200 p-3.5 shadow-sm grid grid-cols-1 sm:grid-cols-3 lg:grid-cols-6 gap-2.5">
        <select
          value={status}
          onChange={(e) => setStatus(e.target.value as LeadStatus | '')}
          className="px-2.5 py-2 rounded-lg border border-slate-300 text-xs bg-white"
        >
          <option value="">Todos os status</option>
          {LEAD_STATUS_ORDER.map((s) => (
            <option key={s} value={s}>
              {LEAD_STATUS_META[s].label}
            </option>
          ))}
        </select>

        <select
          value={source}
          onChange={(e) => setSource(e.target.value as LeadSource | '')}
          className="px-2.5 py-2 rounded-lg border border-slate-300 text-xs bg-white"
        >
          <option value="">Todas as origens</option>
          {(Object.keys(LEAD_SOURCE_LABELS) as LeadSource[]).map((s) => (
            <option key={s} value={s}>
              {LEAD_SOURCE_LABELS[s]}
            </option>
          ))}
        </select>

        <select
          value={duplicateStatus}
          onChange={(e) => setDuplicateStatus(e.target.value as DuplicateStatus | '')}
          className="px-2.5 py-2 rounded-lg border border-slate-300 text-xs bg-white"
        >
          <option value="">Duplicidade: Todas</option>
          <option value="PENDING_REVIEW">Pendente de revisão</option>
          <option value="REVIEWED">Revisada</option>
          <option value="NONE">Sem duplicidade</option>
        </select>

        <input
          type="text"
          value={region}
          onChange={(e) => setRegion(e.target.value)}
          placeholder="Região / Bairro"
          className="px-2.5 py-2 rounded-lg border border-slate-300 text-xs"
        />

        <input
          type="date"
          value={createdFrom}
          onChange={(e) => setCreatedFrom(e.target.value)}
          aria-label="Data inicial"
          className="px-2.5 py-2 rounded-lg border border-slate-300 text-xs"
        />

        <input
          type="date"
          value={createdTo}
          onChange={(e) => setCreatedTo(e.target.value)}
          aria-label="Data final"
          className="px-2.5 py-2 rounded-lg border border-slate-300 text-xs"
        />
      </div>

      {/* Preview Table */}
      <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
        <div className="px-4 py-3 border-b border-slate-100 text-xs text-slate-500">
          Exibindo <strong>{reportQuery.data?.length ?? 0}</strong> registro(s) no relatório
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="bg-slate-50 border-b border-slate-200 text-slate-500 uppercase">
              <tr>
                <th className="px-4 py-3">Lead</th>
                <th className="px-4 py-3">Telefone</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Origem</th>
                <th className="px-4 py-3">Corretor</th>
                <th className="px-4 py-3">1º Contato</th>
                <th className="px-4 py-3">Criado em</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {(reportQuery.data?.length ?? 0) === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-slate-400">
                    Nenhum lead encontrado para este filtro.
                  </td>
                </tr>
              ) : (
                reportQuery.data?.map((row) => {
                  const stMeta = LEAD_STATUS_META[row.status];
                  return (
                    <tr
                      key={row.id}
                      onClick={() => navigate(`/leads/${row.id}`)}
                      className="hover:bg-slate-50 cursor-pointer"
                    >
                      <td className="px-4 py-2.5 font-semibold text-slate-900">
                        {row.fullName} <span className="font-mono text-slate-400">#{row.id}</span>
                      </td>
                      <td className="px-4 py-2.5 font-mono text-slate-700">{row.phoneE164}</td>
                      <td className="px-4 py-2.5">
                        <span className={`font-semibold px-2 py-0.5 rounded-full border ${stMeta.badge}`}>
                          {stMeta.label}
                        </span>
                      </td>
                      <td className="px-4 py-2.5 text-slate-600">{LEAD_SOURCE_LABELS[row.source]}</td>
                      <td className="px-4 py-2.5 text-slate-700">{row.assignedBrokerName || '—'}</td>
                      <td className="px-4 py-2.5 text-slate-600">
                        {row.firstContactMinutes != null ? `${row.firstContactMinutes} min` : '—'}
                      </td>
                      <td className="px-4 py-2.5 text-slate-500">
                        {new Date(row.createdAt).toLocaleString('pt-BR')}
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
