import { apiFetch } from '../../api/client';
import type { AvailabilityStatus, Role, ScreenPermission, UserResponse } from '../../api/types';

export interface CreateUserPayload {
  fullName: string;
  email: string;
  phoneE164: string;
  password: string;
  role: Role;
  managerId?: number | null;
  maxUncontactedLeads?: number;
  workStartTime?: string | null;
  workEndTime?: string | null;
  workTimezone?: string;
}

export interface UpdateUserPayload {
  fullName?: string;
  phoneE164?: string;
  role?: Role;
  managerId?: number | null;
  clearManager?: boolean;
  maxUncontactedLeads?: number;
  workStartTime?: string | null;
  workEndTime?: string | null;
  workTimezone?: string;
}

export function fetchUsers(): Promise<UserResponse[]> {
  return apiFetch<UserResponse[]>('/api/users');
}

export function createUser(payload: CreateUserPayload): Promise<UserResponse> {
  return apiFetch<UserResponse>('/api/users', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function updateUser(id: number, payload: UpdateUserPayload): Promise<UserResponse> {
  return apiFetch<UserResponse>(`/api/users/${id}`, {
    method: 'PATCH',
    body: JSON.stringify(payload),
  });
}

export function updateUserStatus(id: number, active: boolean): Promise<UserResponse> {
  return apiFetch<UserResponse>(`/api/users/${id}/status`, {
    method: 'PATCH',
    body: JSON.stringify({ active }),
  });
}

export function updateUserAvailability(
  id: number,
  availabilityStatus: AvailabilityStatus
): Promise<UserResponse> {
  return apiFetch<UserResponse>(`/api/users/${id}/availability`, {
    method: 'PATCH',
    body: JSON.stringify({ availabilityStatus }),
  });
}

export function changeMyPassword(currentPassword: string, newPassword: string): Promise<void> {
  return apiFetch<void>('/api/users/me/password', {
    method: 'POST',
    body: JSON.stringify({ currentPassword, newPassword }),
  });
}

export function fetchPermissionMatrix(): Promise<Record<Role, ScreenPermission[]>> {
  return apiFetch<Record<Role, ScreenPermission[]>>('/api/permissions/matrix');
}
