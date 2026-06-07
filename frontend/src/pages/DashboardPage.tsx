import { useCallback, useEffect, useState } from 'react';
import { Link as RouterLink } from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Divider,
  Grid,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material';
import WarningAmberIcon from '@mui/icons-material/WarningAmber';
import AccessTimeIcon from '@mui/icons-material/AccessTime';
import CheckCircleOutlineIcon from '@mui/icons-material/CheckCircleOutline';
import HourglassEmptyIcon from '@mui/icons-material/HourglassEmpty';
import ConfirmationNumberOutlinedIcon from '@mui/icons-material/ConfirmationNumberOutlined';
import TimerOutlinedIcon from '@mui/icons-material/TimerOutlined';

import { useAuth } from '../auth/AuthContext';
import { ROLE_LABELS, canViewRoster } from '../auth/roles';
import {
  apiClient,
  type DashboardSummary,
  type DashboardWorkloadRow,
  type DashboardActivityRow,
  type UserRole,
} from '../services/apiClient';

const ROLE_SUMMARIES: Record<UserRole, string> = {
  PLATFORM_ADMIN: 'You have platform-wide access and can review the user roster of any organization.',
  COMPANY_MANAGER: 'You manage your organization and can review your full team roster.',
  STAFF: 'You belong to your organization and can review your team roster.',
  CLIENT_USER: 'You have client access scoped to your own profile within your organization.',
};

function formatDateTime(iso: string): string {
  return new Date(iso).toLocaleString(undefined, {
    month: 'short', day: 'numeric',
    hour: '2-digit', minute: '2-digit',
  });
}

function fmtHours(h: number | null): string {
  if (h === null || h === undefined) return '—';
  if (h < 1) return `${Math.round(h * 60)}m`;
  if (h < 24) return `${h.toFixed(1)}h`;
  return `${(h / 24).toFixed(1)}d`;
}

const SLA_CHIP: Record<string, { label: string; color: 'error' | 'warning' | 'success' | 'default' }> = {
  OVERDUE: { label: 'Overdue', color: 'error' },
  DUE_SOON: { label: 'Due Soon', color: 'warning' },
  ON_TRACK: { label: 'On Track', color: 'success' },
  PAUSED_WAITING_ON_CLIENT: { label: 'Waiting', color: 'default' },
  RESOLVED: { label: 'Resolved', color: 'success' },
};

function SlaBadge({ slaStatus }: { slaStatus: string | null }) {
  if (!slaStatus) return <span>—</span>;
  const cfg = SLA_CHIP[slaStatus] ?? { label: slaStatus, color: 'default' as const };
  return <Chip label={cfg.label} size="small" color={cfg.color} />;
}

interface MetricCardProps {
  label: string;
  value: number | string;
  color?: 'error' | 'warning' | 'success' | 'info' | 'text.primary';
  icon: React.ReactNode;
}

function MetricCard({ label, value, color = 'text.primary', icon }: MetricCardProps) {
  return (
    <Card variant="outlined" sx={{ height: '100%' }}>
      <CardContent sx={{ pb: '12px !important' }}>
        <Stack direction="row" alignItems="center" spacing={1} sx={{ mb: 0.5 }}>
          <Box sx={{ color: color === 'text.primary' ? 'text.secondary' : `${color}.main`, display: 'flex' }}>{icon}</Box>
          <Typography variant="caption" color="text.secondary" fontWeight={600}>
            {label}
          </Typography>
        </Stack>
        <Typography
          variant="h4"
          fontWeight={700}
          color={color === 'text.primary' ? 'text.primary' : `${color}.main`}
        >
          {value}
        </Typography>
      </CardContent>
    </Card>
  );
}

