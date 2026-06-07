import { useCallback, useEffect, useState } from 'react';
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
  Typography,
} from '@mui/material';

import { useAuth } from '../auth/AuthContext';
import { ROLE_LABELS } from '../auth/roles';
import { apiClient, type AuthUserProfile } from '../services/apiClient';

/**
 * Organization roster. Loads the safe user profiles for the current user's
 * organization via GET /api/organizations/{organizationId}/users, proving
 * same-org visibility for admin/manager/staff. Read-only: no create or edit.
 */
export default function OrganizationUsersPage() {
  const { user, token } = useAuth();
  const [users, setUsers] = useState<AuthUserProfile[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const organizationId = user?.organizationId;

  const loadUsers = useCallback(async () => {
    if (!organizationId || !token) {
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const roster = await apiClient.getOrganizationUsers(organizationId, token);
      setUsers(roster);
    } catch (err) {
      setUsers(null);
      setError(err instanceof Error ? err.message : 'Unable to load organization users.');
    } finally {
      setLoading(false);
    }
  }, [organizationId, token]);

  useEffect(() => {
    void loadUsers();
  }, [loadUsers]);

  return (
    <Box>
      <Stack spacing={0.5} sx={{ mb: 3 }}>
        <Typography variant="h5" component="h1">
          Organization Users
        </Typography>
        <Typography variant="body2" color="text.secondary">
          People in {user?.organizationName ?? 'your organization'}.
        </Typography>
      </Stack>

      {loading && (
        <Stack direction="row" alignItems="center" spacing={1.5}>
          <CircularProgress size={20} />
          <Typography variant="body2" color="text.secondary">
            Loading users…
          </Typography>
        </Stack>
      )}

      {!loading && error && (
        <Alert
          severity="error"
          action={
            <Button color="inherit" size="small" onClick={() => void loadUsers()}>
              Retry
            </Button>
          }
        >
          {error}
        </Alert>
      )}

      {!loading && !error && users && (
        users.length === 0 ? (
          <Typography variant="body2" color="text.secondary">
            No users found for this organization.
          </Typography>
        ) : (
          <TableContainer component={Paper} variant="outlined">
            <Table size="small" aria-label="organization users">
              <TableHead>
                <TableRow>
                  <TableCell>Name</TableCell>
                  <TableCell>Email</TableCell>
                  <TableCell>Role</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {users.map((member) => (
                  <TableRow key={member.id} hover>
                    <TableCell>{member.fullName}</TableCell>
                    <TableCell>{member.email}</TableCell>
                    <TableCell>
                      <Chip
                        label={ROLE_LABELS[member.role]}
                        size="small"
                        variant="outlined"
                      />
                    </TableCell>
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
