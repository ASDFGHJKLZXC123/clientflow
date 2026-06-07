import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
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
    listTicketComments: vi.fn(),
    createTicketComment: vi.fn(),
    getDashboardSummary: vi.fn(),
    getDashboardWorkload: vi.fn(),
    getDashboardActivity: vi.fn(),
  },
}));

import DashboardPage from './DashboardPage';
import { AuthProvider } from '../auth/AuthContext';
import { apiClient } from '../services/apiClient';
import type { DashboardSummary, DashboardWorkloadRow, DashboardActivityRow } from '../services/apiClient';

const getDashboardSummary = vi.mocked(apiClient.getDashboardSummary);
const getDashboardWorkload = vi.mocked(apiClient.getDashboardWorkload);
const getDashboardActivity = vi.mocked(apiClient.getDashboardActivity);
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

const CLIENT_USER = {
  id: 'u2',
  email: 'client@acme.com',
  fullName: 'Client User',
  role: 'CLIENT_USER' as const,
  organizationId: 'org-1',
  organizationName: 'Acme Corp',
};

const DEFAULT_SUMMARY: DashboardSummary = {
  openTickets: 5,
  overdueTickets: 2,
  dueToday: 1,
  waitingOnClient: 3,
  resolvedThisWeek: 4,
  averageResolutionHours: 12,
};

const NULL_RESOLUTION_SUMMARY: DashboardSummary = {
  ...DEFAULT_SUMMARY,
  averageResolutionHours: null,
};

const DEFAULT_WORKLOAD: DashboardWorkloadRow[] = [
  {
    userId: 'u3',
    name: 'Staff One',
    email: 'staff@acme.com',
    role: 'STAFF',
    openTickets: 3,
    highPriorityTickets: 1,
    overdueTickets: 0,
    averageResolutionHours: 8,
  },
];

const NULL_RESOLUTION_WORKLOAD: DashboardWorkloadRow[] = [
  { ...DEFAULT_WORKLOAD[0], averageResolutionHours: null },
];

const DEFAULT_ACTIVITY: DashboardActivityRow[] = [
  {
    id: 'tk1',
    title: 'Fix login bug',
    status: 'IN_PROGRESS',
    priority: 'HIGH',
    slaStatus: 'OVERDUE',
    clientName: 'Alice Client',
    assigneeName: 'Staff One',
    updatedAt: '2026-06-07T10:00:00Z',
    activeDueAt: '2026-06-05T10:00:00Z',
  },
];

function setup(userOverride: typeof MANAGER_USER | typeof CLIENT_USER = MANAGER_USER) {
  localStorage.setItem(TOKEN_KEY, 'test-token');
  localStorage.setItem(USER_KEY, JSON.stringify(userOverride));
  getMe.mockResolvedValue(userOverride);
}

function setupMocks(
  summary: DashboardSummary = DEFAULT_SUMMARY,
  workload: DashboardWorkloadRow[] = DEFAULT_WORKLOAD,
  activity: DashboardActivityRow[] = DEFAULT_ACTIVITY,
) {
  getDashboardSummary.mockResolvedValue(summary);
  getDashboardWorkload.mockResolvedValue(workload);
  getDashboardActivity.mockResolvedValue(activity);
}

function renderPage() {
  return render(
    <AuthProvider>
      <MemoryRouter>
        <DashboardPage />
      </MemoryRouter>
    </AuthProvider>,
  );
}

beforeEach(() => {
  localStorage.clear();
  getDashboardSummary.mockReset();
  getDashboardWorkload.mockReset();
  getDashboardActivity.mockReset();
  getMe.mockReset();
});

describe('DashboardPage — greeting', () => {
  it('shows user greeting and role chip', async () => {
    setup();
    setupMocks();
    renderPage();
    expect(await screen.findByText(/welcome, manager user/i)).toBeInTheDocument();
    expect(screen.getByText('Company Manager')).toBeInTheDocument();
  });
});

