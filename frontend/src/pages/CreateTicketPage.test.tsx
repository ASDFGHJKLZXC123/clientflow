import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';

vi.mock('../services/apiClient', () => ({
  apiClient: {
    getHealth: vi.fn(),
    login: vi.fn(),
    getMe: vi.fn(),
    getOrganizationUsers: vi.fn(),
    listTickets: vi.fn(),
    createTicket: vi.fn(),
    getTicket: vi.fn(),
    assignTicket: vi.fn(),
    transitionTicketStatus: vi.fn(),
  },
}));

import CreateTicketPage from './CreateTicketPage';
import { AuthProvider } from '../auth/AuthContext';
import { apiClient } from '../services/apiClient';
import type { TicketResponse } from '../services/apiClient';

const createTicket = vi.mocked(apiClient.createTicket);
const getMe = vi.mocked(apiClient.getMe);

const TOKEN_KEY = 'clientflow.auth.token';
const USER_KEY = 'clientflow.auth.user';

const STAFF_USER = {
  id: 'u1',
  email: 'staff@acme.com',
  fullName: 'Staff User',
  role: 'STAFF' as const,
  organizationId: 'org-1',
  organizationName: 'Acme Corp',
};

const CREATED_TICKET: TicketResponse = {
  id: 'tk99',
  organizationId: 'org-1',
  organizationName: 'Acme Corp',
  clientId: 'u1',
  clientName: 'Staff User',
  clientEmail: 'staff@acme.com',
  assigneeId: null,
  assigneeName: null,
  assigneeEmail: null,
  title: 'Test ticket',
  description: null,
  category: 'SUPPORT',
  priority: 'LOW',
  status: 'NEW',
  createdAt: '2026-06-07T10:00:00Z',
  updatedAt: '2026-06-07T10:00:00Z',
  slaStatus: 'ON_TRACK',
  firstResponseDueAt: '2026-06-08T10:00:00Z',
  resolutionDueAt: '2026-06-10T10:00:00Z',
};

function setup() {
  localStorage.setItem(TOKEN_KEY, 'test-token');
  localStorage.setItem(USER_KEY, JSON.stringify(STAFF_USER));
  getMe.mockResolvedValue(STAFF_USER);
}

function renderPage() {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={['/tickets/new']}>
        <Routes>
          <Route path="/tickets/new" element={<CreateTicketPage />} />
          <Route path="/tickets/:id" element={<div data-testid="ticket-detail" />} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
}

beforeEach(() => {
  localStorage.clear();
  createTicket.mockReset();
  getMe.mockReset();
});

describe('CreateTicketPage', () => {
  it('submits the form and redirects to detail on success', async () => {
    setup();
    createTicket.mockResolvedValue(CREATED_TICKET);

    const user = userEvent.setup();
    renderPage();

    await user.type(screen.getByLabelText(/title/i), 'Test ticket');

    // Select category
    await user.click(screen.getByLabelText(/category/i));
    await user.click(await screen.findByRole('option', { name: /support/i }));

    // Select priority
    await user.click(screen.getByLabelText(/priority/i));
    await user.click(await screen.findByRole('option', { name: /low/i }));

    await user.click(screen.getByRole('button', { name: /submit ticket/i }));

    expect(await screen.findByTestId('ticket-detail')).toBeInTheDocument();
    expect(createTicket).toHaveBeenCalledOnce();
    expect(createTicket).toHaveBeenCalledWith(
      {
        title: 'Test ticket',
        description: undefined,
        category: 'SUPPORT',
        priority: 'LOW',
      },
      'test-token',
    );
  });

  it('shows validation errors when required fields are missing', async () => {
    setup();
    const user = userEvent.setup();
    renderPage();

    await user.click(screen.getByRole('button', { name: /submit ticket/i }));

    expect(await screen.findByText(/title is required/i)).toBeInTheDocument();
    expect(createTicket).not.toHaveBeenCalled();
  });

  it('shows API error when submission fails', async () => {
    setup();
    createTicket.mockRejectedValue(new Error('Permission denied'));

    const user = userEvent.setup();
    renderPage();

    await user.type(screen.getByLabelText(/title/i), 'Test');

    await user.click(screen.getByLabelText(/category/i));
    await user.click(await screen.findByRole('option', { name: /general/i }));

    await user.click(screen.getByLabelText(/priority/i));
    await user.click(await screen.findByRole('option', { name: /medium/i }));

    await user.click(screen.getByRole('button', { name: /submit ticket/i }));

    expect(await screen.findByText('Permission denied')).toBeInTheDocument();
  });
});
