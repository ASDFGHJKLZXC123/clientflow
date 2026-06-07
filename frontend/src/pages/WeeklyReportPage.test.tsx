import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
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
    getDashboardSummary: vi.fn(),
    getDashboardWorkload: vi.fn(),
    getDashboardActivity: vi.fn(),
    createWeeklyReport: vi.fn(),
    listWeeklyReports: vi.fn(),
    getWeeklyReport: vi.fn(),
  },
}));

import { AuthProvider } from '../auth/AuthContext';
import AppShell from '../components/AppShell';
import ProtectedRoute from '../auth/ProtectedRoute';
import { REPORT_ROLES } from '../auth/roles';
import WeeklyReportPage from './WeeklyReportPage';
import {
  apiClient,
  type AuthUserProfile,
  type UserRole,
  type TicketResponse,
  type WeeklyReportResponse,
} from '../services/apiClient';

const TOKEN_KEY = 'clientflow.auth.token';
const USER_KEY = 'clientflow.auth.user';

function profile(role: UserRole): AuthUserProfile {
  return {
    id: 'u1',
    email: 'user@acme.test',
    fullName: 'Test User',
    role,
    organizationId: 'org1',
    organizationName: 'Acme',
  };
}

function seedSession(role: UserRole) {
  const user = profile(role);
  localStorage.setItem(TOKEN_KEY, 'tok');
  localStorage.setItem(USER_KEY, JSON.stringify(user));
  vi.mocked(apiClient.getMe).mockResolvedValue(user);
}

const sampleTickets: TicketResponse[] = [
  {
    id: 't1', organizationId: 'org1', organizationName: 'Acme',
    clientId: 'c1', clientName: 'Globex', clientEmail: 'globex@test.com',
    assigneeId: null, assigneeName: null, assigneeEmail: null,
    title: 'Bug A', description: null, category: 'BUG', priority: 'HIGH',
    status: 'NEW', createdAt: '2026-06-01T00:00:00Z', updatedAt: '2026-06-01T00:00:00Z',
    slaStatus: null, firstResponseDueAt: null, resolutionDueAt: null,
  },
  {
    id: 't2', organizationId: 'org1', organizationName: 'Acme',
    clientId: 'c2', clientName: 'Initech', clientEmail: 'initech@test.com',
    assigneeId: null, assigneeName: null, assigneeEmail: null,
    title: 'Feature B', description: null, category: 'FEATURE_REQUEST', priority: 'LOW',
    status: 'RESOLVED', createdAt: '2026-06-02T00:00:00Z', updatedAt: '2026-06-02T00:00:00Z',
    slaStatus: 'RESOLVED', firstResponseDueAt: null, resolutionDueAt: null,
  },
];

const sampleReport: WeeklyReportResponse = {
  id: 'r1',
  organizationId: 'org1',
  organizationName: 'Acme',
  clientId: 'c1',
  clientName: 'Globex',
  generatedById: 'u1',
  generatedByName: 'Test User',
  periodStart: '2026-06-01',
  periodEnd: '2026-06-07',
  title: 'Weekly Report: Globex (2026-06-01 – 2026-06-07)',
  contentMarkdown: '## Summary\n\nAll good.',
  createdAt: '2026-06-07T10:00:00Z',
  updatedAt: '2026-06-07T10:00:00Z',
};

function renderPage(role: UserRole = 'COMPANY_MANAGER', history: WeeklyReportResponse[] = []) {
  seedSession(role);
  vi.mocked(apiClient.listTickets).mockResolvedValue(sampleTickets);
  vi.mocked(apiClient.listWeeklyReports).mockResolvedValue(history);
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={['/reports/weekly']}>
        <Routes>
          <Route element={<ProtectedRoute allowedRoles={REPORT_ROLES} />}>
            <Route path="reports/weekly" element={<WeeklyReportPage />} />
          </Route>
          <Route path="/login" element={<div>Login</div>} />
          <Route path="/dashboard" element={<div>Dashboard</div>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  );
}

beforeEach(() => {
  localStorage.clear();
  vi.resetAllMocks();
});

// ── Role gating ──────────────────────────────────────────────────────────────

describe('role gating', () => {
  it('renders report page for COMPANY_MANAGER', async () => {
    renderPage('COMPANY_MANAGER');
    expect(await screen.findByRole('heading', { name: /weekly client report/i })).toBeInTheDocument();
  });

  it('renders report page for PLATFORM_ADMIN', async () => {
    renderPage('PLATFORM_ADMIN');
    expect(await screen.findByRole('heading', { name: /weekly client report/i })).toBeInTheDocument();
  });

  it('renders report page for STAFF', async () => {
    renderPage('STAFF');
    expect(await screen.findByRole('heading', { name: /weekly client report/i })).toBeInTheDocument();
  });

  it('redirects CLIENT_USER away from /reports/weekly', async () => {
    seedSession('CLIENT_USER');
    vi.mocked(apiClient.listTickets).mockResolvedValue([]);
    vi.mocked(apiClient.listWeeklyReports).mockResolvedValue([]);
    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/reports/weekly']}>
          <Routes>
            <Route element={<ProtectedRoute allowedRoles={REPORT_ROLES} />}>
              <Route path="reports/weekly" element={<WeeklyReportPage />} />
            </Route>
            <Route path="/dashboard" element={<div>Dashboard page</div>} />
            <Route path="/login" element={<div>Login</div>} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    );
    expect(await screen.findByText('Dashboard page')).toBeInTheDocument();
  });
});

