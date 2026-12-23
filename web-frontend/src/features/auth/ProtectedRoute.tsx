import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { ShieldAlert } from 'lucide-react';
import { useAuth } from './AuthContext';

interface ProtectedRouteProps {
  screenKey?: string;
  children: React.ReactNode;
}

export function ProtectedRoute({ screenKey, children }: ProtectedRouteProps) {
  const { user, loading, hasScreen } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50">
        <div className="h-8 w-8 rounded-full border-2 border-brand-600 border-t-transparent animate-spin" />
      </div>
    );
  }

  if (!user) {
    return <Navigate to="/login" state={{ from: location.pathname }} replace />;
  }

  if (user.mustChangePassword && location.pathname !== '/change-password') {
    return <Navigate to="/change-password" replace />;
  }

  if (screenKey && !hasScreen(screenKey)) {
    return (
      <div className="max-w-lg mx-auto mt-16 bg-white rounded-xl border border-slate-200 p-8 text-center shadow-sm">
        <ShieldAlert className="h-10 w-10 text-amber-500 mx-auto mb-3" />
        <h2 className="text-lg font-semibold text-slate-900">Acesso restrito</h2>
        <p className="text-sm text-slate-500 mt-1">
          Seu perfil (<strong>{user.role}</strong>) não possui permissão para acessar esta tela.
        </p>
      </div>
    );
  }

  return <>{children}</>;
}
