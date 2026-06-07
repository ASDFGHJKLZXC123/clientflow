import { useCallback, useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Divider,
  FormControl,
  FormControlLabel,
  FormLabel,
  InputLabel,
  MenuItem,
  Radio,
  RadioGroup,
  Select,
  Stack,
  TextField,
  Typography,
} from '@mui/material';

import { useAuth } from '../auth/AuthContext';
import {
  apiClient,
  type AttachmentResponse,
  type AuthUserProfile,
  type CommentResponse,
  type CommentVisibility,
  type CreateAttachmentRequest,
  type TicketResponse,
  type TicketSlaStatus,
  type TicketStatus,
} from '../services/apiClient';

const SLA_COLOR: Record<TicketSlaStatus, 'default' | 'success' | 'warning' | 'error' | 'info'> = {
  ON_TRACK: 'success',
  DUE_SOON: 'warning',
  OVERDUE: 'error',
  PAUSED_WAITING_ON_CLIENT: 'default',
  RESOLVED: 'info',
};

const SLA_LABEL: Record<TicketSlaStatus, string> = {
  ON_TRACK: 'SLA: On Track',
  DUE_SOON: 'SLA: Due Soon',
  OVERDUE: 'SLA: Overdue',
  PAUSED_WAITING_ON_CLIENT: 'SLA: Paused',
  RESOLVED: 'SLA: Resolved',
};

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

/** Allowed status transitions. TRIAGED->ASSIGNED is done via assign, not status. */
const TRANSITIONS: Partial<Record<TicketStatus, TicketStatus[]>> = {
  NEW: ['TRIAGED'],
  ASSIGNED: ['IN_PROGRESS'],
  IN_PROGRESS: ['READY_FOR_REVIEW', 'BLOCKED', 'WAITING_ON_CLIENT'],
  BLOCKED: ['IN_PROGRESS'],
  WAITING_ON_CLIENT: ['IN_PROGRESS'],
  READY_FOR_REVIEW: ['RESOLVED'],
  RESOLVED: ['CLOSED'],
};

function formatDate(iso: string): string {
  return new Date(iso).toLocaleString(undefined, {
    month: 'short', day: 'numeric', year: 'numeric',
    hour: '2-digit', minute: '2-digit',
  });
}

function LabeledField({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <Box>
      <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mb: 0.25 }}>
        {label}
      </Typography>
      <Typography variant="body2" component="div">{children}</Typography>
    </Box>
  );
}

