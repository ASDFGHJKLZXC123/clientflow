import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

// Mock the API client so the test never touches a live backend.
vi.mock('../services/apiClient', () => ({
  apiClient: {
    getHealth: vi.fn(),
  },
}));

import StatusPage from './StatusPage';
import { apiClient } from '../services/apiClient';

const getHealth = vi.mocked(apiClient.getHealth);

beforeEach(() => {
  getHealth.mockReset();
});

describe('StatusPage', () => {
  it('shows the loading state then the reachable status on success', async () => {
    // Hold the promise open so the loading state is observable before it resolves.
    let resolveHealth: (value: { status: string; service: string }) => void;
    getHealth.mockReturnValue(
      new Promise((resolve) => {
        resolveHealth = resolve;
      }),
    );

    render(<StatusPage />);

    // Loading indicator appears while the request is in flight.
    expect(await screen.findByText(/checking api health/i)).toBeInTheDocument();

    resolveHealth!({ status: 'ok', service: 'clientflow-api' });

    // Success state renders the reachable heading, status chip, and service text.
    expect(await screen.findByText('API Reachable')).toBeInTheDocument();
    expect(screen.getByText('ok')).toBeInTheDocument();
    expect(screen.getByText('Service: clientflow-api')).toBeInTheDocument();
    expect(screen.queryByText(/checking api health/i)).not.toBeInTheDocument();
  });

  it('shows an error alert and recovers when retry succeeds', async () => {
    getHealth
      .mockRejectedValueOnce(new Error('Unable to reach the API.'))
      .mockResolvedValueOnce({ status: 'ok', service: 'clientflow-api' });

    const user = userEvent.setup();
    render(<StatusPage />);

    // Rejection surfaces an error alert with the failure message.
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Unable to reach the API.');

    // Clicking Retry re-runs the health check and renders the success state.
    await user.click(screen.getByRole('button', { name: /retry/i }));

    expect(await screen.findByText('API Reachable')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(getHealth).toHaveBeenCalledTimes(2);
  });
});
