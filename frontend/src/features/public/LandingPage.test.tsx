import { describe, expect, it } from 'vitest';
import { screen } from '@testing-library/react';
import { LandingPage } from './LandingPage';
import { fail, ok, renderRoute, useServer } from './testing';

describe('LandingPage', () => {
  it('shows active plans with rupee prices and no sign-up action', async () => {
    useServer(() =>
      ok([{ id: 1, name: 'Starter Monthly', billingCycle: 'MONTHLY', price: 999, maxBranches: 1, maxMembers: 200, aiBuddyEnabled: false }]),
    );
    renderRoute('/', '/', <LandingPage />);
    expect(screen.getByRole('heading', { level: 1, name: 'Run every branch of your gym from one place.' })).toBeInTheDocument();
    expect(await screen.findByRole('heading', { name: 'Starter Monthly' })).toBeInTheDocument();
    expect(screen.getByText('₹999')).toBeInTheDocument();
    expect(screen.getByText('Up to 200 members')).toBeInTheDocument();
    expect(screen.queryByText(/sign up/i)).not.toBeInTheDocument();
  });

  it('falls back to contact when plans fail', async () => {
    useServer(() => fail(500, 'INTERNAL_ERROR'));
    renderRoute('/', '/', <LandingPage />);
    expect(await screen.findByText('Contact us for pricing')).toBeInTheDocument();
  });
});
