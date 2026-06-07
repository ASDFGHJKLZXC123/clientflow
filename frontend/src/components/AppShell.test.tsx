import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';

vi.mock('../services/apiClient', () => ({
  apiClient: {
    getHealth: vi.fn(),
    login: vi.fn(),
    getMe: vi.fn(),
    getOrganizationUsers: vi.fn(),
  },
}));

import AppShell from './AppShell';
import { AuthProvider } from '../auth/AuthContext';
import { apiClient, type AuthUserProfile, type UserRole } from '../services/apiClient';

const getMe = vi.mocked(apiClient.getMe);
const TOKEN_KEY = 'clientflow.auth.token';
const USER_KEY = 'clientflow.auth.user';

function profile(role: UserRole): AuthUserProfile {
  return {
    id: '1',
    email: 'user@acme.test',
    fullName: 'Acme User',
    role,
    organizationId: 'org-1',
    organizationName: 'Acme',
  };
}

function seedSession(role: UserRole) {
  const user = profile(role);
  localStorage.setItem(TOKEN_KEY, 'test-token');
  localStorage.setItem(USER_KEY, JSON.stringify(user));
  getMe.mockResolvedValue(user);
}

function renderShell(role?: UserRole) {
  if (role) seedSession(role);
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={['/dashboard']}>
        <Routes>
          <Route element={<AppShell />}>
            <Route path="dashboard" element={<div>Dashboard</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
}

beforeEach(() => {
  localStorage.clear();
  getMe.mockReset();
});

// AppShell renders the nav list in two Drawers (temporary + permanent).
// Scope assertions to the <nav aria-label="navigation"> element which wraps both.
function nav() {
  return within(screen.getByRole('navigation'));
}

describe('AppShell nav', () => {
  it('shows Tickets link for authenticated COMPANY_MANAGER', async () => {
    renderShell('COMPANY_MANAGER');
    expect(await nav().findAllByText('Tickets')).not.toHaveLength(0);
  });

  it('shows New Ticket link for CLIENT_USER', async () => {
    renderShell('CLIENT_USER');
    expect(await nav().findAllByText('New Ticket')).not.toHaveLength(0);
  });

  it('shows New Ticket link for STAFF', async () => {
    renderShell('STAFF');
    expect(await nav().findAllByText('New Ticket')).not.toHaveLength(0);
  });

  it('does not show New Ticket for PLATFORM_ADMIN', async () => {
    renderShell('PLATFORM_ADMIN');
    // Wait for auth to resolve by checking a nav item that is always present when authenticated
    await nav().findAllByText('Tickets');
    expect(nav().queryByText('New Ticket')).not.toBeInTheDocument();
  });

  it('shows Notifications link for COMPANY_MANAGER', async () => {
    renderShell('COMPANY_MANAGER');
    expect(await nav().findAllByText('Notifications')).not.toHaveLength(0);
  });

  it('shows Notifications link for STAFF', async () => {
    renderShell('STAFF');
    expect(await nav().findAllByText('Notifications')).not.toHaveLength(0);
  });

  it('shows Notifications link for PLATFORM_ADMIN', async () => {
    renderShell('PLATFORM_ADMIN');
    await nav().findAllByText('Tickets');
    expect(nav().queryAllByText('Notifications')).not.toHaveLength(0);
  });

  it('does not show Notifications link for CLIENT_USER', async () => {
    renderShell('CLIENT_USER');
    // Wait for auth to resolve
    await nav().findAllByText('Tickets');
    expect(nav().queryByText('Notifications')).not.toBeInTheDocument();
  });
});
