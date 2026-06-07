import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';

vi.mock('../services/apiClient', () => ({
  apiClient: {
    getMe: vi.fn(),
    listNotifications: vi.fn(),
  },
}));

import NotificationsPage from './NotificationsPage';
import { AuthProvider } from '../auth/AuthContext';
import { apiClient } from '../services/apiClient';
import type { NotificationJobResponse } from '../services/apiClient';

const listNotifications = vi.mocked(apiClient.listNotifications);
const getMe = vi.mocked(apiClient.getMe);

const TOKEN_KEY = 'clientflow.auth.token';
const USER_KEY = 'clientflow.auth.user';

const MANAGER_USER = {
  id: 'u1',
  email: 'manager@acme.com',
  fullName: 'Manager User',
  role: 'COMPANY_MANAGER' as const,
  organizationId: 'org-1',
  organizationName: 'Acme Corp',
};

function makeNotification(overrides: Partial<NotificationJobResponse> = {}): NotificationJobResponse {
  return {
    id: 'n1',
    organizationId: 'org-1',
    eventType: 'NEW_TICKET_SUBMITTED',
    status: 'SENT',
    recipientId: 'u1',
    ticketId: 'tk1',
    reportId: null,
    payload: 'Test notification payload',
    createdAt: '2026-06-01T10:00:00Z',
    updatedAt: '2026-06-01T10:01:00Z',
    ...overrides,
  };
}

function renderPage() {
  localStorage.setItem(TOKEN_KEY, 'test-token');
  localStorage.setItem(USER_KEY, JSON.stringify(MANAGER_USER));
  getMe.mockResolvedValue(MANAGER_USER);

  return render(
    <AuthProvider>
      <MemoryRouter>
        <NotificationsPage />
      </MemoryRouter>
    </AuthProvider>,
  );
}

beforeEach(() => {
  localStorage.clear();
  listNotifications.mockReset();
  getMe.mockReset();
});

describe('NotificationsPage', () => {
  it('renders notification list', async () => {
    listNotifications.mockResolvedValue([makeNotification()]);
    renderPage();

    expect(await screen.findByText('New Ticket Submitted')).toBeInTheDocument();
    expect(screen.getByText('SENT')).toBeInTheDocument();
    expect(screen.getByText(/tk1/)).toBeInTheDocument();
  });

  it('shows empty state when no notifications', async () => {
    listNotifications.mockResolvedValue([]);
    renderPage();

    expect(await screen.findByText(/no notification records/i)).toBeInTheDocument();
  });

  it('shows error state on load failure', async () => {
    listNotifications.mockRejectedValue(new Error('Network error'));
    renderPage();

    expect(await screen.findByText('Network error')).toBeInTheDocument();
  });

  it('renders FAILED status chip', async () => {
    listNotifications.mockResolvedValue([makeNotification({ status: 'FAILED' })]);
    renderPage();

    expect(await screen.findByText('FAILED')).toBeInTheDocument();
  });
});
