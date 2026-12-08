import React, { useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import {
  BarChart3,
  Building2,
  FileSpreadsheet,
  GitBranch,
  Kanban,
  LogOut,
  Menu,
  Settings,
  Upload,
  Users,
  X,
} from 'lucide-react';
import type { AvailabilityStatus } from '../api/types';
import { useAuth } from '../features/auth/AuthContext';
import { NotificationBell } from '../features/notifications/NotificationBell';

interface NavItem {
  to: string;
  label: string;
  screenKey: string;
  icon: React.ComponentType<{ className?: string }>;
}

const NAV_ITEMS: NavItem[] = [
  { to: '/leads', label: 'Leads & Pipeline', screenKey: 'leads_pipeline', icon: Kanban },
  { to: '/import', label: 'Importar Planilha / XML', screenKey: 'leads_ingestion', icon: Upload },
  { to: '/rules', label: 'Regras & Automações', screenKey: 'routing_rules', icon: GitBranch },
  { to: '/users', label: 'Usuários & Equipes', screenKey: 'users', icon: Users },
  { to: '/dashboard', label: 'Analytics', screenKey: 'analytics', icon: BarChart3 },
  { to: '/reports', label: 'Relatórios', screenKey: 'analytics', icon: FileSpreadsheet },
  { to: '/settings', label: 'Configurações', screenKey: 'settings', icon: Settings },
];

const AVAILABILITY_STYLES: Record<AvailabilityStatus, string> = {
  ONLINE: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  BUSY: 'bg-amber-50 text-amber-700 border-amber-200',
  OFFLINE: 'bg-slate-100 text-slate-600 border-slate-200',
};

const ROLE_LABELS = {
  ADMIN: 'Administrador',
  MANAGER: 'Gerente',
  BROKER: 'Corretor',
} as const;

export function AppLayout() {
  const { user, logout, hasScreen, updateMyAvailability } = useAuth();
  const navigate = useNavigate();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [updatingStatus, setUpdatingStatus] = useState(false);

  const visibleItems = NAV_ITEMS.filter((item) => hasScreen(item.screenKey));

  async function handleAvailabilityChange(next: AvailabilityStatus) {
    setUpdatingStatus(true);
    try {
      await updateMyAvailability(next);
    } finally {
      setUpdatingStatus(false);
    }
  }

  function handleLogout() {
    logout();
    navigate('/login', { replace: true });
  }

  return (
    <div className="min-h-screen flex bg-slate-50">
      {/* Mobile backdrop */}
      {sidebarOpen && (
        <div
          className="fixed inset-0 z-20 bg-slate-900/50 lg:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      {/* Sidebar */}
      <aside
        className={`fixed lg:static inset-y-0 left-0 z-30 w-64 bg-slate-900 text-slate-100 flex flex-col transition-transform duration-200 ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full lg:translate-x-0'
        }`}
      >
        <div className="h-16 px-5 flex items-center justify-between border-b border-slate-800">
          <div className="flex items-center gap-2.5">
            <div className="h-8 w-8 rounded-lg bg-brand-600 flex items-center justify-center">
              <Building2 className="h-4 w-4 text-white" />
            </div>
            <span className="font-bold text-base tracking-tight">BringOver</span>
          </div>
          <button
            onClick={() => setSidebarOpen(false)}
            className="lg:hidden text-slate-400 hover:text-white"
            aria-label="Fechar menu"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <nav className="flex-1 px-3 py-4 space-y-1 overflow-y-auto">
          {visibleItems.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                onClick={() => setSidebarOpen(false)}
                className={({ isActive }) =>
                  `flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium transition-colors ${
                    isActive
                      ? 'bg-brand-600 text-white shadow-sm'
                      : 'text-slate-300 hover:bg-slate-800 hover:text-white'
                  }`
                }
              >
                <Icon className="h-4 w-4 shrink-0" />
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>

        <div className="p-3 border-t border-slate-800">
          <button
            onClick={handleLogout}
            className="w-full flex items-center gap-2.5 px-3 py-2 rounded-lg text-sm text-slate-300 hover:bg-slate-800 hover:text-white transition-colors"
          >
            <LogOut className="h-4 w-4" />
            <span>Sair</span>
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0">
        <header className="h-16 bg-white border-b border-slate-200 px-4 lg:px-6 flex items-center justify-between gap-4 sticky top-0 z-10">
          <button
            onClick={() => setSidebarOpen(true)}
            className="lg:hidden p-2 rounded-lg text-slate-600 hover:bg-slate-100"
            aria-label="Abrir menu"
          >
            <Menu className="h-5 w-5" />
          </button>

          <div className="flex-1" />

          {user && (
            <div className="flex items-center gap-3">
              <NotificationBell />

              <select
                value={user.availabilityStatus}
                disabled={updatingStatus}
                onChange={(e) => void handleAvailabilityChange(e.target.value as AvailabilityStatus)}
                aria-label="Status de disponibilidade"
                className={`text-xs font-semibold px-2.5 py-1.5 rounded-full border cursor-pointer focus:outline-none ${
                  AVAILABILITY_STYLES[user.availabilityStatus]
                }`}
              >
                <option value="ONLINE">● Online</option>
                <option value="BUSY">● Ocupado</option>
                <option value="OFFLINE">● Offline</option>
              </select>

              <div className="text-right hidden sm:block">
                <div className="text-sm font-semibold text-slate-900 leading-tight">{user.fullName}</div>
                <div className="text-xs text-slate-500">{ROLE_LABELS[user.role]}</div>
              </div>
            </div>
          )}
        </header>

        <main className="flex-1 p-4 lg:p-6">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
