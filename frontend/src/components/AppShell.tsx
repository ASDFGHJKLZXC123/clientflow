import { useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import {
  AppBar,
  Box,
  Button,
  Chip,
  Container,
  Drawer,
  IconButton,
  List,
  ListItemButton,
  ListItemText,
  Stack,
  Toolbar,
  Typography,
} from '@mui/material';
import MenuIcon from '@mui/icons-material/Menu';
import LogoutIcon from '@mui/icons-material/Logout';

import { useAuth } from '../auth/AuthContext';
import { ROLE_LABELS, canCreateTicket, canViewRoster, canViewReports, canViewNotifications } from '../auth/roles';

const DRAWER_WIDTH = 240;

interface NavItem {
  label: string;
  to: string;
  /** Match the path exactly (used for the index route '/'). */
  end?: boolean;
}

/**
 * Builds the navigation list for the current session. Overview and System
 * Status are always public; the authenticated items appear only once signed in,
 * and the roster link is hidden from roles that cannot view it (CLIENT_USER).
 */
function useNavItems(): NavItem[] {
  const { status, user } = useAuth();
  const items: NavItem[] = [
    { label: 'Overview', to: '/', end: true },
    { label: 'System Status', to: '/status' },
  ];
  if (status === 'authenticated' && user) {
    items.push({ label: 'Dashboard', to: '/dashboard' });
    items.push({ label: 'Tickets', to: '/tickets' });
    if (canCreateTicket(user.role)) {
      items.push({ label: 'New Ticket', to: '/tickets/new' });
    }
    if (canViewRoster(user.role)) {
      items.push({ label: 'Organization Users', to: '/organization/users' });
    }
    if (canViewReports(user.role)) {
      items.push({ label: 'Reports', to: '/reports/weekly' });
    }
    if (canViewNotifications(user.role)) {
      items.push({ label: 'Notifications', to: '/notifications' });
    }
  }
  return items;
}

/**
 * Application frame: top AppBar (with the current user + logout), a responsive
 * left navigation drawer whose items adapt to the signed-in role, and the routed
 * page content rendered through <Outlet />. The drawer is permanent on md+
 * screens and a temporary overlay on small screens.
 */
export default function AppShell() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const { status, user, logout } = useAuth();
  const navigate = useNavigate();
  const navItems = useNavItems();

  const closeMobile = () => setMobileOpen(false);

  const handleLogout = () => {
    closeMobile();
    logout();
    navigate('/login', { replace: true });
  };

  const navList = (
    <Box sx={{ overflow: 'auto' }}>
      <List>
        {navItems.map((item) => (
          <ListItemButton
            key={item.to}
            component={NavLink}
            to={item.to}
            end={item.end}
            onClick={closeMobile}
            sx={{
              '&.active': {
                bgcolor: 'action.selected',
                borderRight: 3,
                borderColor: 'primary.main',
              },
              '&.active .MuiListItemText-primary': {
                color: 'primary.main',
                fontWeight: 600,
              },
            }}
          >
            <ListItemText primary={item.label} />
          </ListItemButton>
        ))}
      </List>
    </Box>
  );

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh' }}>
      <AppBar position="fixed" sx={{ zIndex: (theme) => theme.zIndex.drawer + 1 }}>
        <Toolbar>
          <IconButton
            color="inherit"
            aria-label="open navigation"
            edge="start"
            onClick={() => setMobileOpen((open) => !open)}
            sx={{ mr: 2, display: { md: 'none' } }}
          >
            <MenuIcon />
          </IconButton>
          <Typography variant="h6" component="div" noWrap sx={{ flexGrow: 1 }}>
            ClientFlow
          </Typography>

          {status === 'authenticated' && user ? (
            <Stack direction="row" alignItems="center" spacing={1.5}>
              <Box sx={{ textAlign: 'right', display: { xs: 'none', sm: 'block' } }}>
                <Typography variant="body2" noWrap sx={{ lineHeight: 1.2 }}>
                  {user.fullName}
                </Typography>
                <Typography variant="caption" sx={{ opacity: 0.8 }} noWrap>
                  {user.organizationName}
                </Typography>
              </Box>
              <Chip
                label={ROLE_LABELS[user.role]}
                size="small"
                sx={{
                  color: 'inherit',
                  borderColor: 'rgba(255, 255, 255, 0.5)',
                  display: { xs: 'none', sm: 'inline-flex' },
                }}
                variant="outlined"
              />
              <Button
                color="inherit"
                size="small"
                onClick={handleLogout}
                startIcon={<LogoutIcon />}
              >
                Logout
              </Button>
            </Stack>
          ) : (
            status === 'unauthenticated' && (
              <Button
                color="inherit"
                size="small"
                component={NavLink}
                to="/login"
              >
                Sign in
              </Button>
            )
          )}
        </Toolbar>
      </AppBar>

      {/* Navigation: temporary overlay on xs/sm, permanent column on md+. */}
      <Box
        component="nav"
        sx={{ width: { md: DRAWER_WIDTH }, flexShrink: { md: 0 } }}
        aria-label="navigation"
      >
        <Drawer
          variant="temporary"
          open={mobileOpen}
          onClose={closeMobile}
          ModalProps={{ keepMounted: true }}
          sx={{
            display: { xs: 'block', md: 'none' },
            '& .MuiDrawer-paper': {
              width: DRAWER_WIDTH,
              boxSizing: 'border-box',
            },
          }}
        >
          {/* Spacer that matches the AppBar height so the list sits below it. */}
          <Toolbar />
          {navList}
        </Drawer>

        <Drawer
          variant="permanent"
          open
          sx={{
            display: { xs: 'none', md: 'block' },
            '& .MuiDrawer-paper': {
              width: DRAWER_WIDTH,
              boxSizing: 'border-box',
            },
          }}
        >
          {/* Spacer that matches the AppBar height so the list sits below it. */}
          <Toolbar />
          {navList}
        </Drawer>
      </Box>

      <Box
        component="main"
        sx={{ flexGrow: 1, minWidth: 0, width: { xs: '100%', md: `calc(100% - ${DRAWER_WIDTH}px)` } }}
      >
        {/* Spacer that offsets the fixed AppBar so content fits below it. */}
        <Toolbar />
        <Container maxWidth="lg" sx={{ py: 3 }}>
          <Outlet />
        </Container>
      </Box>
    </Box>
  );
}