describe('DashboardPage — summary cards', () => {
  it('renders all six metric cards from summary', async () => {
    setup();
    setupMocks();
    renderPage();

    expect(await screen.findByText('Open Tickets')).toBeInTheDocument();
    expect(screen.getAllByText('Overdue').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText('Due Today')).toBeInTheDocument();
    expect(screen.getByText('Waiting on Client')).toBeInTheDocument();
    expect(screen.getByText('Resolved This Week')).toBeInTheDocument();
    expect(screen.getAllByText('Avg Resolution').length).toBeGreaterThanOrEqual(1);
    // values
    expect(screen.getByText('5')).toBeInTheDocument(); // openTickets
    expect(screen.getByText('4')).toBeInTheDocument(); // resolvedThisWeek
  });

  it('shows SLA attention alert when overdueTickets > 0', async () => {
    setup();
    setupMocks({ ...DEFAULT_SUMMARY, overdueTickets: 3 });
    renderPage();
    expect(await screen.findByText(/3 overdue ticket/i)).toBeInTheDocument();
  });

  it('shows error state with retry when summary fails', async () => {
    setup();
    getDashboardSummary.mockRejectedValue(new Error('Network failure'));
    getDashboardWorkload.mockResolvedValue([]);
    getDashboardActivity.mockResolvedValue([]);
    renderPage();

    expect(await screen.findByText('Network failure')).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /retry/i }).length).toBeGreaterThanOrEqual(1);
  });
});

describe('DashboardPage — workload table', () => {
  it('renders staff workload table with staff rows', async () => {
    setup();
    setupMocks();
    renderPage();

    expect(await screen.findByText('Staff Workload')).toBeInTheDocument();
    expect(screen.getAllByText('Staff One').length).toBeGreaterThanOrEqual(1);
    expect(screen.getAllByText('staff@acme.com').length).toBeGreaterThanOrEqual(1);
  });

  it('shows empty state when workload is empty', async () => {
    setup();
    setupMocks(DEFAULT_SUMMARY, []);
    renderPage();

    expect(await screen.findByText('No workload data available.')).toBeInTheDocument();
  });

  it('hides workload table for CLIENT_USER', async () => {
    setup(CLIENT_USER);
    getDashboardSummary.mockResolvedValue(DEFAULT_SUMMARY);
    getDashboardWorkload.mockResolvedValue(DEFAULT_WORKLOAD);
    getDashboardActivity.mockResolvedValue([]);
    renderPage();

    // Wait for load to complete
    expect(await screen.findByText('Open Tickets')).toBeInTheDocument();
    expect(screen.queryByText('Staff Workload')).not.toBeInTheDocument();
  });
});

describe('DashboardPage — recent activity', () => {
  it('renders recent activity table with ticket link', async () => {
    setup();
    setupMocks();
    renderPage();

    expect(await screen.findByText('Recent Activity')).toBeInTheDocument();
    const link = screen.getByRole('link', { name: 'Fix login bug' });
    expect(link).toHaveAttribute('href', '/tickets/tk1');
  });

  it('shows SLA badge in activity table', async () => {
    setup();
    setupMocks();
    renderPage();

    // Overdue badge in activity table
    const overdueChips = await screen.findAllByText('Overdue');
    expect(overdueChips.length).toBeGreaterThanOrEqual(1);
  });

  it('shows empty activity state', async () => {
    setup();
    setupMocks(DEFAULT_SUMMARY, DEFAULT_WORKLOAD, []);
    renderPage();

    expect(await screen.findByText('No recent activity.')).toBeInTheDocument();
  });

  it('shows error state when activity fails', async () => {
    setup();
    getDashboardSummary.mockResolvedValue(DEFAULT_SUMMARY);
    getDashboardWorkload.mockResolvedValue([]);
    getDashboardActivity.mockRejectedValue(new Error('Activity load failed'));
    renderPage();

    expect(await screen.findByText('Activity load failed')).toBeInTheDocument();
  });
});

describe('DashboardPage — null averageResolutionHours', () => {
  it('shows — for null avg resolution in summary card', async () => {
    setup();
    setupMocks(NULL_RESOLUTION_SUMMARY);
    renderPage();

    expect(await screen.findAllByText('Avg Resolution')).toBeTruthy();
    // The em-dash should appear as the card value, not 0m
    const cards = screen.getAllByText('—');
    expect(cards.length).toBeGreaterThanOrEqual(1);
  });

  it('shows — for null avg resolution in workload table', async () => {
    setup();
    setupMocks(DEFAULT_SUMMARY, NULL_RESOLUTION_WORKLOAD);
    renderPage();

    expect(await screen.findByText('Staff Workload')).toBeInTheDocument();
    const dashes = screen.getAllByText('—');
    expect(dashes.length).toBeGreaterThanOrEqual(1);
  });
});

