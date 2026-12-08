import { useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertTriangle, CheckCircle2, ExternalLink, Users } from 'lucide-react';
import {
  LEAD_STATUS_META,
  type DuplicateAlert,
  type DuplicateResolution,
} from './leadsApi';

interface DuplicateAlertBannerProps {
  alert: DuplicateAlert;
  resolving: boolean;
  onResolve: (matchId: number, resolution: Exclude<DuplicateResolution, 'PENDING'>, note?: string) => void;
}

const RESOLUTION_LABELS: Record<DuplicateResolution, string> = {
  PENDING: 'Pendente de revisão',
  SAME_HOUSEHOLD: 'Mesmo Casal / Família',
  SAME_PERSON: 'Mesma Pessoa',
  DIFFERENT_PERSON: 'Pessoas Diferentes',
};

export function DuplicateAlertBanner({ alert, resolving, onResolve }: DuplicateAlertBannerProps) {
  const [notesByMatch, setNotesByMatch] = useState<Record<number, string>>({});

  if (alert.matches.length === 0) {
    return null;
  }

  return (
    <div
      className={`rounded-xl border p-4 shadow-sm space-y-3 ${
        alert.pendingReview
          ? 'bg-amber-50 border-amber-300 text-amber-950'
          : 'bg-slate-50 border-slate-200 text-slate-800'
      }`}
    >
      <div className="flex items-start gap-3">
        {alert.pendingReview ? (
          <AlertTriangle className="h-5 w-5 text-amber-600 shrink-0 mt-0.5" />
        ) : (
          <CheckCircle2 className="h-5 w-5 text-emerald-600 shrink-0 mt-0.5" />
        )}
        <div className="flex-1 min-w-0">
          <h3 className="text-sm font-bold">
            {alert.pendingReview
              ? 'Possível duplicidade detectada — revise antes de iniciar o atendimento'
              : 'Vínculos de duplicidade revisados'}
          </h3>
          {alert.message && <p className="text-xs mt-0.5 opacity-90">{alert.message}</p>}
        </div>
      </div>

      <div className="space-y-2.5">
        {alert.matches.map((match) => {
          const statusMeta = LEAD_STATUS_META[match.relatedLeadStatus];
          const fieldLabel = match.matchField === 'PHONE' ? 'Mesmo telefone' : 'Mesmo e-mail';
          const noteValue = notesByMatch[match.matchId] ?? '';

          return (
            <div
              key={match.matchId}
              className="bg-white rounded-lg border border-slate-200 p-3 space-y-2.5"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-2 text-sm">
                  <span className="inline-flex items-center gap-1 text-xs font-semibold px-2 py-0.5 rounded bg-amber-100 text-amber-800">
                    <Users className="h-3 w-3" />
                    {fieldLabel}
                  </span>
                  <Link
                    to={`/leads/${match.relatedLeadId}`}
                    className="font-semibold text-brand-700 hover:underline inline-flex items-center gap-1"
                  >
                    {match.relatedLeadName} (#{match.relatedLeadId})
                    <ExternalLink className="h-3.5 w-3.5" />
                  </Link>
                  <span className={`text-[11px] font-semibold px-2 py-0.5 rounded-full border ${statusMeta.badge}`}>
                    {statusMeta.label}
                  </span>
                </div>

                <div className="text-xs text-slate-500">
                  {match.relatedLeadBroker
                    ? `Corretor: ${match.relatedLeadBroker.fullName}`
                    : 'Sem corretor'}{' '}
                  · {new Date(match.relatedLeadCreatedAt).toLocaleDateString('pt-BR')}
                </div>
              </div>

              {match.resolution === 'PENDING' ? (
                <div className="flex flex-col sm:flex-row sm:items-center gap-2 pt-1 border-t border-slate-100">
                  <input
                    type="text"
                    value={noteValue}
                    onChange={(e) =>
                      setNotesByMatch((prev) => ({ ...prev, [match.matchId]: e.target.value }))
                    }
                    placeholder="Observação opcional (ex.: Esposa do João)"
                    className="flex-1 px-2.5 py-1.5 rounded-lg border border-slate-300 text-xs focus:outline-none focus:ring-2 focus:ring-brand-500"
                  />
                  <div className="flex flex-wrap gap-1.5">
                    <button
                      type="button"
                      disabled={resolving}
                      onClick={() => onResolve(match.matchId, 'SAME_HOUSEHOLD', noteValue)}
                      className="px-2.5 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-700 disabled:opacity-50 text-white text-xs font-semibold"
                    >
                      Mesmo Casal / Família
                    </button>
                    <button
                      type="button"
                      disabled={resolving}
                      onClick={() => onResolve(match.matchId, 'SAME_PERSON', noteValue)}
                      className="px-2.5 py-1.5 rounded-lg bg-brand-600 hover:bg-brand-700 disabled:opacity-50 text-white text-xs font-semibold"
                    >
                      Mesma Pessoa
                    </button>
                    <button
                      type="button"
                      disabled={resolving}
                      onClick={() => onResolve(match.matchId, 'DIFFERENT_PERSON', noteValue)}
                      className="px-2.5 py-1.5 rounded-lg bg-slate-200 hover:bg-slate-300 disabled:opacity-50 text-slate-800 text-xs font-semibold"
                    >
                      Pessoas Diferentes
                    </button>
                  </div>
                </div>
              ) : (
                <div className="flex flex-wrap items-center gap-2 text-xs text-slate-600 pt-1 border-t border-slate-100">
                  <span className="font-semibold text-emerald-700">
                    Classificado como: {RESOLUTION_LABELS[match.resolution]}
                  </span>
                  {match.resolutionNote && <span>· "{match.resolutionNote}"</span>}
                  {match.resolvedBy && <span>· por {match.resolvedBy.fullName}</span>}
                </div>
              )}
            </div>
          );
        })}
      </div>
    </div>
  );
}
