import { BrowserRouter, Route, Routes } from 'react-router-dom';

import AppShell from './components/AppShell';
import { AuthProvider } from './auth/AuthContext';
import ProtectedRoute from './auth/ProtectedRoute';
import { ROSTER_ROLES, TICKET_CREATE_ROLES, REPORT_ROLES, NOTIFICATION_ROLES } from './auth/roles';
import HomePage from './pages/HomePage';
import StatusPage from './pages/StatusPage';
import LoginPage from './pages/LoginPage';
import DashboardPage from './pages/DashboardPage';
import OrganizationUsersPage from './pages/OrganizationUsersPage';
import TicketListPage from './pages/TicketListPage';
import CreateTicketPage from './pages/CreateTicketPage';
import TicketDetailPage from './pages/TicketDetailPage';
import WeeklyReportPage from './pages/WeeklyReportPage';
import NotificationsPage from './pages/NotificationsPage';
import NotFoundPage from './pages/NotFoundPage';

/**
 * Application routing. The AuthProvider wraps the router so every route can read
 * the session. /login stands alone (full-screen); everything else renders inside
 * the AppShell frame. Overview and System Status stay public, while the
 * dashboard and organization roster sit behind ProtectedRoute — the roster
 * additionally restricted to roles that may view it.
 */
export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route element={<AppShell />}>
            <Route index element={<HomePage />} />
            <Route path="status" element={<StatusPage />} />
            <Route element={<ProtectedRoute />}>
              <Route path="dashboard" element={<DashboardPage />} />
            </Route>
            <Route element={<ProtectedRoute allowedRoles={ROSTER_ROLES} />}>
              <Route path="organization/users" element={<OrganizationUsersPage />} />
            </Route>
            <Route element={<ProtectedRoute />}>
              <Route path="tickets" element={<TicketListPage />} />
              <Route path="tickets/:id" element={<TicketDetailPage />} />
            </Route>
            <Route element={<ProtectedRoute allowedRoles={TICKET_CREATE_ROLES} />}>
              <Route path="tickets/new" element={<CreateTicketPage />} />
            </Route>
            <Route element={<ProtectedRoute allowedRoles={REPORT_ROLES} />}>
              <Route path="reports/weekly" element={<WeeklyReportPage />} />
            </Route>
            <Route element={<ProtectedRoute allowedRoles={NOTIFICATION_ROLES} />}>
              <Route path="notifications" element={<NotificationsPage />} />
            </Route>
            <Route path="*" element={<NotFoundPage />} />
          </Route>
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
