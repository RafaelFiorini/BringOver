export type Role = 'ADMIN' | 'MANAGER' | 'BROKER';
export type AvailabilityStatus = 'ONLINE' | 'OFFLINE' | 'BUSY';

export type LeadStatus =
  | 'NEW'
  | 'CONTACTED'
  | 'QUALIFIED'
  | 'VISIT_SCHEDULED'
  | 'NEGOTIATION'
  | 'WON'
  | 'LOST'
  | 'DORMANT';

export type LeadSource =
  | 'WEB_FORM'
  | 'CSV_IMPORT'
  | 'XML_FEED'
  | 'META_ADS'
  | 'GOOGLE_ADS'
  | 'PORTAL'
  | 'MANUAL';

export type DuplicateStatus = 'NONE' | 'PENDING_REVIEW' | 'CONFIRMED_SAME_HOUSEHOLD' | 'RESOLVED';

export type DuplicateResolution = 'PENDING' | 'SAME_HOUSEHOLD' | 'SAME_PERSON' | 'DIFFERENT_PERSON';

export type InteractionType =
  | 'CREATED'
  | 'ASSIGNED'
  | 'REASSIGNED'
  | 'STATUS_CHANGE'
  | 'CALL'
  | 'WHATSAPP_OUT'
  | 'WHATSAPP_IN'
  | 'NOTE'
  | 'SLA_BREACH'
  | 'DUPLICATE_FLAGGED'
  | 'DUPLICATE_RESOLVED'
  | 'UPDATED';

export interface InteractionItem {
  id: number;
  type: InteractionType;
  description: string;
  metadata: Record<string, unknown> | null;
  actor: UserRef | null;
  createdAt: string;
}

export type DevicePlatform = 'ANDROID' | 'IOS' | 'WEB';

export interface NotificationItem {
  id: number;
  type: string;
  title: string;
  message: string;
  leadId: number | null;
  read: boolean;
  readAt: string | null;
  createdAt: string;
  metadata: Record<string, unknown> | null;
}

export interface NotificationInbox {
  unreadCount: number;
  items: NotificationItem[];
}

export interface DeviceTokenResponse {
  id: number;
  token: string;
  platform: DevicePlatform;
  deviceName: string | null;
  active: boolean;
}

export interface DashboardOverview {
  totalLeads: number;
  unassignedLeads: number;
  pendingDuplicateReviews: number;
  wonLeads: number;
  lostLeads: number;
  conversionRatePercent: number;
  averageFirstContactMinutes: number | null;
  byStatus: Record<LeadStatus, number>;
  bySource: Record<LeadSource, number>;
}

export interface ScreenPermission {
  screenKey: string;
  canView: boolean;
  canEdit: boolean;
}

export interface UserResponse {
  id: number;
  fullName: string;
  email: string;
  phoneE164: string | null;
  role: Role;
  managerId: number | null;
  active: boolean;
  mustChangePassword: boolean;
  availabilityStatus: AvailabilityStatus;
  maxUncontactedLeads: number;
  lastAssignedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface AuthResponse {
  tokenType: string;
  accessToken: string;
  refreshToken: string;
  expiresInMs: number;
  user: UserResponse;
  permissions: ScreenPermission[];
}

export interface UserRef {
  id: number;
  fullName: string;
}

export interface LeadSummary {
  id: number;
  fullName: string;
  phoneE164: string;
  email: string | null;
  source: LeadSource;
  status: LeadStatus;
  campaignName: string | null;
  propertyInterestType: string | null;
  targetRegion: string | null;
  budgetMin: number | null;
  budgetMax: number | null;
  assignedBroker: UserRef | null;
  assignedAt: string | null;
  firstContactAt: string | null;
  lastInteractionAt: string | null;
  slaDeadlineAt: string | null;
  duplicateStatus: DuplicateStatus;
  createdAt: string;
}

export interface DuplicateMatchView {
  matchId: number;
  matchField: 'PHONE' | 'EMAIL';
  relatedLeadId: number;
  relatedLeadName: string;
  relatedLeadStatus: LeadStatus;
  relatedLeadBroker: UserRef | null;
  relatedLeadCreatedAt: string;
  relatedLeadIsOlder: boolean;
  resolution: 'PENDING' | 'SAME_HOUSEHOLD' | 'SAME_PERSON' | 'DIFFERENT_PERSON';
  resolutionNote: string | null;
  resolvedBy: UserRef | null;
  resolvedAt: string | null;
}

export interface DuplicateAlert {
  pendingReview: boolean;
  message: string | null;
  matches: DuplicateMatchView[];
}

export interface LeadDetail {
  lead: LeadSummary;
  duplicateAlert: DuplicateAlert;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CreateLeadPayload {
  fullName: string;
  phone: string;
  email?: string;
  source?: LeadSource;
  targetRegion?: string;
  propertyInterestType?: string;
}

export class ApiError extends Error {
  status: number;
  detail?: string;

  constructor(status: number, message: string, detail?: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.detail = detail;
  }
}
