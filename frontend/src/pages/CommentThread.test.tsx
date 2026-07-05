import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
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
    listTicketComments: vi.fn(),
    createTicketComment: vi.fn(),
    listAttachments: vi.fn(),
    createAttachment: vi.fn(),
  },
}));

import TicketDetailPage from './TicketDetailPage';
import { AuthProvider } from '../auth/AuthContext';
import { apiClient } from '../services/apiClient';
import type { CommentResponse, TicketResponse } from '../services/apiClient';

const getTicket = vi.mocked(apiClient.getTicket);
const getOrganizationUsers = vi.mocked(apiClient.getOrganizationUsers);
const getMe = vi.mocked(apiClient.getMe);
const listTicketComments = vi.mocked(apiClient.listTicketComments);
const createTicketComment = vi.mocked(apiClient.createTicketComment);
const listAttachments = vi.mocked(apiClient.listAttachments);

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

const STAFF_USER = {
  id: 'u2',
  email: 'staff@acme.com',
  fullName: 'Staff User',
  role: 'STAFF' as const,
  organizationId: 'org-1',
  organizationName: 'Acme Corp',
};

const CLIENT_USER = {
  id: 'u3',
  email: 'alice@acme.com',
  fullName: 'Alice Client',
  role: 'CLIENT_USER' as const,
  organizationId: 'org-1',
  organizationName: 'Acme Corp',
};

const PLATFORM_ADMIN = {
  id: 'u0',
  email: 'admin@platform.com',
  fullName: 'Platform Admin',
  role: 'PLATFORM_ADMIN' as const,
  organizationId: 'platform',
  organizationName: 'Platform',
};

function makeTicket(overrides: Partial<TicketResponse> = {}): TicketResponse {
  return {
    id: 'tk1',
    organizationId: 'org-1',
    organizationName: 'Acme Corp',
    clientId: 'u3',
    clientName: 'Alice Client',
    clientEmail: 'alice@acme.com',
    assigneeId: null,
    assigneeName: null,
    assigneeEmail: null,
    title: 'Test ticket',
    description: null,
    category: 'BUG',
    priority: 'HIGH',
    status: 'NEW',
    createdAt: '2026-06-01T10:00:00Z',
    updatedAt: '2026-06-02T12:00:00Z',
    slaStatus: 'ON_TRACK',
    firstResponseDueAt: '2026-06-03T10:00:00Z',
    resolutionDueAt: '2026-06-05T10:00:00Z',
    ...overrides,
  };
}

function makeComment(overrides: Partial<CommentResponse> = {}): CommentResponse {
  return {
    id: 'c1',
    ticketId: 'tk1',
    authorId: 'u1',
    authorName: 'Manager User',
    authorEmail: 'manager@acme.com',
    authorRole: 'COMPANY_MANAGER',
    visibility: 'CLIENT_VISIBLE',
    body: 'Hello client',
    createdAt: '2026-06-03T10:00:00Z',
    updatedAt: '2026-06-03T10:00:00Z',
    ...overrides,
  };
}

function renderPage(sessionUser = MANAGER_USER as typeof MANAGER_USER | typeof STAFF_USER | typeof CLIENT_USER | typeof PLATFORM_ADMIN) {
  localStorage.setItem(TOKEN_KEY, 'test-token');
  localStorage.setItem(USER_KEY, JSON.stringify(sessionUser));
  getMe.mockResolvedValue(sessionUser);
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={['/tickets/tk1']}>
        <Routes>
          <Route path="/tickets/:id" element={<TicketDetailPage />} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
}

beforeEach(() => {
  localStorage.clear();
  getTicket.mockReset();
  getOrganizationUsers.mockReset();
  getMe.mockReset();
  listTicketComments.mockReset();
  createTicketComment.mockReset();
  listAttachments.mockReset();
  getOrganizationUsers.mockResolvedValue([]);
  listAttachments.mockResolvedValue([]);
});

