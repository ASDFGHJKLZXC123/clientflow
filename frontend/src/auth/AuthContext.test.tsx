import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

// Mock the API client so the provider never touches a live backend.
vi.mock('../services/apiClient', () => ({
  apiClient: {
    getHealth: vi.fn(),
    login: vi.fn(),
    getMe: vi.fn(),
    getOrganizationUsers: vi.fn(),
  },
}));

import { AuthProvider, useAuth } from './AuthContext';
import { apiClient, type AuthUserProfile } from '../services/apiClient';

const getMe = vi.mocked(apiClient.getMe);
const login = vi.mocked(apiClient.login);

const TOKEN_KEY = 'clientflow.auth.token';
const USER_KEY = 'clientflow.auth.user';

function profile(id: string, email: string): AuthUserProfile {
  return {
    id,
    email,
    fullName: 'Test User',
    role: 'STAFF',
    organizationId: 'org-1',
    organizationName: 'Acme',
  };
}

// Surfaces the live auth state and exposes a button that drives login() so a
// test can trigger a fresh sign-in without reaching into the hook directly.
function AuthProbe() {
  const auth = useAuth();
  return (
    <div>
      <span data-testid="status">{auth.status}</span>
      <span data-testid="token">{auth.token ?? ''}</span>
      <span data-testid="user">{auth.user?.email ?? ''}</span>
      <button type="button" onClick={() => void auth.login('new@acme.test', 'pw')}>
        do-login
      </button>
    </div>
  );
}

beforeEach(() => {
  localStorage.clear();
  getMe.mockReset();
  login.mockReset();
});

describe('AuthContext stored-token restore', () => {
  it('ignores a stored-token restore that resolves after a fresh login', async () => {
    localStorage.setItem(TOKEN_KEY, 'old-token');
    localStorage.setItem(USER_KEY, JSON.stringify(profile('1', 'old@acme.test')));

    // Hold the restore of the old token open so we can settle it after login.
    let resolveOldRestore: (value: AuthUserProfile) => void = () => {};
    getMe.mockReturnValue(
      new Promise<AuthUserProfile>((resolve) => {
        resolveOldRestore = resolve;
      }),
    );

    login.mockResolvedValue({
      token: 'new-token',
      tokenType: 'Bearer',
      expiresInSeconds: 3600,
      user: profile('2', 'new@acme.test'),
    });

    const user = userEvent.setup();
    render(
      <AuthProvider>
        <AuthProbe />
      </AuthProvider>,
    );

    // A fresh login swaps the stored token before the old restore settles.
    await user.click(screen.getByRole('button', { name: 'do-login' }));
    await waitFor(() => expect(screen.getByTestId('token')).toHaveTextContent('new-token'));

    // The late restore of the OLD token must not clobber the new session.
    await act(async () => {
      resolveOldRestore(profile('1', 'old@acme.test'));
    });
    await waitFor(() =>
      expect(screen.getByTestId('status')).toHaveTextContent('authenticated'),
    );

    expect(screen.getByTestId('token')).toHaveTextContent('new-token');
    expect(screen.getByTestId('user')).toHaveTextContent('new@acme.test');
    expect(localStorage.getItem(TOKEN_KEY)).toBe('new-token');
  });
});
