import { useEffect, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Bell, X } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { tokenStorage } from '../../api/client';
import { useAuth } from '../auth/AuthContext';

interface LiveNotification {
  type: string;
  title: string;
  message: string;
  leadId: number | null;
  createdAt: string;
}

export function NotificationBell() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [open, setOpen] = useState(false);
  const [items, setItems] = useState<LiveNotification[]>([]);
  const [unread, setUnread] = useState(0);
  const [toast, setToast] = useState<LiveNotification | null>(null);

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
            const dataLine = block
              .split('\n')
              .find((l) => l.startsWith('data:'));
            if (!dataLine) continue;
            const raw = dataLine.slice(5).trim();
            if (!raw || raw === 'ok') continue;
            try {
              const parsed = JSON.parse(raw) as LiveNotification;
              setItems((prev) => [parsed, ...prev].slice(0, 20));
              setUnread((u) => u + 1);
              setToast(parsed);
              void queryClient.invalidateQueries({ queryKey: ['leads'] });
              setTimeout(() => setToast((cur) => (cur === parsed ? null : cur)), 6000);
            } catch {
              // ignore heartbeat/non-JSON events
            }
          }
        }
      } catch {
        // connection closed on unmount or network hiccup
      }
    }

    void connect();
    return () => controller.abort();
  }, [user, queryClient]);

  return (
    <>
      <div className="relative">
        <button
          type="button"
          onClick={() => {
            setOpen((v) => !v);
            setUnread(0);
          }}
          aria-label="Notificações"
          className="relative p-2 rounded-lg text-slate-600 hover:bg-slate-100"
        >
          <Bell className="h-5 w-5" />
          {unread > 0 && (
            <span className="absolute -top-0.5 -right-0.5 h-4 min-w-[16px] px-1 rounded-full bg-rose-600 text-white text-[10px] font-bold flex items-center justify-center">
              {unread}
            </span>
          )}
        </button>

        {open && (
          <div className="absolute right-0 mt-2 w-80 bg-white rounded-xl border border-slate-200 shadow-xl z-40 overflow-hidden">
            <div className="px-4 py-2.5 border-b border-slate-100 flex items-center justify-between">
              <span className="text-xs font-bold text-slate-900">Notificações em tempo real</span>
              <button onClick={() => setOpen(false)} className="text-slate-400 hover:text-slate-600">
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="max-h-72 overflow-y-auto divide-y divide-slate-100">
              {items.length === 0 ? (
                <p className="p-4 text-xs text-slate-400 text-center">Nenhuma notificação recente.</p>
              ) : (
                items.map((n, i) => (
                  <button
                    key={i}
                    onClick={() => {
                      setOpen(false);
                      if (n.leadId) navigate(`/leads/${n.leadId}`);
                    }}
                    className="w-full text-left px-4 py-3 hover:bg-slate-50 transition-colors"
                  >
                    <div className="text-xs font-semibold text-slate-900">{n.title}</div>
                    <div className="text-xs text-slate-500 mt-0.5">{n.message}</div>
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
              if (toast.leadId) navigate(`/leads/${toast.leadId}`);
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
