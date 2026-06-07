import { Box, Button, Typography } from '@mui/material';
import { Link } from 'react-router-dom';

/**
 * Fallback page rendered for unmatched routes. Shows a 404 message and a button
 * that returns the user to the application root.
 */
export default function NotFoundPage() {
  return (
    <Box sx={{ textAlign: 'center', py: 8 }}>
      <Typography variant="h2" component="h1" gutterBottom>
        404
      </Typography>
      <Typography variant="h6" color="text.secondary" sx={{ mb: 3 }}>
        Page not found
      </Typography>
      <Button component={Link} to="/" variant="contained">
        Return home
      </Button>
    </Box>
  );
}
