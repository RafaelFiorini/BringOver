import React, { useState } from 'react';
import { AlertTriangle, Clock, MapPin, Phone, User } from 'lucide-react';
import {
  formatCurrency,
  getSlaInfo,
  LEAD_SOURCE_LABELS,
  LEAD_STATUS_META,
  LEAD_STATUS_ORDER,
  type LeadStatus,
  type LeadSummary,
} from './leadsApi';

interface LeadsKanbanViewProps {
  leads: LeadSummary[];
  onSelectLead: (lead: LeadSummary) => void;
  onStatusChange: (leadId: number, status: LeadStatus) => void;
}

export function LeadsKanbanView({ leads, onSelectLead, onStatusChange }: LeadsKanbanViewProps) {
  const [dragOverStatus, setDragOverStatus] = useState<LeadStatus | null>(null);

  function handleDragStart(e: React.DragEvent, leadId: number) {
    e.dataTransfer.setData('text/plain', String(leadId));
    e.dataTransfer.effectAllowed = 'move';
  }

  function handleDrop(e: React.DragEvent, targetStatus: LeadStatus) {
    e.preventDefault();
    setDragOverStatus(null);
    const idStr = e.dataTransfer.getData('text/plain');
    const leadId = Number(idStr);
    if (!leadId) return;
    const current = leads.find((l) => l.id === leadId);
    if (current && current.status !== targetStatus) {
      onStatusChange(leadId, targetStatus);
    }
  }

  return (
    <div className="flex gap-4 overflow-x-auto pb-4 -mx-1 px-1">
      {LEAD_STATUS_ORDER.map((status) => {
        const meta = LEAD_STATUS_META[status];
        const colLeads = leads.filter((l) => l.status === status);
        const isOver = dragOverStatus === status;

        return (
          <div
            key={status}
            onDragOver={(e) => {
              e.preventDefault();
              setDragOverStatus(status);
            }}
            onDragLeave={() => setDragOverStatus(null)}
            onDrop={(e) => handleDrop(e, status)}
            className={`w-72 shrink-0 rounded-xl bg-slate-100/80 border border-slate-200 border-t-4 ${meta.columnBorder} flex flex-col max-h-[calc(100vh-16rem)] transition-colors ${
              isOver ? 'ring-2 ring-brand-500 bg-brand-50/40' : ''
            }`}
          >
            <div className="px-3.5 py-3 flex items-center justify-between border-b border-slate-200/70">
              <span className="text-sm font-semibold text-slate-800">{meta.label}</span>
              <span className="text-xs font-semibold px-2 py-0.5 rounded-full bg-white text-slate-600 border border-slate-200">
                {colLeads.length}
              </span>
            </div>

            <div className="p-2.5 space-y-2.5 overflow-y-auto flex-1">
              {colLeads.length === 0 ? (
                <div className="text-xs text-slate-400 text-center py-6 border border-dashed border-slate-200 rounded-lg">
                  Nenhum lead
                </div>
              ) : (
                colLeads.map((lead) => {
                  const sla = getSlaInfo(lead);
                  const budget = formatCurrency(lead.budgetMax ?? lead.budgetMin);

                  return (
                    <div
                      key={lead.id}
                      draggable
                      onDragStart={(e) => handleDragStart(e, lead.id)}
                      onClick={() => onSelectLead(lead)}
                      className="bg-white rounded-lg border border-slate-200 p-3 shadow-sm hover:shadow hover:border-brand-300 cursor-pointer transition-all space-y-2"
                    >
                      <div className="flex items-start justify-between gap-2">
                        <h3 className="text-sm font-semibold text-slate-900 leading-snug line-clamp-1">
                          {lead.fullName}
                        </h3>
                        {lead.duplicateStatus === 'PENDING_REVIEW' && (
                          <span
                            title="Possível duplicidade (mesmo telefone/e-mail)"
                            className="inline-flex items-center gap-1 text-[10px] font-semibold px-1.5 py-0.5 rounded bg-amber-100 text-amber-800 border border-amber-200 shrink-0"
                          >
                            <AlertTriangle className="h-3 w-3" />
                            Dup
                          </span>
                        )}
                      </div>

                      <div className="flex items-center gap-1.5 text-xs text-slate-600">
                        <Phone className="h-3.5 w-3.5 text-slate-400 shrink-0" />
                        <span className="font-mono">{lead.phoneE164}</span>
                      </div>

                      {(lead.targetRegion || budget) && (
                        <div className="flex flex-wrap gap-1.5 text-[11px] text-slate-600">
                          {lead.targetRegion && (
                            <span className="inline-flex items-center gap-1 bg-slate-100 px-1.5 py-0.5 rounded">
                              <MapPin className="h-3 w-3 text-slate-400" />
                              {lead.targetRegion}
                            </span>
                          )}
                          {budget && (
                            <span className="bg-emerald-50 text-emerald-700 font-medium px-1.5 py-0.5 rounded">
                              {budget}
                            </span>
                          )}
                        </div>
                      )}

                      {sla.state !== 'none' && sla.state !== 'done' && (
                        <div
                          className={`inline-flex items-center gap-1 text-[11px] font-medium px-2 py-0.5 rounded-full ${
                            sla.state === 'breached'
                              ? 'bg-rose-50 text-rose-700 border border-rose-200'
                              : sla.state === 'warning'
                              ? 'bg-amber-50 text-amber-700 border border-amber-200'
                              : 'bg-sky-50 text-sky-700 border border-sky-200'
                          }`}
                        >
                          <Clock className="h-3 w-3" />
                          <span>{sla.label}</span>
                        </div>
                      )}

                      <div className="pt-2 border-t border-slate-100 flex items-center justify-between text-[11px] text-slate-500">
                        <span className="inline-flex items-center gap-1 truncate">
                          <User className="h-3 w-3 text-slate-400 shrink-0" />
                          {lead.assignedBroker ? lead.assignedBroker.fullName : 'Sem corretor'}
                        </span>
                        <span className="text-[10px] text-slate-400 shrink-0">
                          {LEAD_SOURCE_LABELS[lead.source]}
                        </span>
                      </div>
                    </div>
                  );
                })
              )}
            </div>
          </div>
        );
      })}
    </div>
  );
}
