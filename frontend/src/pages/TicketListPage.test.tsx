import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';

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

import TicketListPage from './TicketListPage';
import { AuthProvider } from '../auth/AuthContext';
import { apiClient } from '../services/apiClient';
import type { TicketResponse } from '../services/apiClient';

const listTickets = vi.mocked(apiClient.listTickets);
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

function makeTicket(overrides: Partial<TicketResponse> = {}): TicketResponse {
  return {
    id: 'tk1',
    organizationId: 'org-1',
    organizationName: 'Acme Corp',
    clientId: 'u2',
    clientName: 'Alice Client',
    clientEmail: 'alice@acme.com',
    assigneeId: null,
    assigneeName: null,
    assigneeEmail: null,
    title: 'Login is broken',
    description: 'Cannot log in at all',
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

const SAMPLE_TICKET = makeTicket();

function setup() {
  localStorage.setItem(TOKEN_KEY, 'test-token');
  localStorage.setItem(USER_KEY, JSON.stringify(MANAGER_USER));
  getMe.mockResolvedValue(MANAGER_USER);
}

function renderPage(initialPath = '/tickets') {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <TicketListPage />
      </MemoryRouter>
    </AuthProvider>,
  );
}

beforeEach(() => {
  localStorage.clear();
  listTickets.mockReset();
  getMe.mockReset();
});

describe('TicketListPage', () => {
  it('renders ticket rows from mocked fetch', async () => {
    setup();
    listTickets.mockResolvedValue([SAMPLE_TICKET]);

    renderPage();

    expect(await screen.findByText('Login is broken')).toBeInTheDocument();
    expect(screen.getByText('HIGH')).toBeInTheDocument();
    expect(screen.getByText('Alice Client')).toBeInTheDocument();
  });

  it('shows empty state when no tickets', async () => {
    setup();
    listTickets.mockResolvedValue([]);

    renderPage();

    expect(await screen.findByText(/no tickets found/i)).toBeInTheDocument();
  });

  it('shows error and retry when fetch fails', async () => {
    setup();
    listTickets.mockRejectedValue(new Error('Server error'));

    renderPage();

    expect(await screen.findByText('Server error')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /retry/i })).toBeInTheDocument();
  });

  it('shows SLA badge for on-track ticket', async () => {
    setup();
    listTickets.mockResolvedValue([makeTicket({ slaStatus: 'ON_TRACK' })]);
    renderPage();

    expect(await screen.findByLabelText('SLA: On Track')).toBeInTheDocument();
  });

  it('shows overdue SLA badge', async () => {
    setup();
    listTickets.mockResolvedValue([makeTicket({ slaStatus: 'OVERDUE' })]);
    renderPage();

    expect(await screen.findByLabelText('SLA: Overdue')).toBeInTheDocument();
  });

  it('shows due-soon SLA badge', async () => {
    setup();
    listTickets.mockResolvedValue([makeTicket({ slaStatus: 'DUE_SOON' })]);
    renderPage();

    expect(await screen.findByLabelText('SLA: Due Soon')).toBeInTheDocument();
  });

  it('SLA filter: due-soon shows only due-soon tickets', async () => {
    setup();
    const user = userEvent.setup();
    const dueSoon = makeTicket({ id: 'tk2', title: 'Due soon ticket', slaStatus: 'DUE_SOON' });
    const onTrack = makeTicket({ id: 'tk3', title: 'On track ticket', slaStatus: 'ON_TRACK' });
    listTickets.mockResolvedValue([dueSoon, onTrack]);
    renderPage();

    await screen.findByText('Due soon ticket');

    await user.click(screen.getByRole('button', { name: /due soon/i }));

    expect(screen.getByText('Due soon ticket')).toBeInTheDocument();
    expect(screen.queryByText('On track ticket')).not.toBeInTheDocument();
  });

  it('SLA filter: overdue shows only overdue tickets', async () => {
    setup();
    const user = userEvent.setup();
    const overdueTicket = makeTicket({ id: 'tk4', title: 'Overdue ticket', slaStatus: 'OVERDUE' });
    const onTrack = makeTicket({ id: 'tk5', title: 'Normal ticket', slaStatus: 'ON_TRACK' });
    listTickets.mockResolvedValue([overdueTicket, onTrack]);
    renderPage();

    await screen.findByText('Overdue ticket');

    await user.click(screen.getByRole('button', { name: /^overdue/i }));

    expect(screen.getByText('Overdue ticket')).toBeInTheDocument();
    expect(screen.queryByText('Normal ticket')).not.toBeInTheDocument();
  });

  it('SLA filter: paused shows only paused tickets', async () => {
    setup();
    const user = userEvent.setup();
    const paused = makeTicket({ id: 'tk6', title: 'Paused ticket', slaStatus: 'PAUSED_WAITING_ON_CLIENT' });
    const normal = makeTicket({ id: 'tk7', title: 'Normal ticket', slaStatus: 'ON_TRACK' });
    listTickets.mockResolvedValue([paused, normal]);
    renderPage();

    await screen.findByText('Paused ticket');

    await user.click(screen.getByRole('button', { name: /paused/i }));

    expect(screen.getByText('Paused ticket')).toBeInTheDocument();
    expect(screen.queryByText('Normal ticket')).not.toBeInTheDocument();
  });

  it('URL ?sla=overdue initializes overdue filter and hides non-overdue tickets', async () => {
    setup();
    const overdueTicket = makeTicket({ id: 'tk10', title: 'Overdue A', slaStatus: 'OVERDUE' });
    const onTrack = makeTicket({ id: 'tk11', title: 'On Track B', slaStatus: 'ON_TRACK' });
    listTickets.mockResolvedValue([overdueTicket, onTrack]);

    renderPage('/tickets?sla=overdue');

    expect(await screen.findByText('Overdue A')).toBeInTheDocument();
    expect(screen.queryByText('On Track B')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /^overdue/i })).toHaveAttribute('aria-pressed', 'true');
  });

  it('filter buttons are not inside a ButtonGroup (wrappable)', async () => {
    setup();
    listTickets.mockResolvedValue([SAMPLE_TICKET]);
    renderPage();

    await screen.findByText('Login is broken');

    const filterGroup = screen.getByRole('group', { name: /sla filter/i });
    expect(filterGroup.tagName).not.toBe('DIV[role=group][class*=ButtonGroup]');
    // All filter buttons are direct children of the group container
    const buttons = Array.from(filterGroup.querySelectorAll('button'));
    expect(buttons.length).toBe(6);
  });

  it('URL ?sla=due_today initializes due_today filter and shows only tickets due today', async () => {
    setup();
    const now = new Date();
    // Use UTC noon today and UTC noon tomorrow to match backend UTC-day boundaries
    const todayUtcNoon = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate(), 12, 0, 0));
    const tomorrowUtcNoon = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate() + 1, 12, 0, 0));
    const todayIso = todayUtcNoon.toISOString();
    const tomorrowIso = tomorrowUtcNoon.toISOString();

    const dueToday = makeTicket({
      id: 'tkdt1',
      title: 'Due Today Ticket',
      status: 'IN_PROGRESS',
      slaStatus: 'DUE_SOON',
      firstResponseDueAt: null,
      resolutionDueAt: todayIso,
    });
    const notToday = makeTicket({
      id: 'tkdt2',
      title: 'Due Tomorrow Ticket',
      status: 'IN_PROGRESS',
      slaStatus: 'ON_TRACK',
      firstResponseDueAt: null,
      resolutionDueAt: tomorrowIso,
    });
    listTickets.mockResolvedValue([dueToday, notToday]);

    renderPage('/tickets?sla=due_today');

    expect(await screen.findByText('Due Today Ticket')).toBeInTheDocument();
    expect(screen.queryByText('Due Tomorrow Ticket')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /due today/i })).toHaveAttribute('aria-pressed', 'true');
  });

  it('due_today filter includes ON_TRACK ticket due today (UTC) and excludes DUE_SOON ticket not due today', async () => {
    setup();
    const user = userEvent.setup();
    const now = new Date();
    const todayUtcNoon = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate(), 12, 0, 0));
    const tomorrowUtcNoon = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate() + 1, 12, 0, 0));

    // ON_TRACK ticket whose resolution is due UTC-today — must appear in due_today filter
    const onTrackDueToday = makeTicket({
      id: 'tkut1',
      title: 'OnTrack Due Today',
      status: 'IN_PROGRESS',
      slaStatus: 'ON_TRACK',
      firstResponseDueAt: null,
      resolutionDueAt: todayUtcNoon.toISOString(),
    });
    // DUE_SOON ticket whose resolution is due UTC-tomorrow — must NOT appear in due_today filter
    const dueSoonNotToday = makeTicket({
      id: 'tkut2',
      title: 'DueSoon Not Today',
      status: 'IN_PROGRESS',
      slaStatus: 'DUE_SOON',
      firstResponseDueAt: null,
      resolutionDueAt: tomorrowUtcNoon.toISOString(),
    });
    listTickets.mockResolvedValue([onTrackDueToday, dueSoonNotToday]);
    renderPage();

    await screen.findByText('OnTrack Due Today');

    await user.click(screen.getByRole('button', { name: /due today/i }));

    expect(screen.getByText('OnTrack Due Today')).toBeInTheDocument();
    expect(screen.queryByText('DueSoon Not Today')).not.toBeInTheDocument();
  });

  it('due_today filter excludes RESOLVED ticket due today and includes active ON_TRACK ticket due today', async () => {
    setup();
    const user = userEvent.setup();
    const now = new Date();
    const todayUtcNoon = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate(), 12, 0, 0));
    const tomorrowUtcNoon = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate() + 1, 12, 0, 0));

    const resolvedDueToday = makeTicket({
      id: 'tkr1',
      title: 'Resolved Due Today',
      status: 'RESOLVED',
      slaStatus: 'RESOLVED',
      firstResponseDueAt: null,
      resolutionDueAt: todayUtcNoon.toISOString(),
    });
    const activeDueToday = makeTicket({
      id: 'tka1',
      title: 'Active Due Today',
      status: 'IN_PROGRESS',
      slaStatus: 'ON_TRACK',
      firstResponseDueAt: null,
      resolutionDueAt: todayUtcNoon.toISOString(),
    });
    const dueSoonNotToday = makeTicket({
      id: 'tkds1',
      title: 'DueSoon Not Today',
      status: 'IN_PROGRESS',
      slaStatus: 'DUE_SOON',
      firstResponseDueAt: null,
      resolutionDueAt: tomorrowUtcNoon.toISOString(),
    });
    listTickets.mockResolvedValue([resolvedDueToday, activeDueToday, dueSoonNotToday]);
    renderPage();

    await screen.findByText('Active Due Today');

    await user.click(screen.getByRole('button', { name: /due today/i }));

    expect(screen.getByText('Active Due Today')).toBeInTheDocument();
    expect(screen.queryByText('Resolved Due Today')).not.toBeInTheDocument();
    expect(screen.queryByText('DueSoon Not Today')).not.toBeInTheDocument();
  });

  it('SLA filter: all restores full list', async () => {
    setup();
    const user = userEvent.setup();
    const t1 = makeTicket({ id: 'tk8', title: 'Ticket A', slaStatus: 'OVERDUE' });
    const t2 = makeTicket({ id: 'tk9', title: 'Ticket B', slaStatus: 'ON_TRACK' });
    listTickets.mockResolvedValue([t1, t2]);
    renderPage();

    await screen.findByText('Ticket A');

    // Filter to overdue — only A visible
    await user.click(screen.getByRole('button', { name: /^overdue/i }));
    expect(screen.queryByText('Ticket B')).not.toBeInTheDocument();

    // Back to all
    await user.click(screen.getByRole('button', { name: /^all$/i }));
    expect(screen.getByText('Ticket A')).toBeInTheDocument();
    expect(screen.getByText('Ticket B')).toBeInTheDocument();
  });
});
