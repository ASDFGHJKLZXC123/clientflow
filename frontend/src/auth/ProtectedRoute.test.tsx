import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';

// Mock the API client so the auth provider never touches a live backend.
vi.mock('../services/apiClient', () => ({
  apiClient: {
    getHealth: vi.fn(),
    login: vi.fn(),
    getMe: vi.fn(),
    getOrganizationUsers: vi.fn(),
  },
}));

import ProtectedRoute from './ProtectedRoute';
import { AuthProvider } from './AuthContext';
import { ROSTER_ROLES, TICKET_CREATE_ROLES } from './roles';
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

/** Seed a stored session so the provider initializes as authenticated. */
function seedSession(role: UserRole) {
  const user = profile(role);
  localStorage.setItem(TOKEN_KEY, 'test-token');
  localStorage.setItem(USER_KEY, JSON.stringify(user));
  getMe.mockResolvedValue(user);
}

function renderGuardedAt(
  initialPath: string,
  { allowedRoles }: { allowedRoles?: UserRole[] } = {},
) {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path="/login" element={<div>Login Screen</div>} />
          <Route path="/dashboard" element={<div>Dashboard Screen</div>} />
          <Route element={<ProtectedRoute allowedRoles={allowedRoles} />}>
            <Route path="/secret" element={<div>Secret Content</div>} />
            <Route path="/organization/users" element={<div>Roster Content</div>} />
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

describe('ProtectedRoute', () => {
  it('redirects unauthenticated visitors to /login', async () => {
    renderGuardedAt('/secret');

    expect(await screen.findByText('Login Screen')).toBeInTheDocument();
    expect(screen.queryByText('Secret Content')).not.toBeInTheDocument();
  });

  it('renders the protected content for an authenticated user', async () => {
    seedSession('COMPANY_MANAGER');

    renderGuardedAt('/secret');

    expect(await screen.findByText('Secret Content')).toBeInTheDocument();
    expect(getMe).toHaveBeenCalledWith('test-token');
  });

  it('redirects an authenticated user lacking an allowed role to the dashboard', async () => {
    seedSession('CLIENT_USER');

    renderGuardedAt('/organization/users', { allowedRoles: ROSTER_ROLES });

    expect(await screen.findByText('Dashboard Screen')).toBeInTheDocument();
    expect(screen.queryByText('Roster Content')).not.toBeInTheDocument();
  });

  it('allows an authorized role to view a role-restricted route', async () => {
    seedSession('STAFF');

    renderGuardedAt('/organization/users', { allowedRoles: ROSTER_ROLES });

    expect(await screen.findByText('Roster Content')).toBeInTheDocument();
  });

  it('redirects PLATFORM_ADMIN away from /tickets/new (not in TICKET_CREATE_ROLES)', async () => {
    seedSession('PLATFORM_ADMIN');

    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/tickets/new']}>
          <Routes>
            <Route path="/login" element={<div>Login Screen</div>} />
            <Route path="/dashboard" element={<div>Dashboard Screen</div>} />
            <Route element={<ProtectedRoute allowedRoles={TICKET_CREATE_ROLES} />}>
              <Route path="/tickets/new" element={<div>New Ticket Content</div>} />
            </Route>
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    );

    expect(await screen.findByText('Dashboard Screen')).toBeInTheDocument();
    expect(screen.queryByText('New Ticket Content')).not.toBeInTheDocument();
  });
});
