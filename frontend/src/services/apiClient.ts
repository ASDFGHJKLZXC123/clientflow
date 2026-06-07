export interface HealthResponse {
  status: string;
  service: string;
}

/** Authorization role of a user. Mirrors the backend {@code UserRole} enum. */
export type UserRole =
  | 'PLATFORM_ADMIN'
  | 'COMPANY_MANAGER'
  | 'STAFF'
  | 'CLIENT_USER';

/**
 * Safe, public-facing view of a user returned by the login/me/roster endpoints.
 * Never carries credential material.
 */
export interface AuthUserProfile {
  id: string;
  email: string;
  fullName: string;
  role: UserRole;
  organizationId: string;
  organizationName: string;
}

/** Successful payload from POST /api/auth/login. */
export interface LoginResponse {
  token: string;
  tokenType: string;
  expiresInSeconds: number;
  user: AuthUserProfile;
}

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '';

function buildUrl(path: string): string {
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  return `${API_BASE_URL}${normalizedPath}`;
}

/**
 * Error thrown when the API returns a non-2xx response. Carries the HTTP status
 * so callers can branch on it (e.g. treat 401 as "session expired").
 */
export class ApiError extends Error {
  readonly status: number;

  constructor(status: number, message: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

interface RequestOptions {
  method?: string;
  /** JSON-serializable body; sets the Content-Type header when present. */
  body?: unknown;
  /** Bearer token attached to the Authorization header when present. */
  token?: string;
}

/**
 * Pulls a human-readable message off a failed response. The backend returns an
 * ApiError shape ({ message, ... }); fall back to the status when the body is
 * missing or not JSON.
 */
async function extractErrorMessage(response: Response): Promise<string> {
  try {
    const data = (await response.json()) as { message?: unknown };
    if (typeof data?.message === 'string' && data.message.trim().length > 0) {
      return data.message;
    }
  } catch {
    // Body was empty or not JSON; fall through to the generic message.
  }
  return `Request failed with status ${response.status}`;
}

/**
 * Shared fetch helper: serializes JSON bodies, attaches the bearer token, and
 * turns non-2xx responses into a typed {@link ApiError}. Returns the parsed JSON
 * body for successful responses.
 */
async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, token } = options;