describe('DashboardPage — SLA alert link accuracy', () => {
  it('links to /tickets?sla=overdue when only overdue tickets > 0', async () => {
    setup();
    setupMocks({ ...DEFAULT_SUMMARY, overdueTickets: 2, dueToday: 0 });
    renderPage();

    const btn = await screen.findByRole('link', { name: /view overdue/i });
    expect(btn).toHaveAttribute('href', '/tickets?sla=overdue');
  });

  it('links to /tickets?sla=due_today and labels due today when only dueToday > 0', async () => {
    setup();
    setupMocks({ ...DEFAULT_SUMMARY, overdueTickets: 0, dueToday: 3 });
    renderPage();

    const btn = await screen.findByRole('link', { name: /view due today/i });
    expect(btn).toHaveAttribute('href', '/tickets?sla=due_today');
  });

  it('links to /tickets?sla=overdue and labels overdue when both overdue and due today > 0', async () => {
    setup();
    setupMocks({ ...DEFAULT_SUMMARY, overdueTickets: 2, dueToday: 1 });
    renderPage();

    const btn = await screen.findByRole('link', { name: /view overdue/i });
    expect(btn).toHaveAttribute('href', '/tickets?sla=overdue');
  });
});

describe('DashboardPage — stale data cleared on failed reload', () => {
  it('clears stale summary cards when summary fails on retry', async () => {
    setup();
    const { userEvent } = await import('@testing-library/user-event');
    const ue = userEvent.setup();

    // First load: summary OK, workload fails (gives us a retry button), activity OK
    getDashboardSummary.mockResolvedValueOnce(DEFAULT_SUMMARY);
    getDashboardWorkload.mockRejectedValueOnce(new Error('Workload down'));
    getDashboardActivity.mockResolvedValueOnce(DEFAULT_ACTIVITY);
    renderPage();

    expect(await screen.findByText('Open Tickets')).toBeInTheDocument();
    expect(await screen.findByText('Workload down')).toBeInTheDocument();

    // Second load (retry): summary now fails too
    getDashboardSummary.mockRejectedValueOnce(new Error('Summary unavailable'));
    getDashboardWorkload.mockResolvedValueOnce(DEFAULT_WORKLOAD);
    getDashboardActivity.mockResolvedValueOnce(DEFAULT_ACTIVITY);

    await ue.click(screen.getAllByRole('button', { name: /retry/i })[0]);

    expect(await screen.findByText('Summary unavailable')).toBeInTheDocument();
    expect(screen.queryByText('Open Tickets')).not.toBeInTheDocument();
  });

  it('clears stale activity rows when activity fails on retry', async () => {
    setup();
    const { userEvent } = await import('@testing-library/user-event');
    const ue = userEvent.setup();

    // First load: summary OK, workload fails (retry button), activity OK
    getDashboardSummary.mockResolvedValueOnce(DEFAULT_SUMMARY);
    getDashboardWorkload.mockRejectedValueOnce(new Error('Workload down'));
    getDashboardActivity.mockResolvedValueOnce(DEFAULT_ACTIVITY);
    renderPage();

    expect(await screen.findByText('Fix login bug')).toBeInTheDocument();
    expect(await screen.findByText('Workload down')).toBeInTheDocument();

    // Second load (retry): activity now fails
    getDashboardSummary.mockResolvedValueOnce(DEFAULT_SUMMARY);
    getDashboardWorkload.mockResolvedValueOnce(DEFAULT_WORKLOAD);
    getDashboardActivity.mockRejectedValueOnce(new Error('Activity unavailable'));

    await ue.click(screen.getAllByRole('button', { name: /retry/i })[0]);

    expect(await screen.findByText('Activity unavailable')).toBeInTheDocument();
    expect(screen.queryByText('Fix login bug')).not.toBeInTheDocument();
  });
});

describe('DashboardPage — activity SLA filter', () => {
  it('renders All/Overdue/Due Soon filter buttons', async () => {
    setup();
    setupMocks();
    renderPage();

    expect(await screen.findByRole('button', { name: 'All' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Due Soon' })).toBeInTheDocument();
  });

  it('filters activity to overdue only when Overdue filter selected', async () => {
    setup();
    const { userEvent } = await import('@testing-library/user-event');
    const ue = userEvent.setup();
    const nonOverdueActivity: typeof DEFAULT_ACTIVITY = [
      { ...DEFAULT_ACTIVITY[0], id: 'tk2', title: 'On track ticket', slaStatus: 'ON_TRACK' },
    ];
    setupMocks(DEFAULT_SUMMARY, DEFAULT_WORKLOAD, [...DEFAULT_ACTIVITY, ...nonOverdueActivity]);
    renderPage();

    expect(await screen.findByText('Fix login bug')).toBeInTheDocument();
    expect(screen.getByText('On track ticket')).toBeInTheDocument();

    await ue.click(screen.getByRole('button', { name: 'Overdue' }));

    expect(screen.getByText('Fix login bug')).toBeInTheDocument();
    expect(screen.queryByText('On track ticket')).not.toBeInTheDocument();
  });
});