// ── Nav gating ───────────────────────────────────────────────────────────────

function renderShell(role: UserRole) {
  seedSession(role);
  vi.mocked(apiClient.listTickets).mockResolvedValue([]);
  vi.mocked(apiClient.listWeeklyReports).mockResolvedValue([]);
  render(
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

describe('nav gating', () => {
  it('shows Reports nav for COMPANY_MANAGER', async () => {
    renderShell('COMPANY_MANAGER');
    const nav = within(screen.getByRole('navigation'));
    expect(await nav.findAllByText('Reports')).not.toHaveLength(0);
  });

  it('shows Reports nav for STAFF', async () => {
    renderShell('STAFF');
    const nav = within(screen.getByRole('navigation'));
    expect(await nav.findAllByText('Reports')).not.toHaveLength(0);
  });

  it('shows Reports nav for PLATFORM_ADMIN', async () => {
    renderShell('PLATFORM_ADMIN');
    const nav = within(screen.getByRole('navigation'));
    expect(await nav.findAllByText('Reports')).not.toHaveLength(0);
  });

  it('does NOT show Reports nav for CLIENT_USER', async () => {
    renderShell('CLIENT_USER');
    const nav = within(screen.getByRole('navigation'));
    // Wait for auth to resolve
    await nav.findAllByText('Tickets');
    expect(nav.queryByText('Reports')).not.toBeInTheDocument();
  });
});

// ── Client list from tickets ─────────────────────────────────────────────────

describe('client selection', () => {
  it('populates client dropdown from ticket list (de-duped)', async () => {
    renderPage();
    // Both unique clients should appear as options
    const combo = await screen.findByLabelText('Select client');
    expect(combo).toBeInTheDocument();
    // Clients are rendered as menu items; open the select to verify
    await userEvent.click(combo);
    expect(await screen.findByText('Globex')).toBeInTheDocument();
    expect(await screen.findByText('Initech')).toBeInTheDocument();
  });

  it('collapses duplicate tickets for the same client to one option', async () => {
    const duplicateTickets: TicketResponse[] = [
      ...sampleTickets,
      {
        id: 't3', organizationId: 'org1', organizationName: 'Acme',
        clientId: 'c1', clientName: 'Globex', clientEmail: 'globex@test.com',
        assigneeId: null, assigneeName: null, assigneeEmail: null,
        title: 'Bug C', description: null, category: 'BUG', priority: 'LOW',
        status: 'NEW', createdAt: '2026-06-03T00:00:00Z', updatedAt: '2026-06-03T00:00:00Z',
        slaStatus: null, firstResponseDueAt: null, resolutionDueAt: null,
      },
    ];
    seedSession('COMPANY_MANAGER');
    vi.mocked(apiClient.listTickets).mockResolvedValue(duplicateTickets);
    vi.mocked(apiClient.listWeeklyReports).mockResolvedValue([]);
    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/reports/weekly']}>
          <Routes>
            <Route element={<ProtectedRoute allowedRoles={REPORT_ROLES} />}>
              <Route path="reports/weekly" element={<WeeklyReportPage />} />
            </Route>
            <Route path="/login" element={<div>Login</div>} />
            <Route path="/dashboard" element={<div>Dashboard</div>} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    );
    await userEvent.click(await screen.findByLabelText('Select client'));
    // Globex appears once despite two tickets; Initech appears once
    const globexOptions = await screen.findAllByText('Globex');
    expect(globexOptions).toHaveLength(1);
  });

  it('shows empty state message when no tickets', async () => {
    seedSession('COMPANY_MANAGER');
    vi.mocked(apiClient.listTickets).mockResolvedValue([]);
    vi.mocked(apiClient.listWeeklyReports).mockResolvedValue([]);
    render(
      <AuthProvider>
        <MemoryRouter initialEntries={['/reports/weekly']}>
          <Routes>
            <Route element={<ProtectedRoute allowedRoles={REPORT_ROLES} />}>
              <Route path="reports/weekly" element={<WeeklyReportPage />} />
            </Route>
            <Route path="/login" element={<div>Login</div>} />
            <Route path="/dashboard" element={<div>Dashboard</div>} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>,
    );
    await screen.findByRole('heading', { name: /weekly client report/i });
    // Open select to see empty message
    await userEvent.click(screen.getByLabelText('Select client'));
    expect(await screen.findByText('No clients found')).toBeInTheDocument();
  });
});

// ── API calls ────────────────────────────────────────────────────────────────

describe('API integration', () => {
  it('calls createWeeklyReport with correct args on Generate click', async () => {
    vi.mocked(apiClient.createWeeklyReport).mockResolvedValue(sampleReport);
    vi.mocked(apiClient.listWeeklyReports).mockResolvedValue([sampleReport]);
    renderPage();

    await userEvent.click(await screen.findByLabelText('Select client'));
    await userEvent.click(await screen.findByText('Globex'));

    // Capture the date fields as rendered in the form
    const startInput = screen.getByLabelText('Period start date') as HTMLInputElement;
    const endInput = screen.getByLabelText('Period end date') as HTMLInputElement;
    const periodStart = startInput.value;
    const periodEnd = endInput.value;

    const generateBtn = screen.getByRole('button', { name: /generate weekly report/i });
    await userEvent.click(generateBtn);

    await waitFor(() => {
      expect(apiClient.createWeeklyReport).toHaveBeenCalledWith(
        { clientId: 'c1', periodStart, periodEnd },
        'tok',
      );
    });
  });

  it('shows preview after successful generation', async () => {
    vi.mocked(apiClient.createWeeklyReport).mockResolvedValue(sampleReport);
    vi.mocked(apiClient.listWeeklyReports).mockResolvedValue([sampleReport]);
    renderPage();

    await userEvent.click(await screen.findByLabelText('Select client'));
    await userEvent.click(await screen.findByText('Globex'));
    await userEvent.click(screen.getByRole('button', { name: /generate weekly report/i }));

    expect(await screen.findByLabelText('Report Markdown preview')).toHaveTextContent('## Summary');
  });

  it('shows error alert when generation fails', async () => {
    vi.mocked(apiClient.createWeeklyReport).mockRejectedValue(new Error('Server error'));
    renderPage();

    await userEvent.click(await screen.findByLabelText('Select client'));
    await userEvent.click(await screen.findByText('Globex'));
    await userEvent.click(screen.getByRole('button', { name: /generate weekly report/i }));

    expect(await screen.findByText('Server error')).toBeInTheDocument();
  });

  it('lists report history', async () => {
    renderPage('COMPANY_MANAGER', [sampleReport]);

    expect(await screen.findByRole('table', { name: /report history/i })).toBeInTheDocument();
    expect(await screen.findByText(sampleReport.title)).toBeInTheDocument();
  });

  it('renders LocalDate period without timezone shift', async () => {
    // sampleReport has periodStart '2026-06-01' and periodEnd '2026-06-07'.
    // formatLocalDate must render the exact calendar date, not one day early.
    const expected = new Date(2026, 5, 1).toLocaleDateString(undefined, {
      month: 'short', day: 'numeric', year: 'numeric',
    });
    renderPage('COMPANY_MANAGER', [sampleReport]);
    await screen.findByRole('table', { name: /report history/i });
    // The period cell contains both dates; check the start date is correct
    const periodCells = await screen.findAllByText(new RegExp(expected.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')));
    expect(periodCells.length).toBeGreaterThan(0);
  });

  it('renders preview LocalDate period without timezone shift', async () => {
    vi.mocked(apiClient.createWeeklyReport).mockResolvedValue(sampleReport);
    vi.mocked(apiClient.listWeeklyReports).mockResolvedValue([]);
    renderPage();

    await userEvent.click(await screen.findByLabelText('Select client'));
    await userEvent.click(await screen.findByText('Globex'));
    await userEvent.click(screen.getByRole('button', { name: /generate weekly report/i }));

    await screen.findByLabelText('Report Markdown preview');
    const expectedStart = new Date(2026, 5, 1).toLocaleDateString(undefined, {
      month: 'short', day: 'numeric', year: 'numeric',
    });
    expect(screen.getByText(new RegExp(expectedStart.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')))).toBeInTheDocument();
  });

  it('shows empty history message when no reports', async () => {
    renderPage();
    expect(await screen.findByText('No reports generated yet.')).toBeInTheDocument();
  });
});

// ── Copy / export ────────────────────────────────────────────────────────────

describe('copy and export', () => {
  it('renders Copy and Download buttons after report is generated', async () => {
    vi.mocked(apiClient.createWeeklyReport).mockResolvedValue(sampleReport);
    vi.mocked(apiClient.listWeeklyReports).mockResolvedValue([]);
    renderPage();

    await userEvent.click(await screen.findByLabelText('Select client'));
    await userEvent.click(await screen.findByText('Globex'));
    await userEvent.click(screen.getByRole('button', { name: /generate weekly report/i }));

    expect(await screen.findByRole('button', { name: /copy markdown to clipboard/i })).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: /download markdown file/i })).toBeInTheDocument();
  });

  it('calls clipboard.writeText with report markdown on Copy click', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.assign(navigator, { clipboard: { writeText } });

    vi.mocked(apiClient.createWeeklyReport).mockResolvedValue(sampleReport);
    vi.mocked(apiClient.listWeeklyReports).mockResolvedValue([]);
    renderPage();

    await userEvent.click(await screen.findByLabelText('Select client'));
    await userEvent.click(await screen.findByText('Globex'));
    await userEvent.click(screen.getByRole('button', { name: /generate weekly report/i }));

    const copyBtn = await screen.findByRole('button', { name: /copy markdown to clipboard/i });
    await userEvent.click(copyBtn);

    expect(writeText).toHaveBeenCalledWith(sampleReport.contentMarkdown);
  });
});
