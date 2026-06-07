import { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  CircularProgress,
  Divider,
  FormControl,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import ContentCopyIcon from '@mui/icons-material/ContentCopy';
import DownloadIcon from '@mui/icons-material/Download';
import CheckIcon from '@mui/icons-material/Check';

import { useAuth } from '../auth/AuthContext';
import {
  apiClient,
  type WeeklyReportResponse,
  type TicketResponse,
} from '../services/apiClient';

interface ClientOption {
  clientId: string;
  clientName: string;
}

function isoDate(d: Date): string {
  return d.toISOString().slice(0, 10);
}

function defaultPeriod(): { start: string; end: string } {
  const end = new Date();
  end.setHours(0, 0, 0, 0);
  const start = new Date(end);
  start.setDate(start.getDate() - 6);
  return { start: isoDate(start), end: isoDate(end) };
}

/** Format a LocalDate string (YYYY-MM-DD) without UTC-to-local shift. */
function formatLocalDate(iso: string): string {
  const [year, month, day] = iso.split('-').map(Number);
  return new Date(year, month - 1, day).toLocaleDateString(undefined, {
    month: 'short', day: 'numeric', year: 'numeric',
  });
}

/** Format a UTC instant string (ISO 8601 with time). */
function formatDate(iso: string): string {
  return new Date(iso).toLocaleDateString(undefined, {
    month: 'short', day: 'numeric', year: 'numeric',
  });
}

interface PreviewPanelProps {
  report: WeeklyReportResponse;
}

function PreviewPanel({ report }: PreviewPanelProps) {
  const [copied, setCopied] = useState(false);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(report.contentMarkdown);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      // clipboard API unavailable in some environments; silent failure
    }
  };

  const handleDownload = () => {
    const blob = new Blob([report.contentMarkdown], { type: 'text/markdown' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${report.title.replace(/\s+/g, '_')}.md`;
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <Paper variant="outlined" sx={{ p: 2 }}>
      <Stack direction="row" justifyContent="space-between" alignItems="flex-start" sx={{ mb: 1 }}>
        <Box>
          <Typography variant="subtitle1" fontWeight={600}>{report.title}</Typography>
          <Typography variant="caption" color="text.secondary">
            {formatLocalDate(report.periodStart)} – {formatLocalDate(report.periodEnd)} · Client: {report.clientName}
          </Typography>
        </Box>
        <Stack direction="row" spacing={1}>
          <Button
            size="small"
            variant="outlined"
            startIcon={copied ? <CheckIcon /> : <ContentCopyIcon />}
            onClick={() => void handleCopy()}
            aria-label="Copy Markdown to clipboard"
          >
            {copied ? 'Copied' : 'Copy'}
          </Button>
          <Button
            size="small"
            variant="outlined"
            startIcon={<DownloadIcon />}
            onClick={handleDownload}
            aria-label="Download Markdown file"
          >
            Download
          </Button>
        </Stack>
      </Stack>
      <Box
        component="pre"
        sx={{
          mt: 1,
          p: 1.5,
          bgcolor: 'grey.50',
          borderRadius: 1,
          overflowX: 'auto',
          fontSize: '0.8rem',
          fontFamily: 'monospace',
          whiteSpace: 'pre-wrap',
          wordBreak: 'break-word',
          maxHeight: 400,
        }}
        aria-label="Report Markdown preview"
      >
        {report.contentMarkdown}
      </Box>
    </Paper>
  );
}

export default function WeeklyReportPage() {
  const { token } = useAuth();

  const [clients, setClients] = useState<ClientOption[]>([]);
  const [clientsLoading, setClientsLoading] = useState(false);
  const [clientsError, setClientsError] = useState<string | null>(null);

  const [selectedClientId, setSelectedClientId] = useState('');
  const { start: defaultStart, end: defaultEnd } = defaultPeriod();
  const [periodStart, setPeriodStart] = useState(defaultStart);
  const [periodEnd, setPeriodEnd] = useState(defaultEnd);

  const [generating, setGenerating] = useState(false);
  const [generateError, setGenerateError] = useState<string | null>(null);
  const [previewReport, setPreviewReport] = useState<WeeklyReportResponse | null>(null);

  const [history, setHistory] = useState<WeeklyReportResponse[] | null>(null);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState<string | null>(null);

  const loadClients = useCallback(async () => {
    if (!token) return;
    setClientsLoading(true);
    setClientsError(null);
    try {
      const tickets: TicketResponse[] = await apiClient.listTickets(token);
      const seen = new Map<string, string>();
      for (const t of tickets) {
        if (!seen.has(t.clientId)) seen.set(t.clientId, t.clientName);
      }
      setClients(Array.from(seen, ([clientId, clientName]) => ({ clientId, clientName })));
    } catch (err) {
      setClientsError(err instanceof Error ? err.message : 'Unable to load clients.');
    } finally {
      setClientsLoading(false);
    }
  }, [token]);

  const loadHistory = useCallback(async () => {
    if (!token) return;
    setHistoryLoading(true);
    setHistoryError(null);
    try {
      const data = await apiClient.listWeeklyReports(token);
      setHistory(data);
    } catch (err) {
      setHistoryError(err instanceof Error ? err.message : 'Unable to load report history.');
    } finally {
      setHistoryLoading(false);
    }
  }, [token]);

  useEffect(() => {
    void loadClients();
    void loadHistory();
  }, [loadClients, loadHistory]);

  const handleGenerate = async () => {
    if (!token || !selectedClientId || !periodStart || !periodEnd) return;
    setGenerating(true);
    setGenerateError(null);
    setPreviewReport(null);
    try {
      const report = await apiClient.createWeeklyReport(
        { clientId: selectedClientId, periodStart, periodEnd },
        token,
      );
      setPreviewReport(report);
      // Refresh history to show the new entry
      void loadHistory();
    } catch (err) {
      setGenerateError(err instanceof Error ? err.message : 'Failed to generate report.');
    } finally {
      setGenerating(false);
    }
  };

  const canGenerate = Boolean(selectedClientId && periodStart && periodEnd && !generating);

  return (
    <Box>
      <Stack spacing={0.5} sx={{ mb: 3 }}>
        <Typography variant="h5" component="h1">Weekly Client Report</Typography>
        <Typography variant="body2" color="text.secondary">
          Generate a Markdown report summarising activity for a client over the selected period.
        </Typography>
      </Stack>

      {/* Generator form */}
      <Paper variant="outlined" sx={{ p: 2, mb: 3 }}>
        <Typography variant="subtitle2" sx={{ mb: 2 }}>Generate Report</Typography>

        {clientsError && (
          <Alert
            severity="error"
            sx={{ mb: 2 }}
            action={
              <Button color="inherit" size="small" onClick={() => void loadClients()}>
                Retry
              </Button>
            }
          >
            {clientsError}
          </Alert>
        )}

        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} alignItems="flex-end">
          <FormControl size="small" sx={{ minWidth: 200 }} disabled={clientsLoading}>
            <InputLabel id="client-select-label">Client</InputLabel>
            <Select
              labelId="client-select-label"
              label="Client"
              value={selectedClientId}
              onChange={(e) => setSelectedClientId(e.target.value)}
              inputProps={{ 'aria-label': 'Select client' }}
            >
              {clientsLoading && (
                <MenuItem value="" disabled>Loading clients…</MenuItem>
              )}
              {!clientsLoading && clients.length === 0 && (
                <MenuItem value="" disabled>No clients found</MenuItem>
              )}
              {clients.map((c) => (
                <MenuItem key={c.clientId} value={c.clientId}>
                  {c.clientName}
                </MenuItem>
              ))}
            </Select>
          </FormControl>

          <TextField
            label="Period start"
            type="date"
            size="small"
            value={periodStart}
            onChange={(e) => setPeriodStart(e.target.value)}
            InputLabelProps={{ shrink: true }}
            inputProps={{ 'aria-label': 'Period start date' }}
          />
          <TextField
            label="Period end"
            type="date"
            size="small"
            value={periodEnd}
            onChange={(e) => setPeriodEnd(e.target.value)}
            InputLabelProps={{ shrink: true }}
            inputProps={{ 'aria-label': 'Period end date' }}
          />

          <Button
            variant="contained"
            disabled={!canGenerate}
            onClick={() => void handleGenerate()}
            aria-label="Generate Weekly Report"
          >
            {generating ? (
              <Stack direction="row" spacing={1} alignItems="center">
                <CircularProgress size={16} color="inherit" />
                <span>Generating…</span>
              </Stack>
            ) : (
              'Generate Weekly Report'
            )}
          </Button>
        </Stack>

        {generateError && (
          <Alert severity="error" sx={{ mt: 2 }}>
            {generateError}
          </Alert>
        )}
      </Paper>

      {/* Preview */}
      {previewReport && (
        <Box sx={{ mb: 3 }}>
          <Typography variant="subtitle2" sx={{ mb: 1 }}>Preview</Typography>
          <PreviewPanel report={previewReport} />
        </Box>
      )}

      <Divider sx={{ mb: 3 }} />

      {/* History */}
      <Typography variant="subtitle2" sx={{ mb: 1 }}>Report History</Typography>

      {historyLoading && (
        <Stack direction="row" alignItems="center" spacing={1.5}>
          <CircularProgress size={20} />
          <Typography variant="body2" color="text.secondary">Loading history…</Typography>
        </Stack>
      )}

      {!historyLoading && historyError && (
        <Alert
          severity="error"
          action={
            <Button color="inherit" size="small" onClick={() => void loadHistory()}>
              Retry
            </Button>
          }
        >
          {historyError}
        </Alert>
      )}

      {!historyLoading && !historyError && history && (
        history.length === 0 ? (
          <Typography variant="body2" color="text.secondary">No reports generated yet.</Typography>
        ) : (
          <TableContainer component={Paper} variant="outlined">
            <Table size="small" aria-label="report history">
              <TableHead>
                <TableRow>
                  <TableCell>Title</TableCell>
                  <TableCell>Client</TableCell>
                  <TableCell>Period</TableCell>
                  <TableCell>Generated by</TableCell>
                  <TableCell>Created</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {history.map((r) => (
                  <TableRow key={r.id} hover>
                    <TableCell sx={{ maxWidth: 240, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                      {r.title}
                    </TableCell>
                    <TableCell>{r.clientName}</TableCell>
                    <TableCell sx={{ whiteSpace: 'nowrap' }}>
                      {formatLocalDate(r.periodStart)} – {formatLocalDate(r.periodEnd)}
                    </TableCell>
                    <TableCell>{r.generatedByName}</TableCell>
                    <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatDate(r.createdAt)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </TableContainer>
        )
      )}
    </Box>
  );
}
