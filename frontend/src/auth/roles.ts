import type { UserRole } from '../services/apiClient';

/** Human-readable label for each role, shared across the UI. */
export const ROLE_LABELS: Record<UserRole, string> = {
  PLATFORM_ADMIN: 'Platform Admin',
  COMPANY_MANAGER: 'Company Manager',
  STAFF: 'Staff',
  CLIENT_USER: 'Client',
};

/**
 * Roles permitted to view the organization roster. Mirrors the backend rule in
 * OrganizationUsersController (CLIENT_USER is excluded).
 */
export const ROSTER_ROLES: UserRole[] = ['PLATFORM_ADMIN', 'COMPANY_MANAGER', 'STAFF'];

/** Whether a role may view the organization roster. */
export function canViewRoster(role: UserRole): boolean {
  return ROSTER_ROLES.includes(role);
}

/** Roles that can create tickets (PLATFORM_ADMIN excluded — backend rejects). */
export const TICKET_CREATE_ROLES: UserRole[] = ['CLIENT_USER', 'COMPANY_MANAGER', 'STAFF'];

/** Whether a role can create tickets. */
export function canCreateTicket(role: UserRole): boolean {
  return TICKET_CREATE_ROLES.includes(role);
}

/** Whether a role can manage tickets (assign, transition for any org ticket). */
export function canManageTickets(role: UserRole): boolean {
  return role === 'COMPANY_MANAGER' || role === 'PLATFORM_ADMIN';
}

/** Roles that can generate and view weekly client reports (CLIENT_USER excluded). */
export const REPORT_ROLES: UserRole[] = ['PLATFORM_ADMIN', 'COMPANY_MANAGER', 'STAFF'];

/** Whether a role may access the weekly report generator. */
export function canViewReports(role: UserRole): boolean {
  return REPORT_ROLES.includes(role);
}

/** Roles that can view notification history (CLIENT_USER forbidden by backend). */
export const NOTIFICATION_ROLES: UserRole[] = ['PLATFORM_ADMIN', 'COMPANY_MANAGER', 'STAFF'];

/** Whether a role may view the notification history page. */
export function canViewNotifications(role: UserRole): boolean {
  return NOTIFICATION_ROLES.includes(role);
}
