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
    listTicketComments: vi.fn(),
    createTicketComment: vi.fn(),
    listAttachments: vi.fn(),
    createAttachment: vi.fn(),
  },
}));

import TicketDetailPage from './TicketDetailPage';
import { AuthProvider } from '../auth/AuthContext';
import { apiClient } from '../services/apiClient';
import type { AttachmentResponse, TicketResponse } from '../services/apiClient';

const getTicket = vi.mocked(apiClient.getTicket);
const getOrganizationUsers = vi.mocked(apiClient.getOrganizationUsers);
const getMe = vi.mocked(apiClient.getMe);
const listAttachments = vi.mocked(apiClient.listAttachments);
const createAttachment = vi.mocked(apiClient.createAttachment);
const listTicketComments = vi.mocked(apiClient.listTicketComments);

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

function renderPage(sessionUser: { id: string; email: string; fullName: string; role: 'COMPANY_MANAGER' | 'STAFF' | 'CLIENT_USER' | 'PLATFORM_ADMIN'; organizationId: string; organizationName: string } = MANAGER_USER) {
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

function makeAttachment(overrides: Partial<AttachmentResponse> = {}): AttachmentResponse {
  return {
    id: 'att1',
    organizationId: 'org-1',
    ticketId: 'tk1',
    uploadedById: 'u1',
    uploadedByName: 'Manager User',
    fileName: 'report.pdf',
    contentType: 'application/pdf',
    sizeBytes: 204800,
    storagePath: 's3://bucket/report.pdf',
    createdAt: '2026-06-01T11:00:00Z',
    ...overrides,
  };
}

beforeEach(() => {
  localStorage.clear();
  getTicket.mockReset();
  getOrganizationUsers.mockReset();
  getMe.mockReset();
  listAttachments.mockReset();
  createAttachment.mockReset();
  listTicketComments.mockReset();
  getOrganizationUsers.mockResolvedValue([]);
  listAttachments.mockResolvedValue([]);
  listTicketComments.mockResolvedValue([]);
});

describe('TicketDetailPage', () => {
  it('renders ticket fields', async () => {
    getTicket.mockResolvedValue(makeTicket());
    renderPage();

    expect(await screen.findByText('Test ticket')).toBeInTheDocument();
    expect(screen.getByText(/Acme Corp/)).toBeInTheDocument();
    expect(screen.getByText('Alice Client (alice@acme.com)')).toBeInTheDocument();
  });

  it('does not offer TRIAGED->ASSIGNED as a status transition for manager', async () => {
    getTicket.mockResolvedValue(makeTicket({ status: 'TRIAGED' }));
    renderPage(MANAGER_USER);

    // Wait for page to load
    await screen.findByText('Test ticket');

    // TRIAGED has no valid status transitions (assign is done via assign control)
    // The status select should not be present when there are no next statuses
    expect(screen.queryByLabelText(/move to status/i)).not.toBeInTheDocument();
  });

  it('does not offer TRIAGED->ASSIGNED as status option even if select visible', async () => {
    // Use a status that has transitions (IN_PROGRESS) to confirm ASSIGNED never appears
    getTicket.mockResolvedValue(makeTicket({ status: 'IN_PROGRESS', assigneeId: 'u1', assigneeName: 'Manager User', assigneeEmail: 'manager@acme.com' }));
    const user = userEvent.setup();
    renderPage(MANAGER_USER);

    await screen.findByText('Test ticket');

    // The transition options available for IN_PROGRESS should not include ASSIGNED
    const select = screen.getByLabelText(/move to status/i);
    expect(select).toBeInTheDocument();

    // Open the select so MUI renders options into the DOM, then assert ASSIGNED is absent
    await user.click(select);
    expect(screen.queryByRole('option', { name: /^assigned$/i })).not.toBeInTheDocument();
  });

  it('shows read-only view for CLIENT_USER with no action controls', async () => {
    const clientUser = {
      id: 'u3',
      email: 'alice@acme.com',
      fullName: 'Alice Client',
      role: 'CLIENT_USER' as const,
      organizationId: 'org-1',
      organizationName: 'Acme Corp',
    };
    getTicket.mockResolvedValue(makeTicket());
    renderPage(clientUser);

    await screen.findByText('Test ticket');

    expect(screen.queryByLabelText(/assign to/i)).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/move to status/i)).not.toBeInTheDocument();
  });

  it('shows status transition for STAFF when assigned to them', async () => {
    getTicket.mockResolvedValue(makeTicket({
      status: 'ASSIGNED',
      assigneeId: 'u2',
      assigneeName: 'Staff User',
      assigneeEmail: 'staff@acme.com',
    }));
    renderPage(STAFF_USER);

    await screen.findByText('Test ticket');
    expect(await screen.findByLabelText(/move to status/i)).toBeInTheDocument();
  });

  it('shows SLA status badge for overdue ticket', async () => {
    getTicket.mockResolvedValue(makeTicket({ slaStatus: 'OVERDUE' }));
    renderPage();

    await screen.findByText('Test ticket');
    expect(screen.getByLabelText('SLA: Overdue')).toBeInTheDocument();
  });

  it('shows SLA due timestamps in detail fields', async () => {
    getTicket.mockResolvedValue(makeTicket({
      firstResponseDueAt: '2026-06-03T10:00:00Z',
      resolutionDueAt: '2026-06-05T10:00:00Z',
    }));
    renderPage();

    await screen.findByText('Test ticket');
    expect(screen.getByText(/first response due/i)).toBeInTheDocument();
    expect(screen.getByText(/resolution due/i)).toBeInTheDocument();
  });

  it('does not show SLA timestamps when fields are null', async () => {
    getTicket.mockResolvedValue(makeTicket({
      slaStatus: null,
      firstResponseDueAt: null,
      resolutionDueAt: null,
    }));
    renderPage();

    await screen.findByText('Test ticket');
    expect(screen.queryByText(/first response due/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/resolution due/i)).not.toBeInTheDocument();
  });

  it('renders attachment list when attachments exist', async () => {
    getTicket.mockResolvedValue(makeTicket());
    listAttachments.mockResolvedValue([makeAttachment()]);
    renderPage(MANAGER_USER);

    await screen.findByText('Test ticket');
    expect(await screen.findByText('report.pdf')).toBeInTheDocument();
    expect(screen.getByText('application/pdf')).toBeInTheDocument();
    expect(screen.getByText('200.0 KB')).toBeInTheDocument();
    expect(screen.getByText('s3://bucket/report.pdf')).toBeInTheDocument();
  });

  it('shows add attachment form for non-PLATFORM_ADMIN users', async () => {
    getTicket.mockResolvedValue(makeTicket());
    renderPage(MANAGER_USER);

    await screen.findByText('Test ticket');
    expect(await screen.findByText('Add attachment metadata')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /add attachment/i })).toBeInTheDocument();
  });

  it('hides add attachment form for PLATFORM_ADMIN', async () => {
    const adminUser = {
      id: 'u0',
      email: 'admin@platform.com',
      fullName: 'Platform Admin',
      role: 'PLATFORM_ADMIN' as const,
      organizationId: 'org-0',
      organizationName: 'Platform',
    };
    getTicket.mockResolvedValue(makeTicket());
    renderPage(adminUser);

    await screen.findByText('Test ticket');
    // List section still visible
    expect(await screen.findByText('Attachments')).toBeInTheDocument();
    // Create form absent
    expect(screen.queryByText('Add attachment metadata')).not.toBeInTheDocument();
  });

  it('add attachment button is disabled until fileName, contentType, positive sizeBytes, and storagePath are present', async () => {
    getTicket.mockResolvedValue(makeTicket());
    const user = userEvent.setup();
    renderPage(MANAGER_USER);

    await screen.findByText('Add attachment metadata');
    const btn = screen.getByRole('button', { name: /add attachment/i });

    // Initially disabled
    expect(btn).toBeDisabled();

    // Only fileName filled — still disabled
    await user.type(screen.getByLabelText(/file name/i), 'doc.pdf');
    expect(btn).toBeDisabled();

    // Add contentType — still disabled (size=0, no storagePath)
    await user.type(screen.getByLabelText(/content type/i), 'application/pdf');
    expect(btn).toBeDisabled();

    // Add storagePath — still disabled (size=0)
    await user.type(screen.getByLabelText(/storage path/i), 's3://bucket/doc.pdf');
    expect(btn).toBeDisabled();

    // Set size to 1 — now enabled
    await user.clear(screen.getByLabelText(/size \(bytes\)/i));
    await user.type(screen.getByLabelText(/size \(bytes\)/i), '1024');
    expect(btn).toBeEnabled();
  });

  it('submits create attachment form with all required fields and refreshes list', async () => {
    const newAttachment = makeAttachment({ id: 'att2', fileName: 'invoice.pdf', contentType: 'application/pdf', sizeBytes: 5120, storagePath: 's3://bucket/invoice.pdf' });
    getTicket.mockResolvedValue(makeTicket());
    listAttachments.mockResolvedValue([]);
    createAttachment.mockResolvedValue(newAttachment);
    const user = userEvent.setup();
    renderPage(MANAGER_USER);

    await screen.findByText('Test ticket');
    await screen.findByText('Add attachment metadata');

    await user.type(screen.getByLabelText(/file name/i), 'invoice.pdf');
    await user.type(screen.getByLabelText(/content type/i), 'application/pdf');
    await user.clear(screen.getByLabelText(/size \(bytes\)/i));
    await user.type(screen.getByLabelText(/size \(bytes\)/i), '5120');
    await user.type(screen.getByLabelText(/storage path/i), 's3://bucket/invoice.pdf');
    await user.click(screen.getByRole('button', { name: /add attachment/i }));

    expect(await screen.findByText('invoice.pdf')).toBeInTheDocument();
    expect(createAttachment).toHaveBeenCalledWith(
      'tk1',
      expect.objectContaining({
        fileName: 'invoice.pdf',
        contentType: 'application/pdf',
        sizeBytes: 5120,
        storagePath: 's3://bucket/invoice.pdf',
      }),
      'test-token',
    );
  });
});
