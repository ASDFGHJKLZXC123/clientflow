import { Box, Button, Card, CardContent, Chip, Grid, Stack, Typography } from '@mui/material';
import { Link as RouterLink } from 'react-router-dom';

import { useAuth } from '../auth/AuthContext';

interface CapabilityCard {
  title: string;
  /** Short status word shown as a Chip in the card header. */
  status: string;
  description: string;
  /** Concrete building blocks delivered in this Capstone 2 slice. */
  details: string[];
}

/**
 * The authentication building blocks delivered in Capstone 2. This slice layers
 * identity and access control on top of the Capstone 1 foundation.
 */
const CAPABILITY_CARDS: CapabilityCard[] = [
  {
    title: 'Authentication',
    status: 'Live',
    description: 'Email + password sign-in that exchanges credentials for a bearer token.',
    details: ['POST /api/auth/login', 'GET /api/auth/me', 'Demo accounts per role'],
  },
  {
    title: 'Session Persistence',
    status: 'Live',
    description: 'The token and profile survive refreshes and are re-validated on load.',
    details: ['Token stored locally', 'Restored via /api/auth/me', 'Logout clears the session'],
  },
  {
    title: 'Role-Aware Access',
    status: 'Live',
    description: 'Navigation and routes adapt to the signed-in role.',
    details: ['Protected routes', 'Role-gated navigation', 'Four user roles'],
  },
  {
    title: 'Organization Roster',
    status: 'Live',
    description: 'Same-org user visibility for admin, manager, and staff.',
    details: ['GET /api/organizations/{id}/users', 'Safe profiles only', 'Hidden from clients'],
  },
];

/**
 * Operational overview of the Capstone 2 authentication slice. Summarizes the
 * delivered building blocks and offers a contextual entry point depending on
 * whether the visitor is signed in.
 */
export default function HomePage() {
  const { status, user } = useAuth();
  const isAuthenticated = status === 'authenticated' && Boolean(user);

  return (
    <Box>
      <Stack spacing={0.5} sx={{ mb: 3 }}>
        <Typography variant="h5" component="h1">
          Authentication & Access
        </Typography>
        <Typography variant="body2" color="text.secondary">
          Capstone 2 adds identity and role-based access to the Capstone 1
          foundation: sign-in, session persistence, protected routes, and same-org
          user visibility.
        </Typography>
        <Box sx={{ pt: 1.5 }}>
          {isAuthenticated ? (
            <Button component={RouterLink} to="/dashboard" variant="contained" size="small">
              Go to dashboard
            </Button>
          ) : (
            <Button component={RouterLink} to="/login" variant="contained" size="small">
              Sign in
            </Button>
          )}
        </Box>
      </Stack>

      <Grid container spacing={2}>
        {CAPABILITY_CARDS.map((card) => (
          <Grid item xs={12} sm={6} md={3} key={card.title}>
            <Card sx={{ height: '100%' }}>
              <CardContent>
                <Stack
                  direction="row"
                  alignItems="center"
                  justifyContent="space-between"
                  spacing={1}
                  sx={{ mb: 1 }}
                >
                  <Typography variant="subtitle2" component="h2">
                    {card.title}
                  </Typography>
                  <Chip label={card.status} size="small" color="default" variant="outlined" />
                </Stack>

                <Typography variant="body2" color="text.secondary" sx={{ mb: 1.5 }}>
                  {card.description}
                </Typography>

                <Stack spacing={0.5}>
                  {card.details.map((detail) => (
                    <Typography key={detail} variant="caption" color="text.secondary">
                      • {detail}
                    </Typography>
                  ))}
                </Stack>
              </CardContent>
            </Card>
          </Grid>
        ))}
      </Grid>

      <Box sx={{ mt: 3 }}>
        <Typography variant="caption" color="text.secondary">
          Use System Status to confirm the API is reachable. Later capstones build
          on this slice, adding tickets, comments, SLA tracking, and reports.
        </Typography>
      </Box>
    </Box>
  );
}