function CommentThread({ ticketId, canCreate, canCreateInternal }: {
  ticketId: string;
  canCreate: boolean;
  canCreateInternal: boolean;
}) {
  const { token } = useAuth();
  const [comments, setComments] = useState<CommentResponse[] | null>(null);
  const [commentsError, setCommentsError] = useState<string | null>(null);
  const [commentsLoading, setCommentsLoading] = useState(false);

  const [composerBody, setComposerBody] = useState('');
  const [composerVisibility, setComposerVisibility] = useState<CommentVisibility>('CLIENT_VISIBLE');
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const loadComments = useCallback(async () => {
    if (!token) return;
    setCommentsLoading(true);
    setCommentsError(null);
    try {
      const data = await apiClient.listTicketComments(ticketId, token);
      setComments(data);
    } catch (err) {
      setCommentsError(err instanceof Error ? err.message : 'Unable to load comments.');
    } finally {
      setCommentsLoading(false);
    }
  }, [ticketId, token]);

  useEffect(() => { void loadComments(); }, [loadComments]);

  const handleSubmit = async () => {
    if (!token || !composerBody.trim()) return;
    setSubmitting(true);
    setSubmitError(null);
    try {
      const created = await apiClient.createTicketComment(
        ticketId,
        { body: composerBody.trim(), visibility: composerVisibility },
        token,
      );
      setComments((prev) => [...(prev ?? []), created]);
      setComposerBody('');
    } catch (err) {
      setSubmitError(err instanceof Error ? err.message : 'Failed to post comment.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Box sx={{ mt: 4 }}>
      <Divider sx={{ mb: 2 }} />
      <Typography variant="subtitle2" sx={{ mb: 2 }}>Comments</Typography>

      {commentsLoading && (
        <Stack direction="row" alignItems="center" spacing={1} sx={{ mb: 2 }}>
          <CircularProgress size={16} />
          <Typography variant="body2" color="text.secondary">Loading comments…</Typography>
        </Stack>
      )}

      {commentsError && (
        <Alert
          severity="error"
          action={<Button color="inherit" size="small" onClick={() => void loadComments()}>Retry</Button>}
          sx={{ mb: 2 }}
        >
          {commentsError}
        </Alert>
      )}

      {!commentsLoading && !commentsError && comments && comments.length === 0 && (
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>No comments yet.</Typography>
      )}

      {comments && comments.length > 0 && (
        <Stack spacing={1.5} sx={{ mb: 3 }}>
          {comments.map((c) => (
            <Box
              key={c.id}
              sx={{
                p: 1.5,
                borderRadius: 1,
                border: '1px solid',
                borderColor: c.visibility === 'INTERNAL' ? 'warning.light' : 'divider',
                bgcolor: c.visibility === 'INTERNAL' ? 'warning.50' : 'background.paper',
              }}
            >
              <Stack direction="row" alignItems="center" spacing={1} flexWrap="wrap" sx={{ mb: 0.5 }}>
                <Typography variant="caption" fontWeight={600}>{c.authorName}</Typography>
                <Typography variant="caption" color="text.secondary">({c.authorRole})</Typography>
                <Chip
                  label={c.visibility === 'INTERNAL' ? 'Internal note' : 'Client visible'}
                  size="small"
                  color={c.visibility === 'INTERNAL' ? 'warning' : 'default'}
                  variant={c.visibility === 'INTERNAL' ? 'filled' : 'outlined'}
                />
                <Typography variant="caption" color="text.secondary" sx={{ ml: 'auto' }}>
                  {formatDate(c.createdAt)}
                </Typography>
              </Stack>
              <Typography variant="body2" sx={{ whiteSpace: 'pre-wrap', wordBreak: 'break-word' }}>
                {c.body}
              </Typography>
            </Box>
          ))}
        </Stack>
      )}

      {canCreate && (
        <Box component="form" noValidate onSubmit={(e) => { e.preventDefault(); void handleSubmit(); }}>
          <Stack spacing={1.5}>
            {canCreateInternal && (
              <FormControl>
                <FormLabel sx={{ fontSize: '0.75rem' }}>Visibility</FormLabel>
                <RadioGroup
                  row
                  value={composerVisibility}
                  onChange={(e) => setComposerVisibility(e.target.value as CommentVisibility)}
                >
                  <FormControlLabel value="CLIENT_VISIBLE" control={<Radio size="small" />} label="Client visible" />
                  <FormControlLabel value="INTERNAL" control={<Radio size="small" />} label="Internal note" />
                </RadioGroup>
              </FormControl>
            )}
            <TextField
              label="Add a comment"
              multiline
              minRows={2}
              size="small"
              value={composerBody}
              onChange={(e) => setComposerBody(e.target.value)}
              fullWidth
            />
            {submitError && <Alert severity="error" sx={{ py: 0 }}>{submitError}</Alert>}
            <Box>
              <Button
                type="submit"
                variant="contained"
                size="small"
                disabled={!composerBody.trim() || submitting}
              >
                {submitting ? <CircularProgress size={14} /> : 'Post comment'}
              </Button>
            </Box>
          </Stack>
        </Box>
      )}
    </Box>
  );
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

function AttachmentsSection({ ticketId, canCreate }: { ticketId: string; canCreate: boolean }) {
  const { token } = useAuth();
  const [attachments, setAttachments] = useState<AttachmentResponse[] | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const [form, setForm] = useState<CreateAttachmentRequest>({
    fileName: '',
    contentType: '',
    sizeBytes: 0,
    storagePath: '',
  });
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const loadAttachments = useCallback(async () => {
    if (!token) return;
    setLoading(true);
    setLoadError(null);
    try {
      const data = await apiClient.listAttachments(ticketId, token);
      setAttachments(data);
    } catch (err) {
      setLoadError(err instanceof Error ? err.message : 'Unable to load attachments.');
    } finally {
      setLoading(false);
    }
  }, [ticketId, token]);

  useEffect(() => { void loadAttachments(); }, [loadAttachments]);

  const canSubmitAttachment =
    form.fileName.trim() !== '' &&
    form.contentType.trim() !== '' &&
    form.storagePath.trim() !== '' &&
    form.sizeBytes > 0 &&
    !submitting;

  const handleCreate = async () => {
    if (!token) return;
    setSubmitting(true);
    setSubmitError(null);
    try {
      const created = await apiClient.createAttachment(
        ticketId,
        {
          fileName: form.fileName.trim(),
          contentType: form.contentType.trim(),
          sizeBytes: form.sizeBytes,
          storagePath: form.storagePath.trim(),
        },
        token,
      );
      setAttachments((prev) => [...(prev ?? []), created]);
      setForm({ fileName: '', contentType: '', sizeBytes: 0, storagePath: '' });
    } catch (err) {
      setSubmitError(err instanceof Error ? err.message : 'Failed to add attachment.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Box sx={{ mt: 4 }}>
      <Divider sx={{ mb: 2 }} />
      <Typography variant="subtitle2" sx={{ mb: 2 }}>Attachments</Typography>

      {loading && (
        <Stack direction="row" alignItems="center" spacing={1} sx={{ mb: 2 }}>
          <CircularProgress size={16} />
          <Typography variant="body2" color="text.secondary">Loading attachments…</Typography>
        </Stack>
      )}

      {loadError && (
        <Alert
          severity="error"
          action={<Button color="inherit" size="small" onClick={() => void loadAttachments()}>Retry</Button>}
          sx={{ mb: 2 }}
        >
          {loadError}
        </Alert>
      )}

      {!loading && !loadError && attachments && attachments.length === 0 && (
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>No attachments.</Typography>
      )}

      {attachments && attachments.length > 0 && (
        <Stack spacing={1} sx={{ mb: 3 }}>
          {attachments.map((a) => (
            <Box
              key={a.id}
              sx={{ p: 1.5, border: '1px solid', borderColor: 'divider', borderRadius: 1 }}
            >
              <Stack direction="row" flexWrap="wrap" gap={2}>
                <LabeledField label="File name">{a.fileName}</LabeledField>
                <LabeledField label="Content type">{a.contentType}</LabeledField>
                <LabeledField label="Size">{formatBytes(a.sizeBytes)}</LabeledField>
                <LabeledField label="Uploaded by">{a.uploadedByName}</LabeledField>
                <LabeledField label="Created">{formatDate(a.createdAt)}</LabeledField>
                <LabeledField label="Storage path">
                  <Typography
                    variant="body2"
                    component="span"
                    sx={{ fontFamily: 'monospace', wordBreak: 'break-all' }}
                  >
                    {a.storagePath}
                  </Typography>
                </LabeledField>
              </Stack>
            </Box>
          ))}
        </Stack>
      )}

      {canCreate && (
        <Box
          component="form"
          noValidate
          onSubmit={(e) => { e.preventDefault(); void handleCreate(); }}
        >
          <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mb: 1 }}>
            Add attachment metadata
          </Typography>
          <Stack spacing={1.5}>
            <Stack direction="row" flexWrap="wrap" gap={1.5}>
              <TextField
                label="File name"
                size="small"
                value={form.fileName}
                onChange={(e) => setForm((f) => ({ ...f, fileName: e.target.value }))}
                sx={{ flex: '1 1 180px' }}
              />
              <TextField
                label="Content type"
                size="small"
                value={form.contentType}
                onChange={(e) => setForm((f) => ({ ...f, contentType: e.target.value }))}
                sx={{ flex: '1 1 160px' }}
              />
              <TextField
                label="Size (bytes)"
                size="small"
                type="number"
                inputProps={{ min: 1 }}
                value={form.sizeBytes}
                onChange={(e) => setForm((f) => ({ ...f, sizeBytes: Number(e.target.value) }))}
                sx={{ flex: '1 1 120px' }}
              />
              <TextField
                label="Storage path"
                size="small"
                value={form.storagePath}
                onChange={(e) => setForm((f) => ({ ...f, storagePath: e.target.value }))}
                sx={{ flex: '1 1 220px' }}
              />
            </Stack>
            {submitError && <Alert severity="error" sx={{ py: 0 }}>{submitError}</Alert>}
            <Box>
              <Button
                type="submit"
                variant="outlined"
                size="small"
                disabled={!canSubmitAttachment}
              >
                {submitting ? <CircularProgress size={14} /> : 'Add attachment'}
              </Button>
            </Box>
          </Stack>
        </Box>
      )}
    </Box>
  );
}

export default function TicketDetailPage() {
  const { id } = useParams<{ id: string }>();
  const { user, token } = useAuth();
  const [ticket, setTicket] = useState<TicketResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const [orgUsers, setOrgUsers] = useState<AuthUserProfile[] | null>(null);
  const [selectedAssignee, setSelectedAssignee] = useState('');
  const [assignError, setAssignError] = useState<string | null>(null);
  const [assigning, setAssigning] = useState(false);

  const [selectedStatus, setSelectedStatus] = useState<TicketStatus | ''>('');
  const [statusError, setStatusError] = useState<string | null>(null);
  const [transitioning, setTransitioning] = useState(false);

  const loadTicket = useCallback(async () => {
    if (!id || !token) return;
    setLoading(true);
    setError(null);
    try {
      const data = await apiClient.getTicket(id, token);
      setTicket(data);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load ticket.');
    } finally {
      setLoading(false);
    }
  }, [id, token]);

  useEffect(() => { void loadTicket(); }, [loadTicket]);

  const isManager = user?.role === 'COMPANY_MANAGER';
  const isStaff = user?.role === 'STAFF';
  const isPlatformAdmin = user?.role === 'PLATFORM_ADMIN';
  const canCreateComment = !isPlatformAdmin;
  const canCreateInternal = isManager || isStaff;

  // Load org users for manager assignment control
  useEffect(() => {
    if (!isManager || !user?.organizationId || !token) return;
    apiClient
      .getOrganizationUsers(user.organizationId, token)
      .then((users) => setOrgUsers(users.filter((u) => u.role === 'STAFF' || u.role === 'COMPANY_MANAGER')))
      .catch(() => setOrgUsers([]));
  }, [isManager, user?.organizationId, token]);

  const canAssign =
    ticket &&
    isManager &&
    (ticket.status === 'NEW' || ticket.status === 'TRIAGED');

  const isAssignedToMe = ticket?.assigneeId === user?.id;
  const canTransition =
    ticket &&
    ((isManager) || (isStaff && isAssignedToMe));

  const nextStatuses = ticket ? (TRANSITIONS[ticket.status] ?? []) : [];

  const handleAssign = async () => {
    if (!ticket || !selectedAssignee || !token) return;
    setAssigning(true);
    setAssignError(null);
    try {
      const updated = await apiClient.assignTicket(ticket.id, selectedAssignee, token);
      setTicket(updated);
      setSelectedAssignee('');
    } catch (err) {
      setAssignError(err instanceof Error ? err.message : 'Failed to assign ticket.');
    } finally {
      setAssigning(false);
    }
  };

  const handleTransition = async () => {
    if (!ticket || !selectedStatus || !token) return;
    setTransitioning(true);
    setStatusError(null);
    try {
      const updated = await apiClient.transitionTicketStatus(ticket.id, selectedStatus, token);
      setTicket(updated);
      setSelectedStatus('');
    } catch (err) {
      setStatusError(err instanceof Error ? err.message : 'Failed to update status.');
    } finally {
      setTransitioning(false);
    }
  };

  if (loading) {
    return (
      <Stack direction="row" alignItems="center" spacing={1.5} sx={{ mt: 4 }}>
        <CircularProgress size={20} />
        <Typography variant="body2" color="text.secondary">Loading ticket…</Typography>
      </Stack>
    );
  }

  if (error) {
    return (
      <Alert
        severity="error"
        action={<Button color="inherit" size="small" onClick={() => void loadTicket()}>Retry</Button>}
      >
        {error}
      </Alert>
    );
  }

  if (!ticket) return null;

  return (
    <Box sx={{ maxWidth: 720 }}>
      <Stack spacing={0.5} sx={{ mb: 3 }}>
        <Stack direction="row" alignItems="center" spacing={1} flexWrap="wrap">
          <Typography variant="h5" component="h1" sx={{ wordBreak: 'break-word' }}>
            {ticket.title}
          </Typography>
          <Chip
            label={ticket.status.replace(/_/g, ' ')}
            size="small"
            color={STATUS_COLOR[ticket.status]}
          />
          {ticket.slaStatus && (
            <Chip
              label={SLA_LABEL[ticket.slaStatus]}
              size="small"
              color={SLA_COLOR[ticket.slaStatus]}
              aria-label={SLA_LABEL[ticket.slaStatus]}
            />
          )}
        </Stack>
        <Typography variant="caption" color="text.secondary">
          #{ticket.id} · {ticket.organizationName}
        </Typography>
      </Stack>

      <Stack spacing={2} sx={{ mb: 3 }}>
        {ticket.description && (
          <Box>
            <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mb: 0.5 }}>
              Description
            </Typography>
            <Typography variant="body2" sx={{ whiteSpace: 'pre-wrap', wordBreak: 'break-word' }}>
              {ticket.description}
            </Typography>
          </Box>
        )}

        <Stack direction="row" flexWrap="wrap" gap={3}>
          <LabeledField label="Category">{ticket.category.replace(/_/g, ' ')}</LabeledField>
          <LabeledField label="Priority">
            <Chip label={ticket.priority} size="small" variant="outlined" />
          </LabeledField>
          <LabeledField label="Client">{ticket.clientName} ({ticket.clientEmail})</LabeledField>
          <LabeledField label="Assignee">
            {ticket.assigneeName ? `${ticket.assigneeName} (${ticket.assigneeEmail})` : 'Unassigned'}
          </LabeledField>
          <LabeledField label="Created">{formatDate(ticket.createdAt)}</LabeledField>
          <LabeledField label="Updated">{formatDate(ticket.updatedAt)}</LabeledField>
          {ticket.firstResponseDueAt && (
            <LabeledField label="First Response Due">{formatDate(ticket.firstResponseDueAt)}</LabeledField>
          )}
          {ticket.resolutionDueAt && (
            <LabeledField label="Resolution Due">{formatDate(ticket.resolutionDueAt)}</LabeledField>
          )}
        </Stack>
      </Stack>

      {(canAssign || canTransition) && (
        <>
          <Divider sx={{ mb: 3 }} />
          <Stack spacing={2}>
            <Typography variant="subtitle2">Actions</Typography>

            {canAssign && orgUsers && (
              <Stack direction="row" spacing={1} alignItems="flex-start" flexWrap="wrap">
                <FormControl size="small" sx={{ minWidth: 200 }}>
                  <InputLabel id="assignee-label">Assign to</InputLabel>
                  <Select
                    labelId="assignee-label"
                    label="Assign to"
                    value={selectedAssignee}
                    onChange={(e) => setSelectedAssignee(e.target.value)}
                  >
                    {orgUsers.map((u) => (
                      <MenuItem key={u.id} value={u.id}>
                        {u.fullName} ({u.role})
                      </MenuItem>
                    ))}
                  </Select>
                </FormControl>
                <Button
                  variant="outlined"
                  size="small"
                  disabled={!selectedAssignee || assigning}
                  onClick={() => void handleAssign()}
                  sx={{ mt: 0.5 }}
                >
                  {assigning ? <CircularProgress size={14} /> : 'Assign'}
                </Button>
                {assignError && <Alert severity="error" sx={{ py: 0 }}>{assignError}</Alert>}
              </Stack>
            )}

            {canTransition && nextStatuses.length > 0 && (
              <Stack direction="row" spacing={1} alignItems="flex-start" flexWrap="wrap">
                <FormControl size="small" sx={{ minWidth: 200 }}>
                  <InputLabel id="status-label">Move to status</InputLabel>
                  <Select
                    labelId="status-label"
                    label="Move to status"
                    value={selectedStatus}
                    onChange={(e) => setSelectedStatus(e.target.value as TicketStatus)}
                  >
                    {nextStatuses.map((s) => (
                      <MenuItem key={s} value={s}>{s.replace(/_/g, ' ')}</MenuItem>
                    ))}
                  </Select>
                </FormControl>
                <Button
                  variant="outlined"
                  size="small"
                  disabled={!selectedStatus || transitioning}
                  onClick={() => void handleTransition()}
                  sx={{ mt: 0.5 }}
                >
                  {transitioning ? <CircularProgress size={14} /> : 'Update Status'}
                </Button>
                {statusError && <Alert severity="error" sx={{ py: 0 }}>{statusError}</Alert>}
              </Stack>
            )}
          </Stack>
        </>
      )}

      <AttachmentsSection
        ticketId={ticket.id}
        canCreate={!isPlatformAdmin}
      />

      <CommentThread
        ticketId={ticket.id}
        canCreate={canCreateComment}
        canCreateInternal={canCreateInternal}
      />
    </Box>
  );
}
