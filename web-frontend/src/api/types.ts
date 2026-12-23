export type Role = 'ADMIN' | 'MANAGER' | 'BROKER';
export type AvailabilityStatus = 'ONLINE' | 'BUSY' | 'OFFLINE';
export type AccessLevel = 'FULL' | 'TEAM' | 'OWN' | 'READ_ONLY';

export interface UserResponse {
  id: number;
  fullName: string;
  email: string;
  phoneE164: string;
  role: Role;
  managerId: number | null;
  active: boolean;
  mustChangePassword: boolean;
  availabilityStatus: AvailabilityStatus;
  maxUncontactedLeads: number;
  workStartTime: string | null;
  workEndTime: string | null;
  workTimezone: string;
  lastAssignedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ScreenPermission {
  code: string;
  screenKey: string;
  name: string;
  description: string;
  accessLevel: AccessLevel;
}

export interface AuthResponse {
  tokenType: string;
  accessToken: string;
  refreshToken: string;
  expiresInMs: number;
  user: UserResponse;
  permissions: ScreenPermission[];
}

export interface ProblemDetail {
  title?: string;
  status?: number;
  detail?: string;
  errors?: Record<string, string>;
}
