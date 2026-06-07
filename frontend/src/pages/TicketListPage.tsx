import { useCallback, useEffect, useState } from 'react';
import { Link as RouterLink, useSearchParams } from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Tooltip,
  Typography,
} from '@mui/material';
import AddIcon from '@mui/icons-material/Add';

import { useAuth } from '../auth/AuthContext';
import { canCreateTicket } from '../auth/roles';
import {
  apiClient,
  type TicketResponse,
  type TicketPriority,
  type TicketSlaStatus,
  type TicketStatus,
} from '../services/apiClient';

const STATUS_COLOR: Record<TicketStatus, 'default' | 'warning' | 'info' | 'success' | 'error'> = {
  NEW: 'default',
  TRIAGED: 'info',
  ASSIGNED: 'info',
  IN_PROGRESS: 'warning',
  WAITING_ON_CLIENT: 'warning',
  BLOCKED: 'error',
  READY_FOR_REVIEW: 'info',
  RESOLVED: 'success',
  CLOSED: 'default',
};

const PRIORITY_COLOR: Record<TicketPriority, 'default' | 'warning' | 'info' | 'error'> = {
  LOW: 'default',
  MEDIUM: 'info',
  HIGH: 'warning',
  URGENT: 'error',
};

const SLA_COLOR: Record<TicketSlaStatus, 'default' | 'success' | 'warning' | 'error' | 'info'> = {
  ON_TRACK: 'success',
  DUE_SOON: 'warning',
  OVERDUE: 'error',
  PAUSED_WAITING_ON_CLIENT: 'default',
  RESOLVED: 'info',
};

const SLA_LABEL: Record<TicketSlaStatus, string> = {
  ON_TRACK: 'On Track',
  DUE_SOON: 'Due Soon',
  OVERDUE: 'Overdue',
  PAUSED_WAITING_ON_CLIENT: 'Paused',
  RESOLVED: 'Resolved',
};

type SlaFilter = 'all' | 'due_soon' | 'overdue' | 'paused' | 'resolved' | 'due_today';

const SLA_FILTER_STATUSES: Record<SlaFilter, TicketSlaStatus | null> = {
  all: null,
  due_soon: 'DUE_SOON',
  overdue: 'OVERDUE',
  paused: 'PAUSED_WAITING_ON_CLIENT',
  resolved: 'RESOLVED',
  due_today: null,
};

function formatDate(iso: string): string {
  return new Date(iso).toLocaleDateString(undefined, { month: 'short', day: 'numeric', year: 'numeric' });
}

function formatDateTime(iso: string): string {
  return new Date(iso).toLocaleString(undefined, {
    month: 'short', day: 'numeric',
    hour: '2-digit', minute: '2-digit',
  });
}

const FIRST_RESPONSE_PENDING = new Set<TicketStatus>(['NEW', 'TRIAGED', 'ASSIGNED']);

function nextDueAt(ticket: TicketResponse): string | null {
  const { firstResponseDueAt, resolutionDueAt, status } = ticket;
  if (FIRST_RESPONSE_PENDING.has(status)) {
    if (!firstResponseDueAt && !resolutionDueAt) return null;
    if (!firstResponseDueAt) return resolutionDueAt;
    if (!resolutionDueAt) return firstResponseDueAt;
    return firstResponseDueAt < resolutionDueAt ? firstResponseDueAt : resolutionDueAt;
  }
  return resolutionDueAt ?? null;
}

function SlaBadge({ status }: { status: TicketSlaStatus | null }) {
  if (!status) return null;
  return (
    <Chip
      label={SLA_LABEL[status]}
      size="small"
      color={SLA_COLOR[status]}
      variant="filled"
      aria-label={`SLA: ${SLA_LABEL[status]}`}
    />
  );
}

const TERMINAL_STATUSES = new Set<TicketStatus>(['RESOLVED', 'CLOSED']);

function isDueToday(ticket: TicketResponse): boolean {
  if (TERMINAL_STATUSES.has(ticket.status)) return false;
  const due = nextDueAt(ticket);
  if (!due) return false;
  const dueDate = new Date(due);
  const today = new Date();
  // Match backend DashboardService: compare UTC day boundaries (00:00:00Z to 24:00:00Z)
  return (
    dueDate.getUTCFullYear() === today.getUTCFullYear() &&
    dueDate.getUTCMonth() === today.getUTCMonth() &&
    dueDate.getUTCDate() === today.getUTCDate()
  );
}

function applyFilter(tickets: TicketResponse[], filter: SlaFilter): TicketResponse[] {
  if (filter === 'all') return tickets;
  if (filter === 'due_today') return tickets.filter(isDueToday);
  const target = SLA_FILTER_STATUSES[filter];
  if (target === null) return tickets;
  return tickets.filter((t) => t.slaStatus === target);
}

const SLA_PARAM_MAP: Record<string, SlaFilter> = {
  overdue: 'overdue',
  due_soon: 'due_soon',
  paused: 'paused',
  resolved: 'resolved',
  due_today: 'due_today',
};

