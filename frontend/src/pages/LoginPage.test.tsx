import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';

// Mock the API client so the test never touches a live backend.
vi.mock('../services/apiClient', () => ({
  apiClient: {
    getHealth: vi.fn(),
    login: vi.fn(),
    getMe: vi.fn(),
    getOrganizationUsers: vi.fn(),
  },
}));

import LoginPage from './LoginPage';
import { AuthProvider } from '../auth/AuthContext';
import { apiClient } from '../services/apiClient';

const login = vi.mocked(apiClient.login);
const getMe = vi.mocked(apiClient.getMe);

const TOKEN_KEY = 'clientflow.auth.token';

function renderLogin() {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={['/login']}>
        <LoginPage />
      </MemoryRouter>
    </AuthProvider>,
  );
}

beforeEach(() => {
  localStorage.clear();
  login.mockReset();
  getMe.mockReset();
});

describe('LoginPage', () => {
  it('renders the credential form and the four demo-account buttons', () => {
    renderLogin();

    expect(screen.getByLabelText(/email/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/password/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /sign in/i })).toBeInTheDocument();

    for (const label of ['Platform Admin', 'Company Manager', 'Staff', 'Client']) {
      expect(screen.getByRole('button', { name: label })).toBeInTheDocument();
    }
  });

  it('quick-fills the credentials and submits them to the auth API', async () => {
    login.mockResolvedValue({
      token: 'test-token',
      tokenType: 'Bearer',
      expiresInSeconds: 3600,
      user: {
        id: '1',
        email: 'admin@clientflow.local',
        fullName: 'Platform Admin',
        role: 'PLATFORM_ADMIN',
        organizationId: 'org-1',
        organizationName: 'ClientFlow',
      },
    });

    const user = userEvent.setup();
    renderLogin();

    // Quick-fill populates both fields from the chosen demo account.
    await user.click(screen.getByRole('button', { name: 'Platform Admin' }));

    expect(screen.getByLabelText(/email/i)).toHaveValue('admin@clientflow.local');
    expect(screen.getByLabelText(/password/i)).toHaveValue('Password123!');

    // Submitting forwards exactly those credentials to the API.
    await user.click(screen.getByRole('button', { name: /sign in/i }));

    expect(login).toHaveBeenCalledWith('admin@clientflow.local', 'Password123!');
  });

  it('blocks the login form while a stored token is still being validated', () => {
    // A stored token puts the provider in the 'initializing' state; hold
    // /api/auth/me open so it never leaves it during the assertions.
    localStorage.setItem(TOKEN_KEY, 'stored-token');
    getMe.mockReturnValue(new Promise(() => {}));

    renderLogin();

    // Only a progress indicator shows — no usable fields or submit button that
    // could race the in-flight restore.
    expect(screen.getByRole('progressbar')).toBeInTheDocument();
    expect(screen.queryByLabelText(/email/i)).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /sign in/i })).not.toBeInTheDocument();
  });

  it('shows a validation error and does not call the API for an empty form', async () => {
    const user = userEvent.setup();
    renderLogin();

    await user.click(screen.getByRole('button', { name: /sign in/i }));

    expect(await screen.findByText(/email is required/i)).toBeInTheDocument();
    expect(screen.getByText(/password is required/i)).toBeInTheDocument();
    expect(login).not.toHaveBeenCalled();
  });
});