export default function DashboardPage() {
  const { user, token } = useAuth();

  const [summary, setSummary] = useState<DashboardSummary | null>(null);
  const [workload, setWorkload] = useState<DashboardWorkloadRow[] | null>(null);
  const [activity, setActivity] = useState<DashboardActivityRow[] | null>(null);

  const [summaryError, setSummaryError] = useState<string | null>(null);
  const [workloadError, setWorkloadError] = useState<string | null>(null);
  const [activityError, setActivityError] = useState<string | null>(null);
  const [activitySlaFilter, setActivitySlaFilter] = useState<'all' | 'overdue' | 'due_soon'>('all');

  const [loading, setLoading] = useState(false);

  const loadDashboard = useCallback(async () => {
    if (!token) return;
    setLoading(true);
    setSummaryError(null);
    setWorkloadError(null);
    setActivityError(null);

    const [sumResult, wkResult, actResult] = await Promise.allSettled([
      apiClient.getDashboardSummary(token),
      apiClient.getDashboardWorkload(token),
      apiClient.getDashboardActivity(token),
    ]);

    if (sumResult.status === 'fulfilled') setSummary(sumResult.value);
    else { setSummary(null); setSummaryError(sumResult.reason instanceof Error ? sumResult.reason.message : 'Unable to load summary.'); }

    if (wkResult.status === 'fulfilled') setWorkload(wkResult.value);
    else { setWorkload(null); setWorkloadError(wkResult.reason instanceof Error ? wkResult.reason.message : 'Unable to load workload.'); }

    if (actResult.status === 'fulfilled') setActivity(actResult.value);
    else { setActivity(null); setActivityError(actResult.reason instanceof Error ? actResult.reason.message : 'Unable to load activity.'); }

    setLoading(false);
  }, [token]);

  useEffect(() => { void loadDashboard(); }, [loadDashboard]);

  if (!user) return null;

  const showRoster = canViewRoster(user.role);
  const isClientUser = user.role === 'CLIENT_USER';

  return (
    <Box>
      {/* Header */}
      <Stack spacing={0.5} sx={{ mb: 3 }}>
        <Stack direction="row" spacing={1.5} alignItems="center" flexWrap="wrap">
          <Typography variant="h5" component="h1">
            Welcome, {user.fullName}
          </Typography>
          <Chip label={ROLE_LABELS[user.role]} size="small" color="primary" variant="outlined" />
        </Stack>
        <Typography variant="body2" color="text.secondary">
          {user.organizationName}
        </Typography>
      </Stack>

      {loading && (
        <Stack direction="row" alignItems="center" spacing={1} sx={{ mb: 2 }}>
          <CircularProgress size={16} />
          <Typography variant="body2" color="text.secondary">Loading dashboard…</Typography>
        </Stack>
      )}

      <Grid container spacing={2}>
        {/* Metric cards */}
        {summaryError && (
          <Grid item xs={12}>
            <Alert
              severity="error"
              action={<Button color="inherit" size="small" onClick={() => void loadDashboard()}>Retry</Button>}
            >
              {summaryError}
            </Alert>
          </Grid>
        )}

        {summary && (
          <>
            <Grid item xs={6} sm={4} md={2}>
              <MetricCard label="Open Tickets" value={summary.openTickets} icon={<ConfirmationNumberOutlinedIcon fontSize="small" />} />
            </Grid>
            <Grid item xs={6} sm={4} md={2}>
              <MetricCard label="Overdue" value={summary.overdueTickets} color="error" icon={<WarningAmberIcon fontSize="small" />} />
            </Grid>
            <Grid item xs={6} sm={4} md={2}>
              <MetricCard label="Due Today" value={summary.dueToday} color="warning" icon={<AccessTimeIcon fontSize="small" />} />
            </Grid>
            <Grid item xs={6} sm={4} md={2}>
              <MetricCard label="Waiting on Client" value={summary.waitingOnClient} color="info" icon={<HourglassEmptyIcon fontSize="small" />} />
            </Grid>
            <Grid item xs={6} sm={4} md={2}>
              <MetricCard label="Resolved This Week" value={summary.resolvedThisWeek} color="success" icon={<CheckCircleOutlineIcon fontSize="small" />} />
            </Grid>
            <Grid item xs={6} sm={4} md={2}>
              <MetricCard label="Avg Resolution" value={fmtHours(summary.averageResolutionHours)} icon={<TimerOutlinedIcon fontSize="small" />} />
            </Grid>
          </>
        )}

        {/* Staff Workload Table — not shown for CLIENT_USER */}
        {!isClientUser && (
          <Grid item xs={12}>
            <Card variant="outlined">
              <CardContent sx={{ pb: '12px !important' }}>
                <Typography variant="subtitle2" component="h2" sx={{ mb: 1.5 }}>
                  Staff Workload
                </Typography>
                {workloadError && (
                  <Alert
                    severity="error"
                    action={<Button color="inherit" size="small" onClick={() => void loadDashboard()}>Retry</Button>}
                  >
                    {workloadError}
                  </Alert>
                )}
                {!workloadError && workload !== null && workload.length === 0 && (
                  <Typography variant="body2" color="text.secondary">No workload data available.</Typography>
                )}
                {!workloadError && workload && workload.length > 0 && (
                  <TableContainer>
                    <Table size="small" aria-label="staff workload">
                      <TableHead>
                        <TableRow>
                          <TableCell>Staff</TableCell>
                          <TableCell align="right">Open</TableCell>
                          <TableCell align="right">High Priority</TableCell>
                          <TableCell align="right">Overdue</TableCell>
                          <TableCell align="right">Avg Resolution</TableCell>
                        </TableRow>
                      </TableHead>
                      <TableBody>
                        {workload.map((row) => (
                          <TableRow key={row.userId} hover>
                            <TableCell>
                              <Typography variant="body2" fontWeight={500}>{row.name}</Typography>
                              <Typography variant="caption" color="text.secondary">{row.email}</Typography>
                            </TableCell>
                            <TableCell align="right">{row.openTickets}</TableCell>
                            <TableCell align="right">
                              {row.highPriorityTickets > 0
                                ? <Typography variant="body2" color="error.main" fontWeight={600}>{row.highPriorityTickets}</Typography>
                                : row.highPriorityTickets}
                            </TableCell>
                            <TableCell align="right">
                              {row.overdueTickets > 0
                                ? <Typography variant="body2" color="error.main" fontWeight={600}>{row.overdueTickets}</Typography>
                                : row.overdueTickets}
                            </TableCell>
                            <TableCell align="right">{fmtHours(row.averageResolutionHours)}</TableCell>
                          </TableRow>
                        ))}
                      </TableBody>
                    </Table>
                  </TableContainer>
                )}
              </CardContent>
            </Card>
          </Grid>
        )}

        {/* Recent Activity */}
        <Grid item xs={12}>
          <Card variant="outlined">
            <CardContent sx={{ pb: '12px !important' }}>
              <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ mb: 1 }}>
                <Typography variant="subtitle2" component="h2">
                  Recent Activity
                </Typography>
                <Button component={RouterLink} to="/tickets" size="small" variant="text">
                  All tickets →
                </Button>
              </Stack>
              <Stack direction="row" spacing={0.5} sx={{ mb: 1.5 }}>
                {(['all', 'overdue', 'due_soon'] as const).map((f) => (
                  <Button
                    key={f}
                    size="small"
                    variant={activitySlaFilter === f ? 'contained' : 'outlined'}
                    color={f === 'overdue' ? 'error' : f === 'due_soon' ? 'warning' : 'primary'}
                    aria-pressed={activitySlaFilter === f}
                    onClick={() => setActivitySlaFilter(f)}
                    sx={{ textTransform: 'none', minWidth: 0 }}
                  >
                    {f === 'all' ? 'All' : f === 'overdue' ? 'Overdue' : 'Due Soon'}
                  </Button>
                ))}
              </Stack>

              {activityError && (
                <Alert
                  severity="error"
                  action={<Button color="inherit" size="small" onClick={() => void loadDashboard()}>Retry</Button>}
                >
                  {activityError}
                </Alert>
              )}

              {!activityError && activity !== null && (() => {
                const SLA_MAP: Record<string, string> = { overdue: 'OVERDUE', due_soon: 'DUE_SOON' };
                const visibleActivity = activitySlaFilter === 'all'
                  ? activity
                  : activity.filter((r) => r.slaStatus === SLA_MAP[activitySlaFilter]);
                if (visibleActivity.length === 0) {
                  return (
                    <Typography variant="body2" color="text.secondary">
                      {activitySlaFilter === 'all' ? 'No recent activity.' : `No tickets matching this filter.`}
                    </Typography>
                  );
                }
                return (
                  <TableContainer>
                    <Table size="small" aria-label="recent activity">
                      <TableHead>
                        <TableRow>
                          <TableCell>Ticket</TableCell>
                          <TableCell>Status</TableCell>
                          <TableCell>SLA</TableCell>
                          <TableCell>Priority</TableCell>
                          <TableCell>Assignee</TableCell>
                          <TableCell>Client</TableCell>
                          <TableCell>Due</TableCell>
                          <TableCell>Updated</TableCell>
                        </TableRow>
                      </TableHead>
                      <TableBody>
                        {visibleActivity.map((row) => (
                          <TableRow key={row.id} hover>
                            <TableCell sx={{ maxWidth: 200, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                              <RouterLink
                                to={`/tickets/${row.id}`}
                                style={{ textDecoration: 'none', color: 'inherit', fontWeight: 500 }}
                              >
                                {row.title}
                              </RouterLink>
                            </TableCell>
                            <TableCell sx={{ whiteSpace: 'nowrap', fontSize: '0.75rem' }}>{row.status.replace(/_/g, ' ')}</TableCell>
                            <TableCell><SlaBadge slaStatus={row.slaStatus} /></TableCell>
                            <TableCell sx={{ fontSize: '0.75rem' }}>{row.priority}</TableCell>
                            <TableCell sx={{ fontSize: '0.75rem', color: 'text.secondary' }}>{row.assigneeName ?? '—'}</TableCell>
                            <TableCell sx={{ fontSize: '0.75rem', color: 'text.secondary' }}>{row.clientName}</TableCell>
                            <TableCell sx={{ fontSize: '0.75rem', color: 'text.secondary', whiteSpace: 'nowrap' }}>
                              {row.activeDueAt ? formatDateTime(row.activeDueAt) : '—'}
                            </TableCell>
                            <TableCell sx={{ fontSize: '0.75rem', color: 'text.secondary', whiteSpace: 'nowrap' }}>
                              {formatDateTime(row.updatedAt)}
                            </TableCell>
                          </TableRow>
                        ))}
                      </TableBody>
                    </Table>
                  </TableContainer>
                );
              })()}
            </CardContent>
          </Card>
        </Grid>

        {/* SLA / Attention summary from summary data */}
        {summary && (summary.overdueTickets > 0 || summary.dueToday > 0) && (() => {
          const hasOverdue = summary.overdueTickets > 0;
          const hasDueToday = summary.dueToday > 0;
          const slaParam = hasOverdue ? 'overdue' : 'due_today';
          const actionLabel = hasOverdue ? 'View overdue →' : 'View due today →';
          return (
            <Grid item xs={12}>
              <Alert
                severity={hasOverdue ? 'error' : 'warning'}
                icon={<WarningAmberIcon />}
                action={
                  <Button component={RouterLink} to={`/tickets?sla=${slaParam}`} color="inherit" size="small">
                    {actionLabel}
                  </Button>
                }
              >
                {hasOverdue && (
                  <span>{summary.overdueTickets} overdue ticket{summary.overdueTickets !== 1 ? 's' : ''}. </span>
                )}
                {hasDueToday && (
                  <span>{summary.dueToday} due today.</span>
                )}
              </Alert>
            </Grid>
          );
        })()}

        <Grid item xs={12}>
          <Divider />
        </Grid>

        {/* Role access card */}
        <Grid item xs={12} md={6}>
          <Card sx={{ height: '100%' }}>
            <CardContent>
              <Typography variant="subtitle2" component="h2" sx={{ mb: 1 }}>
                Your access
              </Typography>
              <Typography variant="body2" color="text.secondary">
                {ROLE_SUMMARIES[user.role]}
              </Typography>
            </CardContent>
          </Card>
        </Grid>

        <Grid item xs={12} md={6}>
          <Card sx={{ height: '100%' }}>
            <CardContent>
              <Typography variant="subtitle2" component="h2" sx={{ mb: 1 }}>
                Account
              </Typography>
              <Stack spacing={0.5}>
                <Typography variant="body2" color="text.secondary">Email: {user.email}</Typography>
                <Typography variant="body2" color="text.secondary">Role: {ROLE_LABELS[user.role]}</Typography>
                <Typography variant="body2" color="text.secondary">Organization: {user.organizationName}</Typography>
              </Stack>
            </CardContent>
          </Card>
        </Grid>

        {showRoster && (
          <Grid item xs={12}>
            <Card>
              <CardContent>
                <Stack
                  direction={{ xs: 'column', sm: 'row' }}
                  spacing={2}
                  alignItems={{ xs: 'flex-start', sm: 'center' }}
                  justifyContent="space-between"
                >
                  <Box>
                    <Typography variant="subtitle2" component="h2" sx={{ mb: 0.5 }}>
                      Organization users
                    </Typography>
                    <Typography variant="body2" color="text.secondary">
                      Review the people who share your organization.
                    </Typography>
                  </Box>
                  <Button component={RouterLink} to="/organization/users" variant="contained" size="small">
                    View roster
                  </Button>
                </Stack>
              </CardContent>
            </Card>
          </Grid>
        )}
      </Grid>
    </Box>
  );
}