export default function TicketListPage() {
  const { user, token } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const [tickets, setTickets] = useState<TicketResponse[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [slaFilter, setSlaFilter] = useState<SlaFilter>(
    () => SLA_PARAM_MAP[searchParams.get('sla') ?? ''] ?? 'all',
  );

  const handleFilterChange = (f: SlaFilter) => {
    setSlaFilter(f);
    if (f === 'all') {
      setSearchParams({});
    } else {
      setSearchParams({ sla: f });
    }
  };

  const loadTickets = useCallback(async () => {
    if (!token) return;
    setLoading(true);
    setError(null);
    try {
      const data = await apiClient.listTickets(token);
      setTickets(data);
    } catch (err) {
      setTickets(null);
      setError(err instanceof Error ? err.message : 'Unable to load tickets.');
    } finally {
      setLoading(false);
    }
  }, [token]);

  useEffect(() => { void loadTickets(); }, [loadTickets]);

  const showCreate = user && canCreateTicket(user.role);
  const visible = tickets ? applyFilter(tickets, slaFilter) : null;

  const FILTER_LABELS: Record<SlaFilter, string> = {
    all: 'All',
    due_soon: 'Due Soon',
    overdue: 'Overdue',
    paused: 'Paused',
    resolved: 'SLA Resolved',
    due_today: 'Due Today',
  };

  return (
    <Box>
      <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ mb: 2 }}>
        <Stack spacing={0.5}>
          <Typography variant="h5" component="h1">Tickets</Typography>
          <Typography variant="body2" color="text.secondary">
            Support and service requests.
          </Typography>
        </Stack>
        {showCreate && (
          <Button
            variant="contained"
            startIcon={<AddIcon />}
            component={RouterLink}
            to="/tickets/new"
          >
            New Ticket
          </Button>
        )}
      </Stack>

      <Stack direction="row" spacing={1} sx={{ mb: 2 }} flexWrap="wrap" role="group" aria-label="SLA filter">
        {(Object.keys(FILTER_LABELS) as SlaFilter[]).map((f) => (
          <Button
            key={f}
            size="small"
            onClick={() => handleFilterChange(f)}
            variant={slaFilter === f ? 'contained' : 'outlined'}
            aria-pressed={slaFilter === f}
          >
            {FILTER_LABELS[f]}
            {tickets && f !== 'all' && (
              <Box
                component="span"
                sx={{ ml: 0.5, fontSize: '0.7rem', opacity: 0.8 }}
              >
                ({applyFilter(tickets, f).length})
              </Box>
            )}
          </Button>
        ))}
      </Stack>

      {loading && (
        <Stack direction="row" alignItems="center" spacing={1.5}>
          <CircularProgress size={20} />
          <Typography variant="body2" color="text.secondary">Loading tickets…</Typography>
        </Stack>
      )}

      {!loading && error && (
        <Alert
          severity="error"
          action={<Button color="inherit" size="small" onClick={() => void loadTickets()}>Retry</Button>}
        >
          {error}
        </Alert>
      )}

      {!loading && !error && visible && (
        visible.length === 0 ? (
          <Typography variant="body2" color="text.secondary">
            {slaFilter === 'all' ? 'No tickets found.' : `No tickets matching "${FILTER_LABELS[slaFilter]}".`}
          </Typography>
        ) : (
          <TableContainer component={Paper} variant="outlined">
            <Table size="small" aria-label="tickets">
              <TableHead>
                <TableRow>
                  <TableCell>Title</TableCell>
                  <TableCell>Status</TableCell>
                  <TableCell>Priority</TableCell>
                  <TableCell>SLA</TableCell>
                  <TableCell>Due</TableCell>
                  <TableCell>Client</TableCell>
                  <TableCell>Assignee</TableCell>
                  <TableCell>Updated</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {visible.map((t) => {
                  const due = nextDueAt(t);
                  return (
                    <TableRow key={t.id} hover>
                      <TableCell sx={{ maxWidth: 200, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                        <RouterLink to={`/tickets/${t.id}`} style={{ textDecoration: 'none', color: 'inherit', fontWeight: 500 }}>
                          {t.title}
                        </RouterLink>
                      </TableCell>
                      <TableCell>
                        <Chip label={t.status.replace(/_/g, ' ')} size="small" color={STATUS_COLOR[t.status]} />
                      </TableCell>
                      <TableCell>
                        <Chip label={t.priority} size="small" color={PRIORITY_COLOR[t.priority]} variant="outlined" />
                      </TableCell>
                      <TableCell>
                        <SlaBadge status={t.slaStatus} />
                      </TableCell>
                      <TableCell sx={{ whiteSpace: 'nowrap', fontSize: '0.75rem' }}>
                        {due ? (
                          <Tooltip title={new Date(due).toLocaleString()}>
                            <span>{formatDateTime(due)}</span>
                          </Tooltip>
                        ) : '—'}
                      </TableCell>
                      <TableCell sx={{ whiteSpace: 'nowrap' }}>{t.clientName}</TableCell>
                      <TableCell sx={{ whiteSpace: 'nowrap' }}>{t.assigneeName ?? '—'}</TableCell>
                      <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDate(t.updatedAt)}</TableCell>
                    </TableRow>
                  );
                })}
              </TableBody>
            </Table>
          </TableContainer>
        )
      )}
    </Box>
  );
}