  const headers: Record<string, string> = {};
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  const response = await fetch(buildUrl(path), {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  if (!response.ok) {
    throw new ApiError(response.status, await extractErrorMessage(response));
  }

  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export type TicketSlaStatus =
  | 'ON_TRACK'
  | 'DUE_SOON'
  | 'OVERDUE'
  | 'PAUSED_WAITING_ON_CLIENT'
  | 'RESOLVED';

export type TicketCategory =
  | 'BUG'
  | 'FEATURE_REQUEST'
  | 'BILLING'
  | 'SUPPORT'
  | 'ONBOARDING'
  | 'GENERAL';

export type TicketPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';

export type TicketStatus =
  | 'NEW'
  | 'TRIAGED'
  | 'ASSIGNED'
  | 'IN_PROGRESS'
  | 'WAITING_ON_CLIENT'
  | 'BLOCKED'
  | 'READY_FOR_REVIEW'
  | 'RESOLVED'
  | 'CLOSED';

export interface TicketResponse {
  id: string;
  organizationId: string;
  organizationName: string;
  clientId: string;
  clientName: string;
  clientEmail: string;
  assigneeId: string | null;
  assigneeName: string | null;
  assigneeEmail: string | null;
  title: string;
  description: string | null;
  category: TicketCategory;
  priority: TicketPriority;
  status: TicketStatus;
  createdAt: string;
  updatedAt: string;
  slaStatus: TicketSlaStatus | null;
  firstResponseDueAt: string | null;
  resolutionDueAt: string | null;
}

export interface CreateTicketRequest {
  title: string;
  description?: string;
  category: TicketCategory;
  priority: TicketPriority;
}

export const apiClient = {
  /** GET /api/health — public liveness contract polled by the Status page. */
  getHealth(): Promise<HealthResponse> {
    return request<HealthResponse>('/api/health');
  },

  /** POST /api/auth/login — exchanges credentials for a token + profile. */
  login(email: string, password: string): Promise<LoginResponse> {
    return request<LoginResponse>('/api/auth/login', {
      method: 'POST',
      body: { email, password },
    });
  },

  /** GET /api/auth/me — resolves the profile behind a bearer token. */
  getMe(token: string): Promise<AuthUserProfile> {
    return request<AuthUserProfile>('/api/auth/me', { token });
  },

  /** GET /api/organizations/{id}/users — same-org user roster (role-scoped). */
  getOrganizationUsers(
    organizationId: string,
    token: string,
  ): Promise<AuthUserProfile[]> {
    return request<AuthUserProfile[]>(
      `/api/organizations/${organizationId}/users`,
      { token },
    );
  },

  /** GET /api/tickets — list tickets visible to the current user's role. */
  listTickets(token: string): Promise<TicketResponse[]> {
    return request<TicketResponse[]>('/api/tickets', { token });
  },

  /** POST /api/tickets — create a new ticket. */
  createTicket(body: CreateTicketRequest, token: string): Promise<TicketResponse> {
    return request<TicketResponse>('/api/tickets', { method: 'POST', body, token });
  },

  /** GET /api/tickets/{id} — fetch a single ticket. */
  getTicket(id: string, token: string): Promise<TicketResponse> {
    return request<TicketResponse>(`/api/tickets/${id}`, { token });
  },

  /** POST /api/tickets/{id}/assign — assign ticket to a staff member. */
  assignTicket(id: string, assigneeId: string, token: string): Promise<TicketResponse> {
    return request<TicketResponse>(`/api/tickets/${id}/assign`, {
      method: 'POST',
      body: { assigneeId },
      token,
    });
  },

  /** POST /api/tickets/{id}/status — transition ticket status. */
  transitionTicketStatus(id: string, status: TicketStatus, token: string): Promise<TicketResponse> {
    return request<TicketResponse>(`/api/tickets/${id}/status`, {
      method: 'POST',
      body: { status },
      token,
    });
  },

  /** GET /api/tickets/{id}/comments — list all comments visible to the caller. */
  listTicketComments(ticketId: string, token: string): Promise<CommentResponse[]> {
    return request<CommentResponse[]>(`/api/tickets/${ticketId}/comments`, { token });
  },

  /** POST /api/tickets/{id}/comments — create a comment. */
  createTicketComment(
    ticketId: string,
    body: CreateCommentRequest,
    token: string,
  ): Promise<CommentResponse> {
    return request<CommentResponse>(`/api/tickets/${ticketId}/comments`, {
      method: 'POST',
      body,
      token,
    });
  },

  /** GET /api/dashboard/summary — aggregate metric cards. */
  getDashboardSummary(token: string): Promise<DashboardSummary> {
    return request<DashboardSummary>('/api/dashboard/summary', { token });
  },

  /** GET /api/dashboard/workload — per-staff workload rows. */
  getDashboardWorkload(token: string): Promise<DashboardWorkloadRow[]> {
    return request<DashboardWorkloadRow[]>('/api/dashboard/workload', { token });
  },

  /** GET /api/dashboard/activity — recent ticket activity feed. */
  getDashboardActivity(token: string): Promise<DashboardActivityRow[]> {
    return request<DashboardActivityRow[]>('/api/dashboard/activity', { token });
  },

  /** POST /api/reports/weekly — generate and save a weekly report. */
  createWeeklyReport(body: CreateWeeklyReportRequest, token: string): Promise<WeeklyReportResponse> {
    return request<WeeklyReportResponse>('/api/reports/weekly', { method: 'POST', body, token });
  },

  /** GET /api/reports/weekly — list saved weekly reports visible to the caller. */
  listWeeklyReports(token: string): Promise<WeeklyReportResponse[]> {
    return request<WeeklyReportResponse[]>('/api/reports/weekly', { token });
  },

  /** GET /api/reports/weekly/{id} — fetch a single weekly report. */
  getWeeklyReport(id: string, token: string): Promise<WeeklyReportResponse> {
    return request<WeeklyReportResponse>(`/api/reports/weekly/${id}`, { token });
  },

  /** GET /api/tickets/{ticketId}/attachments — list attachment metadata. */
  listAttachments(ticketId: string, token: string): Promise<AttachmentResponse[]> {
    return request<AttachmentResponse[]>(`/api/tickets/${ticketId}/attachments`, { token });
  },

  /** POST /api/tickets/{ticketId}/attachments — record attachment metadata. */
  createAttachment(
    ticketId: string,
    body: CreateAttachmentRequest,
    token: string,
  ): Promise<AttachmentResponse> {
    return request<AttachmentResponse>(`/api/tickets/${ticketId}/attachments`, {
      method: 'POST',
      body,
      token,
    });
  },

  /** GET /api/notifications — list notification jobs visible to the caller. */
  listNotifications(token: string): Promise<NotificationJobResponse[]> {
    return request<NotificationJobResponse[]>('/api/notifications', { token });
  },
};

export type CommentVisibility = 'INTERNAL' | 'CLIENT_VISIBLE';

export interface CommentResponse {
  id: string;
  ticketId: string;
  authorId: string;
  authorName: string;
  authorEmail: string;
  authorRole: UserRole;
  visibility: CommentVisibility;
  body: string;
  createdAt: string;
  updatedAt: string;
}

export interface CreateCommentRequest {
  body: string;
  visibility: CommentVisibility;
}

// ── Dashboard API types ──────────────────────────────────────────────────────

export interface DashboardSummary {
  openTickets: number;
  overdueTickets: number;
  dueToday: number;
  waitingOnClient: number;
  resolvedThisWeek: number;
  averageResolutionHours: number | null;
}

export interface DashboardWorkloadRow {
  userId: string;
  name: string;
  email: string;
  role: UserRole;
  openTickets: number;
  highPriorityTickets: number;
  overdueTickets: number;
  averageResolutionHours: number | null;
}

export interface DashboardActivityRow {
  id: string;
  title: string;
  status: TicketStatus;
  priority: TicketPriority;
  slaStatus: TicketSlaStatus | null;
  clientName: string;
  assigneeName: string | null;
  updatedAt: string;
  activeDueAt: string | null;
}

// ── Weekly Reports API types ─────────────────────────────────────────────────

export interface WeeklyReportResponse {
  id: string;
  organizationId: string;
  organizationName: string;
  clientId: string;
  clientName: string;
  generatedById: string;
  generatedByName: string;
  periodStart: string;
  periodEnd: string;
  title: string;
  contentMarkdown: string;
  createdAt: string;
  updatedAt: string;
}

export interface CreateWeeklyReportRequest {
  clientId: string;
  periodStart: string;
  periodEnd: string;
}

// ── Attachments API types ────────────────────────────────────────────────────

export interface AttachmentResponse {
  id: string;
  organizationId: string;
  ticketId: string;
  uploadedById: string;
  uploadedByName: string;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  storagePath: string;
  createdAt: string;
}

export interface CreateAttachmentRequest {
  fileName: string;
  contentType: string;
  sizeBytes: number;
  storagePath: string;
}

// ── Notifications API types ──────────────────────────────────────────────────

export type NotificationEventType =
  | 'NEW_TICKET_SUBMITTED'
  | 'TICKET_ASSIGNED'
  | 'CLIENT_COMMENT_ADDED'
  | 'TICKET_OVERDUE'
  | 'TICKET_RESOLVED'
  | 'WEEKLY_REPORT_GENERATED';

export type NotificationStatus = 'PENDING' | 'SENT' | 'FAILED';

export interface NotificationJobResponse {
  id: string;
  organizationId: string;
  eventType: NotificationEventType;
  status: NotificationStatus;
  recipientId: string | null;
  ticketId: string | null;
  reportId: string | null;
  payload: string | null;
  createdAt: string;
  updatedAt: string;
}
