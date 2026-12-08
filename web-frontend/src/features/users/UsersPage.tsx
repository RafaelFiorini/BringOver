import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Edit3, KeyRound, Plus, Shield, Users } from 'lucide-react';
import { ApiError } from '../../api/client';
import type { AccessLevel, AvailabilityStatus, Role, UserResponse } from '../../api/types';
import { useAuth } from '../auth/AuthContext';
import { UserFormModal } from './UserFormModal';
import {
  changeMyPassword,
  fetchPermissionMatrix,
  fetchUsers,
  updateUserAvailability,
  updateUserStatus,
} from './usersApi';

type UsersTab = 'team' | 'profile' | 'matrix';

const ACCESS_BADGE: Record<AccessLevel, string> = {
  FULL: 'bg-emerald-100 text-emerald-800',
  TEAM: 'bg-sky-100 text-sky-800',
  OWN: 'bg-amber-100 text-amber-800',
  READ_ONLY: 'bg-slate-100 text-slate-700',
};

export function UsersPage({ defaultTab }: { defaultTab?: UsersTab }) {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const isSupervisor = user?.role === 'ADMIN' || user?.role === 'MANAGER';
  const isAdmin = user?.role === 'ADMIN';

  const [tab, setTab] = useState<UsersTab>(defaultTab ?? (isSupervisor ? 'team' : 'profile'));
  const [modalOpen, setModalOpen] = useState(false);
  const [editingUser, setEditingUser] = useState<UserResponse | null>(null);

  // Password form
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [pwdMessage, setPwdMessage] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  const usersQuery = useQuery({
    queryKey: ['users'],
    queryFn: fetchUsers,
    enabled: isSupervisor,
  });

  const matrixQuery = useQuery({
    queryKey: ['permission-matrix'],
    queryFn: fetchPermissionMatrix,
    enabled: isAdmin && tab === 'matrix',
  });

  const statusMutation = useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) => updateUserStatus(id, active),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['users'] }),
  });

  const availabilityMutation = useMutation({
    mutationFn: ({ id, availabilityStatus }: { id: number; availabilityStatus: AvailabilityStatus }) =>
      updateUserAvailability(id, availabilityStatus),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['users'] }),
  });

  async function handlePasswordSubmit(e: React.FormEvent) {
    e.preventDefault();
    setPwdMessage(null);
    try {
      await changeMyPassword(currentPassword, newPassword);
      setCurrentPassword('');
      setNewPassword('');
      setPwdMessage({ type: 'ok', text: 'Senha alterada com sucesso!' });
    } catch (err) {
      setPwdMessage({
        type: 'err',
        text: err instanceof ApiError ? err.message : 'Erro ao trocar a senha.',
      });
    }
  }

  const managers = (usersQuery.data ?? []).filter((u) => u.role === 'MANAGER' || u.role === 'ADMIN');

  // Build unique screen list for matrix table
  const matrixScreens = matrixQuery.data?.ADMIN ?? [];

  return (
    <div className="space-y-5 max-w-6xl">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Usuários, Equipes & Permissões</h1>
          <p className="text-sm text-slate-500">
            Gerencie corretores, turnos de expediente, capacidade de leads e controle de acesso RBAC.
          </p>
        </div>

        {isSupervisor && tab === 'team' && (
          <button
            onClick={() => {
              setEditingUser(null);
              setModalOpen(true);
            }}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white text-sm font-semibold shadow-sm"
          >
            <Plus className="h-4 w-4" />
            Novo Usuário
          </button>
        )}
      </div>

      {/* Tabs */}
      <div className="inline-flex flex-wrap gap-1.5 bg-white border border-slate-200 rounded-xl p-1.5 shadow-sm">
        {isSupervisor && (
          <button
            onClick={() => setTab('team')}
            className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg text-xs font-semibold ${
              tab === 'team' ? 'bg-brand-600 text-white' : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            <Users className="h-4 w-4" /> Equipe
          </button>
        )}
        <button
          onClick={() => setTab('profile')}
          className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg text-xs font-semibold ${
            tab === 'profile' ? 'bg-brand-600 text-white' : 'text-slate-600 hover:bg-slate-100'
          }`}
        >
          <KeyRound className="h-4 w-4" /> Meu Perfil & Senha
        </button>
        {isAdmin && (
          <button
            onClick={() => setTab('matrix')}
            className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg text-xs font-semibold ${
              tab === 'matrix' ? 'bg-slate-900 text-white' : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            <Shield className="h-4 w-4" /> Matriz RBAC
          </button>
        )}
      </div>

      {tab === 'team' && isSupervisor && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="bg-slate-50 border-b border-slate-200 text-xs font-semibold text-slate-500 uppercase">
                <tr>
                  <th className="px-4 py-3">Usuário</th>
                  <th className="px-4 py-3">Perfil</th>
                  <th className="px-4 py-3">Disponibilidade</th>
                  <th className="px-4 py-3">Expediente</th>
                  <th className="px-4 py-3">Cap Novos</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Ações</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {(usersQuery.data ?? []).map((u) => (
                  <tr key={u.id} className={u.active ? '' : 'opacity-50 bg-slate-50/50'}>
                    <td className="px-4 py-3">
                      <div className="font-semibold text-slate-900">{u.fullName}</div>
                      <div className="text-xs text-slate-500">
                        {u.email} · <span className="font-mono">{u.phoneE164}</span>
                      </div>
                    </td>
                    <td className="px-4 py-3 text-xs font-semibold text-slate-700">{u.role}</td>
                    <td className="px-4 py-3">
                      <select
                        value={u.availabilityStatus}
                        onChange={(e) =>
                          availabilityMutation.mutate({
                            id: u.id,
                            availabilityStatus: e.target.value as AvailabilityStatus,
                          })
                        }
                        className="text-xs font-semibold px-2 py-1 rounded-lg border border-slate-300 bg-white"
                      >
                        <option value="ONLINE">ONLINE</option>
                        <option value="BUSY">BUSY</option>
                        <option value="OFFLINE">OFFLINE</option>
                      </select>
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600 font-mono">
                      {u.workStartTime && u.workEndTime
                        ? `${u.workStartTime.slice(0, 5)}–${u.workEndTime.slice(0, 5)}`
                        : '24/7'}
                    </td>
                    <td className="px-4 py-3 text-xs font-semibold text-slate-700">
                      {u.maxUncontactedLeads}
                    </td>
                    <td className="px-4 py-3">
                      <button
                        disabled={u.id === user?.id}
                        onClick={() => statusMutation.mutate({ id: u.id, active: !u.active })}
                        className={`text-xs font-semibold px-2.5 py-1 rounded-full border disabled:opacity-40 ${
                          u.active
                            ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                            : 'bg-slate-100 text-slate-600 border-slate-200'
                        }`}
                      >
                        {u.active ? 'Ativo' : 'Inativo'}
                      </button>
                    </td>
                    <td className="px-4 py-3">
                      <button
                        onClick={() => {
                          setEditingUser(u);
                          setModalOpen(true);
                        }}
                        className="inline-flex items-center gap-1 text-xs font-medium text-brand-600 hover:underline"
                      >
                        <Edit3 className="h-3.5 w-3.5" /> Editar
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'profile' && user && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
          <div className="bg-white rounded-xl border border-slate-200 p-6 shadow-sm space-y-3">
            <h2 className="text-base font-bold text-slate-900">Meus Dados</h2>
            <dl className="space-y-2 text-sm">
              <div>
                <dt className="text-xs text-slate-400">Nome</dt>
                <dd className="font-semibold text-slate-900">{user.fullName}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-400">E-mail</dt>
                <dd className="text-slate-700">{user.email}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-400">Telefone</dt>
                <dd className="font-mono text-slate-700">{user.phoneE164}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-400">Perfil / Expediente</dt>
                <dd className="text-slate-700">
                  {user.role} ·{' '}
                  {user.workStartTime && user.workEndTime
                    ? `${user.workStartTime.slice(0, 5)}–${user.workEndTime.slice(0, 5)}`
                    : 'Sem restrição de turno'}
                </dd>
              </div>
            </dl>
          </div>

          <form
            onSubmit={handlePasswordSubmit}
            className="bg-white rounded-xl border border-slate-200 p-6 shadow-sm space-y-4"
          >
            <h2 className="text-base font-bold text-slate-900">Alterar Minha Senha</h2>
            {pwdMessage && (
              <div
                className={`rounded-lg px-3 py-2 text-xs font-medium flex items-center gap-2 ${
                  pwdMessage.type === 'ok'
                    ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                    : 'bg-rose-50 text-rose-700 border border-rose-200'
                }`}
              >
                {pwdMessage.type === 'ok' && <CheckCircle2 className="h-4 w-4" />}
                {pwdMessage.text}
              </div>
            )}
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Senha atual</label>
              <input
                type="password"
                required
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Nova senha (mín. 8 caracteres)
              </label>
              <input
                type="password"
                required
                minLength={8}
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm"
              />
            </div>
            <button
              type="submit"
              className="px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white text-sm font-semibold"
            >
              Atualizar Senha
            </button>
          </form>
        </div>
      )}

      {tab === 'matrix' && isAdmin && (
        <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
          <table className="w-full text-left text-xs">
            <thead className="bg-slate-50 border-b border-slate-200 text-slate-500 uppercase">
              <tr>
                <th className="px-4 py-3">Tela / Módulo</th>
                <th className="px-4 py-3 text-center">ADMIN</th>
                <th className="px-4 py-3 text-center">MANAGER</th>
                <th className="px-4 py-3 text-center">BROKER</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {matrixScreens.map((screen) => (
                <tr key={screen.code}>
                  <td className="px-4 py-3">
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
      )}

      {user && (
        <UserFormModal
          open={modalOpen}
          editingUser={editingUser}
          actorRole={user.role}
          managers={managers}
          onClose={() => setModalOpen(false)}
          onSaved={() => void queryClient.invalidateQueries({ queryKey: ['users'] })}
        />
      )}
    </div>
  );
}
