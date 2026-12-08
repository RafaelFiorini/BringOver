import { AlertTriangle, ChevronLeft, ChevronRight, Clock } from 'lucide-react';
import {
  formatCurrency,
  getSlaInfo,
  LEAD_SOURCE_LABELS,
  LEAD_STATUS_META,
  LEAD_STATUS_ORDER,
  type LeadStatus,
  type LeadSummary,
} from './leadsApi';

interface LeadsTableViewProps {
  leads: LeadSummary[];
  page: number;
  totalPages: number;
  totalElements: number;
  onPageChange: (nextPage: number) => void;
  onSelectLead: (lead: LeadSummary) => void;
  onStatusChange: (leadId: number, status: LeadStatus) => void;
}

export function LeadsTableView({
  leads,
  page,
  totalPages,
  totalElements,
  onPageChange,
  onSelectLead,
  onStatusChange,
}: LeadsTableViewProps) {
  return (
    <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
      <div className="overflow-x-auto">
        <table className="w-full text-left border-collapse">
          <thead>
            <tr className="bg-slate-50 border-b border-slate-200 text-xs font-semibold text-slate-500 uppercase tracking-wider">
              <th className="px-4 py-3">Lead</th>
              <th className="px-4 py-3">Contato</th>
              <th className="px-4 py-3">Estágio</th>
              <th className="px-4 py-3">Origem</th>
              <th className="px-4 py-3">Região / Orçamento</th>
              <th className="px-4 py-3">Corretor</th>
              <th className="px-4 py-3">SLA</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100 text-sm">
            {leads.length === 0 ? (
              <tr>
                <td colSpan={7} className="px-4 py-10 text-center text-slate-400">
                  Nenhum lead encontrado com os filtros atuais.
                </td>
              </tr>
            ) : (
              leads.map((lead) => {
                const sla = getSlaInfo(lead);
                const budget = formatCurrency(lead.budgetMax ?? lead.budgetMin);
                const statusMeta = LEAD_STATUS_META[lead.status];

                return (
                  <tr
                    key={lead.id}
                    onClick={() => onSelectLead(lead)}
                    className="hover:bg-slate-50/80 cursor-pointer transition-colors"
                  >
                    <td className="px-4 py-3">
                      <div className="flex items-center gap-2">
                        <span className="font-semibold text-slate-900">{lead.fullName}</span>
                        {lead.duplicateStatus === 'PENDING_REVIEW' && (
                          <span className="inline-flex items-center gap-1 text-[11px] font-semibold px-1.5 py-0.5 rounded bg-amber-100 text-amber-800 border border-amber-200">
                            <AlertTriangle className="h-3 w-3" />
                            Duplicidade
                          </span>
                        )}
                      </div>
                      <div className="text-xs text-slate-400">
                        #{lead.id} · {new Date(lead.createdAt).toLocaleDateString('pt-BR')}
                      </div>
                    </td>
                    <td className="px-4 py-3">
                      <div className="font-mono text-xs text-slate-800">{lead.phoneE164}</div>
                      {lead.email && <div className="text-xs text-slate-500">{lead.email}</div>}
                    </td>
                    <td className="px-4 py-3" onClick={(e) => e.stopPropagation()}>
                      <select
                        value={lead.status}
                        onChange={(e) => onStatusChange(lead.id, e.target.value as LeadStatus)}
                        className={`text-xs font-semibold px-2 py-1 rounded-full border cursor-pointer focus:outline-none ${statusMeta.badge}`}
                      >
                        {LEAD_STATUS_ORDER.map((s) => (
                          <option key={s} value={s}>
                            {LEAD_STATUS_META[s].label}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600">{LEAD_SOURCE_LABELS[lead.source]}</td>
                    <td className="px-4 py-3 text-xs text-slate-600">
                      <div>{lead.targetRegion || '—'}</div>
                      {budget && <div className="text-emerald-700 font-medium">{budget}</div>}
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-700">
                      {lead.assignedBroker ? (
                        lead.assignedBroker.fullName
                      ) : (
                        <span className="text-slate-400 italic">Sem corretor</span>
                      )}
                    </td>
                    <td className="px-4 py-3">
                      {sla.state === 'none' ? (
                        <span className="text-xs text-slate-400">—</span>
                      ) : sla.state === 'done' ? (
                        <span className="text-xs text-emerald-700 font-medium">{sla.label}</span>
                      ) : (
                        <span
                          className={`inline-flex items-center gap-1 text-xs font-medium px-2 py-0.5 rounded-full ${
                            sla.state === 'breached'
                              ? 'bg-rose-50 text-rose-700 border border-rose-200'
                              : sla.state === 'warning'
                              ? 'bg-amber-50 text-amber-700 border border-amber-200'
                              : 'bg-sky-50 text-sky-700 border border-sky-200'
                          }`}
                        >
                          <Clock className="h-3 w-3" />
                          {sla.label}
                        </span>
                      )}
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>

      {/* Pagination Footer */}
      <div className="px-4 py-3 border-t border-slate-200 flex items-center justify-between text-xs text-slate-600 bg-slate-50/50">
        <span>
          Total: <strong>{totalElements}</strong> lead(s)
        </span>
        <div className="flex items-center gap-2">
          <button
            disabled={page <= 0}
            onClick={() => onPageChange(page - 1)}
            className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-slate-300 bg-white hover:bg-slate-50 disabled:opacity-40"
          >
            <ChevronLeft className="h-3.5 w-3.5" />
            Anterior
          </button>
          <span>
            Página <strong>{totalPages === 0 ? 0 : page + 1}</strong> de <strong>{totalPages}</strong>
          </span>
          <button
            disabled={page + 1 >= totalPages}
            onClick={() => onPageChange(page + 1)}
            className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-slate-300 bg-white hover:bg-slate-50 disabled:opacity-40"
          >
            Próxima
            <ChevronRight className="h-3.5 w-3.5" />
          </button>
        </div>
      </div>
    </div>
  );
}
