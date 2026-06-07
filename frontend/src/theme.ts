import { createTheme } from '@mui/material/styles';

/**
 * Restrained, professional theme for the ClientFlow foundation shell.
 * Muted navy primary, neutral surfaces, low elevation, no shouty accents.
 */
const theme = createTheme({
  palette: {
    mode: 'light',
    primary: { main: '#1f3a5f' },
    secondary: { main: '#43677f' },
    background: { default: '#f4f6f8', paper: '#ffffff' },
    success: { main: '#2e7d32' },
    warning: { main: '#b26a00' },
    error: { main: '#c62828' },
    text: { primary: '#1b242c', secondary: '#5a6671' },
  },
  shape: { borderRadius: 8 },
  typography: {
    fontFamily:
      '"Inter", "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif',
    h5: { fontWeight: 600 },
    h6: { fontWeight: 600 },
    subtitle2: { fontWeight: 600 },
    button: { textTransform: 'none', fontWeight: 600 },
  },
  components: {
    MuiAppBar: {
      defaultProps: { elevation: 0, color: 'primary' },
      styleOverrides: {
        root: { borderBottom: '1px solid rgba(255, 255, 255, 0.12)' },
      },
    },
    MuiCard: {
      defaultProps: { variant: 'outlined' },
    },
    MuiDrawer: {
      styleOverrides: {
        paper: { borderRight: '1px solid rgba(0, 0, 0, 0.08)' },
      },
    },
  },
});

export default theme;
