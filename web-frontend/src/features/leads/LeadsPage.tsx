import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle, Kanban, List, Plus, Search, UserX, X } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { CreateLeadModal } from './CreateLeadModal';
import { LeadsKanbanView } from './LeadsKanbanView';
import { LeadsTableView } from './LeadsTableView';
import {
  changeLeadStatus,
  fetchLeads,
  LEAD_SOURCE_LABELS,
  LEAD_STATUS_META,
  LEAD_STATUS_ORDER,
  type LeadSource,
  type LeadStatus,
  type LeadSummary,
} from './leadsApi';

type ViewMode = 'kanban' | 'table';

export function LeadsPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [viewMode, setViewMode] = useState<ViewMode>('kanban');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<LeadStatus | ''>('');
  const [sourceFilter, setSourceFilter] = useState<LeadSource | ''>('');
  const [onlyDuplicates, setOnlyDuplicates] = useState(false);
  const [onlyUnassigned, setOnlyUnassigned] = useState(false);
  const [page, setPage] = useState(0);
  const [createOpen, setCreateOpen] = useState(false);

  const pageSize = viewMode === 'kanban' ? 100 : 20;

  const { data, isLoading, error } = useQuery({
    queryKey: ['leads', { search, statusFilter, sourceFilter, onlyDuplicates, onlyUnassigned, page, pageSize }],
    queryFn: () =>
      fetchLeads({
        q: search.trim() || undefined,
        status: statusFilter || undefined,
        source: sourceFilter || undefined,
        duplicateStatus: onlyDuplicates ? 'PENDING_REVIEW' : undefined,
        unassigned: onlyUnassigned || undefined,
        page,
        size: pageSize,
      }),
  });

  const statusMutation = useMutation({
    mutationFn: ({ id, status }: { id: number; status: LeadStatus }) => changeLeadStatus(id, status),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['leads'] });
    },
  });

  const hasFilters = Boolean(search || statusFilter || sourceFilter || onlyDuplicates || onlyUnassigned);

  function clearFilters() {
    setSearch('');
    setStatusFilter('');
    setSourceFilter('');
    setOnlyDuplicates(false);
    setOnlyUnassigned(false);
    setPage(0);
  }

  function handleSelectLead(lead: LeadSummary) {
    navigate(`/leads/${lead.id}`);
  }

  return (
    <div className="space-y-4">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Leads & Pipeline</h1>
          <p className="text-sm text-slate-500">
            {data ? `${data.totalElements} lead(s) no seu escopo` : 'Carregando leads...'}
          </p>
        </div>

        <div className="flex items-center gap-2">
          <div className="inline-flex rounded-lg border border-slate-300 bg-white p-0.5">
            <button
              onClick={() => {
                setViewMode('kanban');
                setPage(0);
              }}
              className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs font-semibold transition-colors ${
                viewMode === 'kanban' ? 'bg-brand-600 text-white' : 'text-slate-600 hover:bg-slate-100'
              }`}
            >
              <Kanban className="h-3.5 w-3.5" />
              Kanban
            </button>
            <button
              onClick={() => {
                setViewMode('table');
                setPage(0);
              }}
              className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs font-semibold transition-colors ${
                viewMode === 'table' ? 'bg-brand-600 text-white' : 'text-slate-600 hover:bg-slate-100'
              }`}
            >
              <List className="h-3.5 w-3.5" />
              Lista
            </button>
          </div>

          <button
            onClick={() => setCreateOpen(true)}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white text-sm font-semibold shadow-sm"
          >
            <Plus className="h-4 w-4" />
            Novo Lead
          </button>
        </div>
      </div>

      {/* Filter Bar */}
      <div className="bg-white rounded-xl border border-slate-200 p-3 shadow-sm flex flex-wrap items-center gap-2.5">
        <div className="relative flex-1 min-w-[200px]">
          <Search className="h-4 w-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={search}
            onChange={(e) => {
              setSearch(e.target.value);
              setPage(0);
            }}
            placeholder="Buscar por nome, telefone ou e-mail..."
            className="w-full pl-9 pr-3 py-2 rounded-lg border border-slate-300 text-sm focus:outline-none focus:ring-2 focus:ring-brand-500"
          />
        </div>

        <select
          value={statusFilter}
          onChange={(e) => {
            setStatusFilter(e.target.value as LeadStatus | '');
            setPage(0);
          }}
          className="px-3 py-2 rounded-lg border border-slate-300 text-sm bg-white"
        >
          <option value="">Todos os estágios</option>
          {LEAD_STATUS_ORDER.map((s) => (
            <option key={s} value={s}>
              {LEAD_STATUS_META[s].label}
            </option>
          ))}
        </select>

        <select
          value={sourceFilter}
          onChange={(e) => {
            setSourceFilter(e.target.value as LeadSource | '');
            setPage(0);
          }}
          className="px-3 py-2 rounded-lg border border-slate-300 text-sm bg-white"
        >
          <option value="">Todas as origens</option>
          {(Object.keys(LEAD_SOURCE_LABELS) as LeadSource[]).map((src) => (
            <option key={src} value={src}>
              {LEAD_SOURCE_LABELS[src]}
            </option>
          ))}
        </select>

        <button
          type="button"
          onClick={() => {
            setOnlyDuplicates((v) => !v);
            setPage(0);
          }}
          className={`inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-semibold border transition-colors ${
            onlyDuplicates
              ? 'bg-amber-100 text-amber-900 border-amber-300'
              : 'bg-white text-slate-600 border-slate-300 hover:bg-slate-50'
          }`}
        >
          <AlertTriangle className="h-3.5 w-3.5" />
          Duplicidades
        </button>

        <button
          type="button"
          onClick={() => {
            setOnlyUnassigned((v) => !v);
            setPage(0);
          }}
          className={`inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-semibold border transition-colors ${
            onlyUnassigned
              ? 'bg-slate-800 text-white border-slate-800'
              : 'bg-white text-slate-600 border-slate-300 hover:bg-slate-50'
          }`}
        >
          <UserX className="h-3.5 w-3.5" />
          Sem corretor
        </button>

        {hasFilters && (
          <button
            type="button"
            onClick={clearFilters}
            className="inline-flex items-center gap-1 text-xs text-slate-500 hover:text-slate-800 px-2 py-1"
          >
            <X className="h-3.5 w-3.5" />
            Limpar
          </button>
        )}
      </div>

      {/* Content */}
      {isLoading ? (
        <div className="bg-white rounded-xl border border-slate-200 p-12 text-center text-slate-400 text-sm">
          Carregando leads...
        </div>
      ) : error ? (
        <div className="bg-rose-50 rounded-xl border border-rose-200 p-4 text-rose-700 text-sm">
          Não foi possível carregar os leads.
        </div>
      ) : viewMode === 'kanban' ? (
        <LeadsKanbanView
          leads={data?.content ?? []}
          onSelectLead={handleSelectLead}
          onStatusChange={(id, status) => statusMutation.mutate({ id, status })}
        />
      ) : (
        <LeadsTableView
          leads={data?.content ?? []}
          page={data?.page ?? 0}
          totalPages={data?.totalPages ?? 0}
          totalElements={data?.totalElements ?? 0}
          onPageChange={setPage}
          onSelectLead={handleSelectLead}
          onStatusChange={(id, status) => statusMutation.mutate({ id, status })}
        />
      )}

      <CreateLeadModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={() => void queryClient.invalidateQueries({ queryKey: ['leads'] })}
      />
    </div>
  );
}