describe('CommentThread — staff/manager', () => {
  it('renders both INTERNAL and CLIENT_VISIBLE comments', async () => {
    getTicket.mockResolvedValue(makeTicket());
    listTicketComments.mockResolvedValue([
      makeComment({ id: 'c1', visibility: 'CLIENT_VISIBLE', body: 'Hello client' }),
      makeComment({ id: 'c2', visibility: 'INTERNAL', body: 'Internal note here', authorRole: 'STAFF' }),
    ]);
    renderPage(STAFF_USER);

    expect(await screen.findByText('Hello client')).toBeInTheDocument();
    expect(screen.getByText('Internal note here')).toBeInTheDocument();
    expect(screen.getAllByText('Internal note').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Client visible').length).toBeGreaterThan(0);
  });

  it('shows visibility radio including INTERNAL option for manager', async () => {
    getTicket.mockResolvedValue(makeTicket());
    listTicketComments.mockResolvedValue([]);
    renderPage(MANAGER_USER);

    await screen.findByText('Test ticket');
    expect(await screen.findByRole('radio', { name: /internal note/i })).toBeInTheDocument();
    expect(screen.getByRole('radio', { name: /client visible/i })).toBeInTheDocument();
  });

  it('submits INTERNAL comment with correct payload and token', async () => {
    const user = userEvent.setup();
    getTicket.mockResolvedValue(makeTicket());
    listTicketComments.mockResolvedValue([]);
    const newComment = makeComment({ id: 'c-new', visibility: 'INTERNAL', body: 'Staff note' });
    createTicketComment.mockResolvedValue(newComment);

    renderPage(STAFF_USER);
    await screen.findByText('Test ticket');

    const internalRadio = await screen.findByRole('radio', { name: /internal note/i });
    await user.click(internalRadio);

    const textarea = screen.getByRole('textbox', { name: /add a comment/i });
    await user.type(textarea, 'Staff note');

    await user.click(screen.getByRole('button', { name: /post comment/i }));

    await waitFor(() => {
      expect(createTicketComment).toHaveBeenCalledWith(
        'tk1',
        { body: 'Staff note', visibility: 'INTERNAL' },
        'test-token',
      );
    });
    expect(await screen.findByText('Staff note')).toBeInTheDocument();
  });
});

describe('CommentThread — client user', () => {
  it('shows only client-visible comments returned from API', async () => {
    getTicket.mockResolvedValue(makeTicket());
    listTicketComments.mockResolvedValue([
      makeComment({ id: 'c1', visibility: 'CLIENT_VISIBLE', body: 'Hello client' }),
    ]);
    renderPage(CLIENT_USER);

    expect(await screen.findByText('Hello client')).toBeInTheDocument();
  });

  it('does not show internal radio option for client', async () => {
    getTicket.mockResolvedValue(makeTicket());
    listTicketComments.mockResolvedValue([]);
    renderPage(CLIENT_USER);

    await screen.findByText('Test ticket');
    await screen.findByRole('textbox', { name: /add a comment/i });

    expect(screen.queryByRole('radio', { name: /internal note/i })).not.toBeInTheDocument();
  });

  it('submits CLIENT_VISIBLE comment', async () => {
    const user = userEvent.setup();
    getTicket.mockResolvedValue(makeTicket());
    listTicketComments.mockResolvedValue([]);
    createTicketComment.mockResolvedValue(makeComment({ id: 'c-new', body: 'My question', visibility: 'CLIENT_VISIBLE', authorRole: 'CLIENT_USER' }));

    renderPage(CLIENT_USER);
    await screen.findByText('Test ticket');

    const textarea = await screen.findByRole('textbox', { name: /add a comment/i });
    await user.type(textarea, 'My question');
    await user.click(screen.getByRole('button', { name: /post comment/i }));

    await waitFor(() => {
      expect(createTicketComment).toHaveBeenCalledWith(
        'tk1',
        { body: 'My question', visibility: 'CLIENT_VISIBLE' },
        'test-token',
      );
    });
  });
});

describe('CommentThread — platform admin', () => {
  it('shows comments but no composer', async () => {
    getTicket.mockResolvedValue(makeTicket());
    listTicketComments.mockResolvedValue([
      makeComment({ id: 'c1', body: 'Some comment' }),
    ]);
    renderPage(PLATFORM_ADMIN);

    expect(await screen.findByText('Some comment')).toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: /add a comment/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /post comment/i })).not.toBeInTheDocument();
  });
});

describe('CommentThread — states', () => {
  it('shows loading indicator while fetching', async () => {
    getTicket.mockResolvedValue(makeTicket());
    let resolve!: (v: CommentResponse[]) => void;
    listTicketComments.mockReturnValue(new Promise((r) => { resolve = r; }));

    renderPage(MANAGER_USER);
    await screen.findByText('Test ticket');

    // The comments fetch is kicked off by an effect, so the indicator may not be
    // mounted on the exact tick the ticket title appears — await it rather than
    // asserting synchronously (the prior race caused intermittent failures).
    expect(await screen.findByText(/loading comments/i)).toBeInTheDocument();

    // Resolve and let the resulting state update settle *inside* the test, so it
    // doesn't leak an un-acted update into a later test in the suite.
    resolve([]);
    await screen.findByText(/no comments yet/i);
  });

  it('shows empty state when no comments', async () => {
    getTicket.mockResolvedValue(makeTicket());
    listTicketComments.mockResolvedValue([]);
    renderPage(MANAGER_USER);

    expect(await screen.findByText(/no comments yet/i)).toBeInTheDocument();
  });

  it('shows error state with retry when load fails', async () => {
    getTicket.mockResolvedValue(makeTicket());
    listTicketComments.mockRejectedValue(new Error('Network error'));
    renderPage(MANAGER_USER);

    expect(await screen.findByText('Network error')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /retry/i })).toBeInTheDocument();
  });
});
