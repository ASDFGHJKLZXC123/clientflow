import { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Stack,
  Typography,
} from '@mui/material';

import { apiClient, type HealthResponse } from '../services/apiClient';

/**
 * System Status page. Polls the backend health contract on mount and renders
 * one of three states: loading, success (with the reported status/service), or
 * an error alert. Both terminal states expose a retry control that re-runs the
 * health check.
 */
export default function StatusPage() {
  const [health, setHealth] = useState<HealthResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const checkHealth = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await apiClient.getHealth();
      setHealth(response);
    } catch (err) {
      setHealth(null);
      setError(err instanceof Error ? err.message : 'Unable to reach the API.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void checkHealth();
  }, [checkHealth]);

  return (
    <Box>
      <Stack spacing={0.5} sx={{ mb: 3 }}>
        <Typography variant="h5" component="h1">
          System Status
        </Typography>
        <Typography variant="body2" color="text.secondary">
          Live check of the backend health contract at GET /api/health.
        </Typography>
      </Stack>

      {loading && (
        <Stack direction="row" alignItems="center" spacing={1.5}>
          <CircularProgress size={20} />
          <Typography variant="body2" color="text.secondary">
            Checking API health…
          </Typography>
        </Stack>
      )}

      {!loading && error && (
        <Alert
          severity="error"
          action={
            <Button color="inherit" size="small" onClick={() => void checkHealth()}>
              Retry
            </Button>
          }
        >
          {error}
        </Alert>
      )}

      {!loading && !error && health && (
        <Card>
          <CardContent>
            <Stack
              direction="row"
              alignItems="center"
              justifyContent="space-between"
              spacing={1}
              sx={{ mb: 1 }}
            >
              <Typography variant="subtitle1" component="h2">
                API Reachable
              </Typography>
              <Chip
                label={health.status}
                size="small"
                color="success"
                variant="outlined"
              />
            </Stack>

            <Typography variant="body2" color="text.secondary">
              Service: {health.service}
            </Typography>

            <Box sx={{ mt: 2 }}>
              <Button variant="outlined" size="small" onClick={() => void checkHealth()}>
                Retry
              </Button>
            </Box>
          </CardContent>
        </Card>
      )}
    </Box>
  );
}
