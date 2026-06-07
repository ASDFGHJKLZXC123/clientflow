import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  CircularProgress,
  FormControl,
  FormHelperText,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography,
} from '@mui/material';

import { useAuth } from '../auth/AuthContext';
import { apiClient, type TicketCategory, type TicketPriority } from '../services/apiClient';

const CATEGORIES: TicketCategory[] = ['BUG', 'FEATURE_REQUEST', 'BILLING', 'SUPPORT', 'ONBOARDING', 'GENERAL'];
const PRIORITIES: TicketPriority[] = ['LOW', 'MEDIUM', 'HIGH', 'URGENT'];

const CATEGORY_LABELS: Record<TicketCategory, string> = {
  BUG: 'Bug',
  FEATURE_REQUEST: 'Feature Request',
  BILLING: 'Billing',
  SUPPORT: 'Support',
  ONBOARDING: 'Onboarding',
  GENERAL: 'General',
};

export default function CreateTicketPage() {
  const { token } = useAuth();
  const navigate = useNavigate();

  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [category, setCategory] = useState<TicketCategory | ''>('');
  const [priority, setPriority] = useState<TicketPriority | ''>('');
  const [submitting, setSubmitting] = useState(false);
  const [apiError, setApiError] = useState<string | null>(null);
  const [touched, setTouched] = useState({ title: false, category: false, priority: false });

  const titleError = touched.title && title.trim().length === 0 ? 'Title is required.' : null;
  const categoryError = touched.category && !category ? 'Category is required.' : null;
  const priorityError = touched.priority && !priority ? 'Priority is required.' : null;

  const canSubmit = title.trim() && category && priority;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setTouched({ title: true, category: true, priority: true });
    if (!canSubmit || !token) return;

    setSubmitting(true);
    setApiError(null);
    try {
      const ticket = await apiClient.createTicket(
        {
          title: title.trim(),
          description: description.trim() || undefined,
          category: category as TicketCategory,
          priority: priority as TicketPriority,
        },
        token,
      );
      navigate(`/tickets/${ticket.id}`, { replace: true });
    } catch (err) {
      setApiError(err instanceof Error ? err.message : 'Failed to create ticket.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Box>
      <Stack spacing={0.5} sx={{ mb: 3 }}>
        <Typography variant="h5" component="h1">New Ticket</Typography>
        <Typography variant="body2" color="text.secondary">Submit a support or service request.</Typography>
      </Stack>

      <Box component="form" onSubmit={(e) => void handleSubmit(e)} noValidate sx={{ maxWidth: 600 }}>
        <Stack spacing={3}>
          {apiError && <Alert severity="error">{apiError}</Alert>}

          <TextField
            label="Title"
            required
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            onBlur={() => setTouched((t) => ({ ...t, title: true }))}
            error={Boolean(titleError)}
            helperText={titleError}
            inputProps={{ maxLength: 200 }}
          />

          <TextField
            label="Description"
            multiline
            minRows={3}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
          />

          <FormControl required error={Boolean(categoryError)}>
            <InputLabel id="category-label">Category</InputLabel>
            <Select
              labelId="category-label"
              label="Category"
              value={category}
              onChange={(e) => setCategory(e.target.value as TicketCategory)}
              onBlur={() => setTouched((t) => ({ ...t, category: true }))}
            >
              {CATEGORIES.map((c) => (
                <MenuItem key={c} value={c}>{CATEGORY_LABELS[c]}</MenuItem>
              ))}
            </Select>
            {categoryError && <FormHelperText>{categoryError}</FormHelperText>}
          </FormControl>

          <FormControl required error={Boolean(priorityError)}>
            <InputLabel id="priority-label">Priority</InputLabel>
            <Select
              labelId="priority-label"
              label="Priority"
              value={priority}
              onChange={(e) => setPriority(e.target.value as TicketPriority)}
              onBlur={() => setTouched((t) => ({ ...t, priority: true }))}
            >
              {PRIORITIES.map((p) => (
                <MenuItem key={p} value={p}>{p.charAt(0) + p.slice(1).toLowerCase()}</MenuItem>
              ))}
            </Select>
            {priorityError && <FormHelperText>{priorityError}</FormHelperText>}
          </FormControl>

          <Stack direction="row" spacing={2}>
            <Button
              type="submit"
              variant="contained"
              disabled={submitting}
              startIcon={submitting ? <CircularProgress size={16} /> : null}
            >
              {submitting ? 'Submitting…' : 'Submit Ticket'}
            </Button>
            <Button variant="outlined" onClick={() => navigate('/tickets')} disabled={submitting}>
              Cancel
            </Button>
          </Stack>
        </Stack>
      </Box>
    </Box>
  );
}
