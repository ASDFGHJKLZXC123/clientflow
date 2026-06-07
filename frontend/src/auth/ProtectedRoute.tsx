import { Box, CircularProgress } from '@mui/material';
import { Navigate, Outlet, useLocation } from 'react-router-dom';

import { useAuth } from './AuthContext';
import type { UserRole } from '../services/apiClient';

interface ProtectedRouteProps {
  /**
   * When set, only these roles may view the nested routes. Authenticated users
   * with any other role are redirected to the dashboard (their default landing).
   */
  allowedRoles?: UserRole[];
}

/**
 * Route guard for authenticated areas. While a stored session is being
 * validated it renders a spinner; unauthenticated visitors are sent to /login
 * (remembering where they were headed), and users lacking an allowed role are
 * bounced to the dashboard.
 */
export default function ProtectedRoute({ allowedRoles }: ProtectedRouteProps) {
  const { status, user } = useAuth();
  const location = useLocation();

  if (status === 'initializing') {
    return (
      <Box
        sx={{
          display: 'flex',
          justifyContent: 'center',
          alignItems: 'center',
          minHeight: '40vh',
        }}
      >
        <CircularProgress />
      </Box>
    );
  }

  if (status === 'unauthenticated' || !user) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  if (allowedRoles && !allowedRoles.includes(user.role)) {
    return <Navigate to="/dashboard" replace />;
  }

  return <Outlet />;
}
