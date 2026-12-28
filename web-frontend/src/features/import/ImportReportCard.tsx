import { Link } from 'react-router-dom';
import { AlertTriangle, CheckCircle2, RefreshCw, RotateCcw, SkipForward, XCircle } from 'lucide-react';
import type { ImportReport } from './importApi';

interface ImportReportCardProps {
  report: ImportReport;
  onReset: () => void;
}

export function ImportReportCard({ report, onReset }: ImportReportCardProps) {
  return (
    <div className="bg-white rounded-xl border border-slate-200 p-6 shadow-sm space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-slate-900">Importação concluída</h2>
          <p className="text-xs text-slate-500">Arquivo: {report.fileName}</p>
        </div>
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onReset}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg border border-slate-300 text-xs font-semibold text-slate-700 hover:bg-slate-50"
          >
            <RotateCcw className="h-3.5 w-3.5" />
            Nova importação
          </button>
          <Link
            to="/leads"
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white text-xs font-semibold"
          >
            Ver Leads no Pipeline
          </Link>
        </div>
      </div>

      {/* Summary KPIs */}
      <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-3">
        <div className="rounded-xl border border-slate-200 bg-slate-50 p-3.5">
          <div className="text-xs text-slate-500">Total processado</div>
          <div className="text-2xl font-bold text-slate-900 mt-1">{report.totalRows}</div>
        </div>
        <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-3.5">
          <div className="flex items-center gap-1 text-xs text-emerald-700 font-medium">
            <CheckCircle2 className="h-3.5 w-3.5" /> Criados
          </div>
          <div className="text-2xl font-bold text-emerald-800 mt-1">{report.createdCount}</div>
        </div>
        <div className="rounded-xl border border-indigo-200 bg-indigo-50 p-3.5">
          <div className="flex items-center gap-1 text-xs text-indigo-700 font-medium">
            <RefreshCw className="h-3.5 w-3.5" /> Atualizados
          </div>
          <div className="text-2xl font-bold text-indigo-800 mt-1">{report.updatedCount ?? 0}</div>
        </div>
        <div className="rounded-xl border border-slate-200 bg-slate-100 p-3.5">
          <div className="flex items-center gap-1 text-xs text-slate-600 font-medium">
            <SkipForward className="h-3.5 w-3.5" /> Ignorados
          </div>
          <div className="text-2xl font-bold text-slate-700 mt-1">{report.skippedCount ?? 0}</div>
        </div>
        <div className="rounded-xl border border-amber-200 bg-amber-50 p-3.5">
          <div className="flex items-center gap-1 text-xs text-amber-800 font-medium">
            <AlertTriangle className="h-3.5 w-3.5" /> Duplicidade
          </div>
          <div className="text-2xl font-bold text-amber-900 mt-1">{report.flaggedDuplicateCount}</div>
        </div>
        <div className="rounded-xl border border-rose-200 bg-rose-50 p-3.5">
          <div className="flex items-center gap-1 text-xs text-rose-700 font-medium">
            <XCircle className="h-3.5 w-3.5" /> Erros
          </div>
          <div className="text-2xl font-bold text-rose-800 mt-1">{report.errorCount}</div>
        </div>
      </div>

      {report.flaggedDuplicateCount > 0 && (
        <div className="rounded-lg bg-amber-50 border border-amber-200 px-4 py-2.5 text-xs text-amber-900">
          <strong>{report.flaggedDuplicateCount}</strong> lead(s) tinham telefone/e-mail já cadastrado. Todos foram
          importados normalmente com o selo <strong>Duplicidade</strong> para revisão (ideal para casais/famílias).
        </div>
      )}

      {report.errors.length > 0 && (
        <div className="space-y-2">
          <h3 className="text-sm font-semibold text-rose-800">Detalhes das linhas com erro</h3>
          <div className="border border-rose-200 rounded-lg overflow-hidden">
            <table className="w-full text-left text-xs">
              <thead className="bg-rose-50 text-rose-800">
                <tr>
                  <th className="px-3 py-2 w-24">Linha</th>
                  <th className="px-3 py-2">Motivo</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-rose-100">
                {report.errors.map((err, i) => (
                  <tr key={`${err.rowNumber}-${i}`}>
                    <td className="px-3 py-2 font-mono font-semibold text-rose-700">#{err.rowNumber}</td>
                    <td className="px-3 py-2 text-slate-700">{err.message}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
