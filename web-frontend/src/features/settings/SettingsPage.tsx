import React, { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Clock, Copy, Shield, Webhook } from 'lucide-react';
import { apiFetch, ApiError } from '../../api/client';
import type { AccessLevel, Role } from '../../api/types';
import { useAuth } from '../auth/AuthContext';
import { fetchPermissionMatrix } from '../users/usersApi';

interface PlatformSettings {
  routingWindowStart: string;
  routingWindowEnd: string;
  routingTimezone: string;
  allowAfterHoursIfOnline: boolean;
  defaultSlaMinutes: number;
  updatedAt: string;
}

const ACCESS_BADGE: Record<AccessLevel, string> = {
  FULL: 'bg-emerald-100 text-emerald-800',
  TEAM: 'bg-sky-100 text-sky-800',
  OWN: 'bg-amber-100 text-amber-800',
  READ_ONLY: 'bg-slate-100 text-slate-700',
};

export function SettingsPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const isAdmin = user?.role === 'ADMIN';

  const [start, setStart] = useState('07:00');
  const [end, setEnd] = useState('20:00');
  const [timezone, setTimezone] = useState('America/Sao_Paulo');
  const [allowAfterHours, setAllowAfterHours] = useState(true);
  const [defaultSla, setDefaultSla] = useState(60);
  const [feedback, setFeedback] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);
  const [copiedUrl, setCopiedUrl] = useState<string | null>(null);

  const settingsQuery = useQuery({
    queryKey: ['platform-settings'],
    queryFn: () => apiFetch<PlatformSettings>('/api/settings'),
  });

  const matrixQuery = useQuery({
    queryKey: ['permission-matrix'],
    queryFn: fetchPermissionMatrix,
    enabled: isAdmin,
  });

  useEffect(() => {
    if (!settingsQuery.data) return;
    setStart(settingsQuery.data.routingWindowStart.slice(0, 5));
    setEnd(settingsQuery.data.routingWindowEnd.slice(0, 5));
    setTimezone(settingsQuery.data.routingTimezone);
    setAllowAfterHours(settingsQuery.data.allowAfterHoursIfOnline);
    setDefaultSla(settingsQuery.data.defaultSlaMinutes);
  }, [settingsQuery.data]);

  const saveMutation = useMutation({
    mutationFn: () =>
      apiFetch<PlatformSettings>('/api/settings', {
        method: 'PATCH',
        body: JSON.stringify({
          routingWindowStart: start,
          routingWindowEnd: end,
          routingTimezone: timezone,
          allowAfterHoursIfOnline: allowAfterHours,
          defaultSlaMinutes: Number(defaultSla),
        }),
      }),
    onSuccess: () => {
      setFeedback({ type: 'ok', text: 'Configurações da plataforma salvas com sucesso!' });
      void queryClient.invalidateQueries({ queryKey: ['platform-settings'] });
    },
    onError: (err) => {
      setFeedback({
        type: 'err',
        text: err instanceof ApiError ? err.message : 'Erro ao salvar configurações.',
      });
    },
  });

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setFeedback(null);
    saveMutation.mutate();
  }

  const origin = window.location.origin;
  const webhooks = [
    { label: 'Formulário Web Público (Header X-API-Key)', method: 'POST', url: `${origin}/api/public/leads/web-form` },
    { label: 'Meta Lead Ads Webhook', method: 'GET/POST', url: `${origin}/api/webhooks/meta/leads` },
    { label: 'WhatsApp Cloud API Webhook', method: 'GET/POST', url: `${origin}/api/webhooks/meta/whatsapp` },
    { label: 'Google Ads Lead Form Webhook', method: 'POST', url: `${origin}/api/webhooks/google-ads` },
  ];

  function copyUrl(url: string) {
    void navigator.clipboard.writeText(url);
    setCopiedUrl(url);
    setTimeout(() => setCopiedUrl((cur) => (cur === url ? null : cur)), 2000);
  }

  const matrixScreens = matrixQuery.data?.ADMIN ?? [];

  return (
    <div className="space-y-6 max-w-5xl">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Configurações da Plataforma</h1>
        <p className="text-sm text-slate-500">
          Horário global de disparo e roteamento de leads, política de fila fora do expediente, webhooks e matriz RBAC.
        </p>
      </div>

      {/* Platform Routing Window */}
      <form
        onSubmit={handleSubmit}
        className="bg-white rounded-xl border border-slate-200 p-6 shadow-sm space-y-5"
      >
        <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
          <Clock className="h-5 w-5 text-brand-600" />
          <div>
            <h2 className="text-base font-bold text-slate-900">Janela Global de Roteamento & Fila</h2>
            <p className="text-xs text-slate-500">
              Define o horário em que a plataforma distribui leads automaticamente e o comportamento fora desse horário.
            </p>
          </div>
        </div>

        {feedback && (
          <div
            className={`rounded-lg px-3.5 py-2.5 text-xs font-medium flex items-center gap-2 ${
              feedback.type === 'ok'
                ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                : 'bg-rose-50 text-rose-700 border border-rose-200'
            }`}
          >
            {feedback.type === 'ok' && <CheckCircle2 className="h-4 w-4" />}
            {feedback.text}
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-4 gap-4">
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Início da janela</label>
            <input
              type="time"
              required
              disabled={!isAdmin}
              value={start}
              onChange={(e) => setStart(e.target.value)}
              className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm disabled:bg-slate-100"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Fim da janela</label>
            <input
              type="time"
              required
              disabled={!isAdmin}
              value={end}
              onChange={(e) => setEnd(e.target.value)}
              className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm disabled:bg-slate-100"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Fuso horário</label>
            <select
              disabled={!isAdmin}
              value={timezone}
              onChange={(e) => setTimezone(e.target.value)}
              className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm bg-white disabled:bg-slate-100"
            >
              <option value="America/Sao_Paulo">Brasília (America/Sao_Paulo)</option>
              <option value="America/Fortaleza">Nordeste (America/Fortaleza)</option>
              <option value="America/Manaus">Manaus (America/Manaus)</option>
              <option value="America/Cuiaba">Cuiabá (America/Cuiaba)</option>
            </select>
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">SLA padrão (minutos)</label>
            <input
              type="number"
              min={1}
              max={1440}
              required
              disabled={!isAdmin}
              value={defaultSla}
              onChange={(e) => setDefaultSla(Number(e.target.value))}
              className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm disabled:bg-slate-100"
            />
          </div>
        </div>

        <label className="flex items-start gap-2.5 p-3.5 rounded-xl bg-slate-50 border border-slate-200 cursor-pointer">
          <input
            type="checkbox"
            disabled={!isAdmin}
            checked={allowAfterHours}
            onChange={(e) => setAllowAfterHours(e.target.checked)}
            className="mt-0.5 rounded border-slate-300"
          />
          <div className="text-xs text-slate-700">
            <span className="font-semibold text-slate-900 block">
              Fora da janela, disparar somente se houver corretor ONLINE
            </span>
            Se marcado, leads recebidos fora de <strong>{start}–{end}</strong> verificam se há algum corretor{' '}
            <strong>ONLINE</strong>; caso contrário, ficam represados na fila e são distribuídos automaticamente na
            próxima janela. Se desmarcado, todos os leads fora da janela ficam represados até {start}.
          </div>
        </label>

        {isAdmin && (
          <div className="flex justify-end">
            <button
              type="submit"
              disabled={saveMutation.isPending}
              className="px-5 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 disabled:opacity-50 text-white text-sm font-semibold"
            >
              {saveMutation.isPending ? 'Salvando...' : 'Salvar Configurações'}
            </button>
          </div>
        )}
      </form>

      {/* Webhooks & Integration Endpoints */}
      <div className="bg-white rounded-xl border border-slate-200 p-6 shadow-sm space-y-4">
        <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
          <Webhook className="h-5 w-5 text-brand-600" />
          <div>
            <h2 className="text-base font-bold text-slate-900">Endpoints de Integração & Webhooks</h2>
            <p className="text-xs text-slate-500">
              URLs para configurar formulários do site, Meta Lead Ads, WhatsApp Cloud API e Google Ads.
            </p>
          </div>
        </div>

        <div className="divide-y divide-slate-100">
          {webhooks.map((w) => (
            <div key={w.url} className="py-2.5 flex flex-wrap items-center justify-between gap-2">
              <div>
                <div className="text-xs font-semibold text-slate-800">{w.label}</div>
                <div className="text-xs font-mono text-slate-500 mt-0.5">
                  <span className="font-bold text-brand-700 mr-1.5">{w.method}</span>
                  {w.url}
                </div>
              </div>
              <button
                type="button"
                onClick={() => copyUrl(w.url)}
                className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-slate-300 text-xs font-medium text-slate-700 hover:bg-slate-50"
              >
                <Copy className="h-3.5 w-3.5" />
                {copiedUrl === w.url ? 'Copiado!' : 'Copiar'}
              </button>
            </div>
          ))}
        </div>
      </div>

      {/* RBAC Permission Matrix (ADMIN only) */}
      {isAdmin && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-slate-100 flex items-center gap-2">
            <Shield className="h-5 w-5 text-slate-700" />
            <div>
              <h2 className="text-base font-bold text-slate-900">Matriz de Permissões por Tela (RBAC)</h2>
              <p className="text-xs text-slate-500">Permissões ativas vinculadas a cada perfil pelo DataSeeder.</p>
            </div>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="bg-slate-50 border-b border-slate-200 text-slate-500 uppercase">
                <tr>
                  <th className="px-5 py-3">Tela / Módulo</th>
                  <th className="px-4 py-3 text-center">ADMIN</th>
                  <th className="px-4 py-3 text-center">MANAGER</th>
                  <th className="px-4 py-3 text-center">BROKER</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {matrixScreens.map((screen) => (
                  <tr key={screen.code}>
                    <td className="px-5 py-3">
                      <div className="font-semibold text-slate-900">{screen.name}</div>
                      <div className="text-[11px] text-slate-500">{screen.description}</div>
                    </td>
                    {(['ADMIN', 'MANAGER', 'BROKER'] as Role[]).map((r) => {
                      const match = matrixQuery.data?.[r]?.find((p) => p.code === screen.code);
                      return (
                        <td key={r} className="px-4 py-3 text-center">
                          {match ? (
                            <span
                              className={`inline-block px-2 py-0.5 rounded-full font-semibold ${
                                ACCESS_BADGE[match.accessLevel]
                              }`}
                            >
                              {match.accessLevel}
                            </span>
                          ) : (
                            <span className="text-slate-300 font-semibold">—</span>
                          )}
                        </td>
                      );
                    })}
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
