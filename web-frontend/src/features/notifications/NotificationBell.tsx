import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, CheckCheck, X } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { apiFetch, tokenStorage } from '../../api/client';
import { useAuth } from '../auth/AuthContext';

interface NotificationItem {
  id: number;
  type: string;
  title: string;
  message: string;
  leadId: number | null;
  read: boolean;
  createdAt: string;
}

interface NotificationInbox {
  unreadCount: number;
  items: NotificationItem[];
}

export function NotificationBell() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [open, setOpen] = useState(false);
  const [toast, setToast] = useState<NotificationItem | null>(null);

  const inboxQuery = useQuery({
    queryKey: ['notifications-inbox'],
    queryFn: () => apiFetch<NotificationInbox>('/api/notifications?limit=30'),
    enabled: Boolean(user),
  });

  const markReadMutation = useMutation({
    mutationFn: (id: number) => apiFetch<NotificationItem>(`/api/notifications/${id}/read`, { method: 'PATCH' }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['notifications-inbox'] }),
  });

  const markAllReadMutation = useMutation({
    mutationFn: () => apiFetch('/api/notifications/read-all', { method: 'POST' }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['notifications-inbox'] }),
  });

  useEffect(() => {
    const token = tokenStorage.getAccess();
    if (!user || !token) return;

    const controller = new AbortController();

    async function connect() {
      try {
        const res = await fetch('/api/notifications/stream', {
          headers: { Authorization: `Bearer ${token}` },
          signal: controller.signal,
        });
        if (!res.ok || !res.body) return;

        const reader = res.body.getReader();
        const decoder = new TextDecoder();
        let buffer = '';

        while (true) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += decoder.decode(value, { stream: true });

          const blocks = buffer.split('\n\n');
          buffer = blocks.pop() ?? '';

          for (const block of blocks) {
            const dataLine = block.split('\n').find((l) => l.startsWith('data:'));
            if (!dataLine) continue;
            const raw = dataLine.slice(5).trim();
            if (!raw || raw === 'ok') continue;
            try {
              const parsed = JSON.parse(raw) as NotificationItem;
              setToast(parsed);
              void queryClient.invalidateQueries({ queryKey: ['notifications-inbox'] });
              void queryClient.invalidateQueries({ queryKey: ['leads'] });
              setTimeout(() => setToast((cur) => (cur?.id === parsed.id ? null : cur)), 6000);
            } catch {
              // ignore heartbeat/non-JSON events
            }
          }
        }
      } catch {
        // connection closed on unmount
      }
    }

    void connect();
    return () => controller.abort();
  }, [user, queryClient]);

  const unread = inboxQuery.data?.unreadCount ?? 0;
  const items = inboxQuery.data?.items ?? [];

  function handleOpenItem(item: NotificationItem) {
    setOpen(false);
    if (!item.read) {
      markReadMutation.mutate(item.id);
    }
    if (item.leadId) {
      navigate(`/leads/${item.leadId}`);
    }
  }

  return (
    <>
      <div className="relative">
        <button
          type="button"
          onClick={() => setOpen((v) => !v)}
          aria-label="Notificações"
          className="relative p-2 rounded-lg text-slate-600 hover:bg-slate-100"
        >
          <Bell className="h-5 w-5" />
          {unread > 0 && (
            <span className="absolute -top-0.5 -right-0.5 h-4 min-w-[16px] px-1 rounded-full bg-rose-600 text-white text-[10px] font-bold flex items-center justify-center">
              {unread > 99 ? '99+' : unread}
            </span>
          )}
        </button>

        {open && (
          <div className="absolute right-0 mt-2 w-80 sm:w-96 bg-white rounded-xl border border-slate-200 shadow-xl z-40 overflow-hidden">
            <div className="px-4 py-2.5 border-b border-slate-100 flex items-center justify-between gap-2">
              <span className="text-xs font-bold text-slate-900">
                Notificações {unread > 0 ? `(${unread})` : ''}
              </span>
              <div className="flex items-center gap-2">
                {unread > 0 && (
                  <button
                    type="button"
                    onClick={() => markAllReadMutation.mutate()}
                    className="inline-flex items-center gap-1 text-[11px] font-medium text-brand-600 hover:underline"
                  >
                    <CheckCheck className="h-3.5 w-3.5" />
                    Marcar lidas
                  </button>
                )}
                <button onClick={() => setOpen(false)} className="text-slate-400 hover:text-slate-600">
                  <X className="h-4 w-4" />
                </button>
              </div>
            </div>
            <div className="max-h-80 overflow-y-auto divide-y divide-slate-100">
              {items.length === 0 ? (
                <p className="p-5 text-xs text-slate-400 text-center">Nenhuma notificação ainda.</p>
              ) : (
                items.map((n) => (
                  <button
                    key={n.id}
                    onClick={() => handleOpenItem(n)}
                    className={`w-full text-left px-4 py-3 hover:bg-slate-50 transition-colors flex items-start gap-2.5 ${
                      n.read ? 'opacity-70' : 'bg-brand-50/30'
                    }`}
                  >
                    <span
                      className={`h-2 w-2 rounded-full mt-1.5 shrink-0 ${
                        n.read ? 'bg-slate-300' : 'bg-brand-600'
                      }`}
                    />
                    <div className="flex-1 min-w-0">
                      <div className="text-xs font-semibold text-slate-900">{n.title}</div>
                      <div className="text-xs text-slate-600 mt-0.5">{n.message}</div>
                      <div className="text-[10px] text-slate-400 mt-1">
                        {new Date(n.createdAt).toLocaleString('pt-BR')}
                      </div>
                    </div>
                  </button>
                ))
              )}
            </div>
          </div>
        )}
      </div>

      {/* Live Toast */}
      {toast && (
        <div className="fixed bottom-4 right-4 z-50 w-80 bg-slate-900 text-white rounded-xl shadow-2xl p-4 border border-slate-700 flex items-start gap-3">
          <Bell className="h-4 w-4 text-brand-500 shrink-0 mt-0.5" />
          <div
            className="flex-1 cursor-pointer"
            onClick={() => {
              handleOpenItem(toast);
              setToast(null);
            }}
          >
            <div className="text-xs font-bold">{toast.title}</div>
            <div className="text-xs text-slate-300 mt-0.5">{toast.message}</div>
          </div>
          <button onClick={() => setToast(null)} className="text-slate-400 hover:text-white">
            <X className="h-4 w-4" />
          </button>
        </div>
      )}
    </>
  );
}
