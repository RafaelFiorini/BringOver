import React, { useEffect, useState } from 'react';
import { X } from 'lucide-react';
import { ApiError } from '../../api/client';
import type { Role, UserResponse } from '../../api/types';
import { createUser, updateUser } from './usersApi';

interface UserFormModalProps {
  open: boolean;
  editingUser: UserResponse | null;
  actorRole: Role;
  managers: UserResponse[];
  onClose: () => void;
  onSaved: () => void;
}

export function UserFormModal({
  open,
  editingUser,
  actorRole,
  managers,
  onClose,
  onSaved,
}: UserFormModalProps) {
  const isAdmin = actorRole === 'ADMIN';
  const isEdit = Boolean(editingUser);

  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phoneE164, setPhoneE164] = useState('+55');
  const [password, setPassword] = useState('');
  const [role, setRole] = useState<Role>('BROKER');
  const [managerId, setManagerId] = useState('');
  const [maxUncontactedLeads, setMaxUncontactedLeads] = useState(10);
  const [workStartTime, setWorkStartTime] = useState('09:00');
  const [workEndTime, setWorkEndTime] = useState('18:00');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    setError(null);
    if (editingUser) {
      setFullName(editingUser.fullName);
      setEmail(editingUser.email);
      setPhoneE164(editingUser.phoneE164);
      setPassword('');
      setRole(editingUser.role);
      setManagerId(editingUser.managerId ? String(editingUser.managerId) : '');
      setMaxUncontactedLeads(editingUser.maxUncontactedLeads);
      setWorkStartTime(editingUser.workStartTime ? editingUser.workStartTime.slice(0, 5) : '');
      setWorkEndTime(editingUser.workEndTime ? editingUser.workEndTime.slice(0, 5) : '');
    } else {
      setFullName('');
      setEmail('');
      setPhoneE164('+55');
      setPassword('');
      setRole('BROKER');
      setManagerId('');
      setMaxUncontactedLeads(10);
      setWorkStartTime('09:00');
      setWorkEndTime('18:00');
    }
  }, [open, editingUser]);

  if (!open) return null;

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setSubmitting(true);

    try {
      if (isEdit && editingUser) {
        await updateUser(editingUser.id, {
          fullName: fullName.trim(),
          phoneE164: phoneE164.trim(),
          role: isAdmin ? role : undefined,
          managerId: isAdmin && managerId ? Number(managerId) : undefined,
          clearManager: isAdmin && !managerId && Boolean(editingUser.managerId),
          maxUncontactedLeads: Number(maxUncontactedLeads),
          workStartTime: workStartTime || null,
          workEndTime: workEndTime || null,
        });
      } else {
        await createUser({
          fullName: fullName.trim(),
          email: email.trim(),
          phoneE164: phoneE164.trim(),
          password,
          role: isAdmin ? role : 'BROKER',
          managerId: isAdmin && managerId ? Number(managerId) : undefined,
          maxUncontactedLeads: Number(maxUncontactedLeads),
          workStartTime: workStartTime || null,
          workEndTime: workEndTime || null,
          workTimezone: 'America/Sao_Paulo',
        });
      }
      onSaved();
      onClose();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Erro ao salvar usuário.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4">
      <div className="w-full max-w-lg bg-white rounded-2xl shadow-xl border border-slate-200 overflow-hidden">
        <div className="px-6 py-4 border-b border-slate-100 flex items-center justify-between">
          <h2 className="text-lg font-bold text-slate-900">
            {isEdit ? `Editar ${editingUser?.fullName}` : 'Novo Usuário'}
          </h2>
          <button onClick={onClose} className="p-1.5 rounded-lg text-slate-400 hover:bg-slate-100">
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-6 space-y-4">
          {error && (
            <div className="rounded-lg bg-rose-50 border border-rose-200 px-3 py-2 text-sm text-rose-700">
              {error}
            </div>
          )}

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Nome completo *</label>
            <input
              required
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">E-mail *</label>
              <input
                type="email"
                required
                disabled={isEdit}
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm disabled:bg-slate-100"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Telefone E.164 * (ex.: +5511999998888)
              </label>
              <input
                required
                value={phoneE164}
                onChange={(e) => setPhoneE164(e.target.value)}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm font-mono"
              />
            </div>
          </div>

          {!isEdit && (
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Senha inicial * (mín. 8 caracteres)
              </label>
              <input
                type="password"
                required
                minLength={8}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm"
              />
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Perfil</label>
              <select
                disabled={!isAdmin}
                value={role}
                onChange={(e) => setRole(e.target.value as Role)}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm bg-white disabled:bg-slate-100"
              >
                <option value="BROKER">Corretor</option>
                <option value="MANAGER">Gerente</option>
                <option value="ADMIN">Admin</option>
              </select>
            </div>

            {isAdmin && (
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1">Gerente</label>
                <select
                  value={managerId}
                  onChange={(e) => setManagerId(e.target.value)}
                  className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm bg-white"
                >
                  <option value="">(Nenhum)</option>
                  {managers.map((m) => (
                    <option key={m.id} value={m.id}>
                      {m.fullName}
                    </option>
                  ))}
                </select>
              </div>
            )}

            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Cap de Leads Novos
              </label>
              <input
                type="number"
                min={0}
                max={1000}
                value={maxUncontactedLeads}
                onChange={(e) => setMaxUncontactedLeads(Number(e.target.value))}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm"
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Início do Expediente
              </label>
              <input
                type="time"
                value={workStartTime}
                onChange={(e) => setWorkStartTime(e.target.value)}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Fim do Expediente
              </label>
              <input
                type="time"
                value={workEndTime}
                onChange={(e) => setWorkEndTime(e.target.value)}
                className="w-full px-3 py-2 rounded-lg border border-slate-300 text-sm"
              />
            </div>
          </div>

          <div className="flex justify-end gap-2 pt-3 border-t border-slate-100">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2 rounded-lg border border-slate-300 text-slate-700 text-sm font-medium"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="px-5 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 disabled:opacity-50 text-white text-sm font-semibold"
            >
              {submitting ? 'Salvando...' : 'Salvar'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
