import { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Stack,
  Typography,
} from '@mui/material';

import { useAuth } from '../auth/AuthContext';
import { apiClient, type NotificationJobResponse, type NotificationEventType, type NotificationStatus } from '../services/apiClient';

const EVENT_LABELS: Record<NotificationEventType, string> = {
  NEW_TICKET_SUBMITTED: 'New Ticket Submitted',
  TICKET_ASSIGNED: 'Ticket Assigned',
  CLIENT_COMMENT_ADDED: 'Client Comment Added',
  TICKET_OVERDUE: 'Ticket Overdue',
  TICKET_RESOLVED: 'Ticket Resolved',
  WEEKLY_REPORT_GENERATED: 'Weekly Report Generated',
};

const STATUS_COLOR: Record<NotificationStatus, 'default' | 'success' | 'error'> = {
  PENDING: 'default',
  SENT: 'success',
  FAILED: 'error',
};

function formatDate(iso: string): string {
  return new Date(iso).toLocaleString(undefined, {
    month: 'short', day: 'numeric', year: 'numeric',
    hour: '2-digit', minute: '2-digit',
  });
}

export default function NotificationsPage() {
  const { token } = useAuth();
  const [notifications, setNotifications] = useState<NotificationJobResponse[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(async () => {
    if (!token) return;
    setLoading(true);
    setError(null);
    try {
      const data = await apiClient.listNotifications(token);
      setNotifications(data);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load notifications.');
    } finally {
      setLoading(false);
    }
  }, [token]);

  useEffect(() => { void load(); }, [load]);

  return (
    <Box sx={{ maxWidth: 800 }}>
      <Typography variant="h5" component="h1" sx={{ mb: 3 }}>
        Notification History
      </Typography>

      {loading && (
        <Stack direction="row" alignItems="center" spacing={1}>
          <CircularProgress size={20} />
          <Typography variant="body2" color="text.secondary">Loading notifications…</Typography>
        </Stack>
      )}

      {error && (
        <Alert
          severity="error"
          action={<Button color="inherit" size="small" onClick={() => void load()}>Retry</Button>}
        >
          {error}
        </Alert>
      )}

      {!loading && !error && notifications && notifications.length === 0 && (
        <Typography variant="body2" color="text.secondary">No notification records found.</Typography>
      )}

      {notifications && notifications.length > 0 && (
        <Stack spacing={1.5}>
          {notifications.map((n) => (
            <Box
              key={n.id}
              sx={{ p: 1.5, border: '1px solid', borderColor: 'divider', borderRadius: 1 }}
            >
              <Stack direction="row" alignItems="center" spacing={1} flexWrap="wrap" sx={{ mb: 0.75 }}>
                <Typography variant="body2" fontWeight={600}>
                  {EVENT_LABELS[n.eventType]}
                </Typography>
                <Chip
                  label={n.status}
                  size="small"
                  color={STATUS_COLOR[n.status]}
                />
                <Typography variant="caption" color="text.secondary" sx={{ ml: 'auto' }}>
                  Created: {formatDate(n.createdAt)}
                </Typography>
              </Stack>

              <Stack direction="row" flexWrap="wrap" gap={2}>
                {n.ticketId && (
                  <Typography variant="caption" color="text.secondary">
                    Ticket: <strong>{n.ticketId}</strong>
                  </Typography>
                )}
                {n.reportId && (
                  <Typography variant="caption" color="text.secondary">
                    Report: <strong>{n.reportId}</strong>
                  </Typography>
                )}
                <Typography variant="caption" color="text.secondary">
                  Updated: {formatDate(n.updatedAt)}
                </Typography>
              </Stack>

              {n.payload && n.payload.trim().length > 0 && (
                <Box sx={{ mt: 0.75 }}>
                  <Typography variant="caption" color="text.secondary">Payload: </Typography>
                  <Typography
                    variant="caption"
                    component="span"
                    sx={{ fontFamily: 'monospace', wordBreak: 'break-all' }}
                  >
                    {n.payload}
                  </Typography>
                </Box>
              )}
            </Box>
          ))}
        </Stack>
      )}
    </Box>
  );
}
