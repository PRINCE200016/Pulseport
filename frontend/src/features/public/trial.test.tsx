import { describe, expect, it } from 'vitest';
import { fireEvent, screen, waitFor } from '@testing-library/react';
import { fail, ok, renderRoute, useServer } from './testing';
import { TrialCheckInPage } from './TrialCheckInPage';
import { LoginPage } from './LoginPage';
import { destinationFor } from '../account/NotificationsPage';

describe('trial guest check-in (#6, D76)', () => {
  it('checks a guest in with the trial code and phone, without an account', async () => {
    let body: unknown = null;
    useServer((config) => {
      body = JSON.parse(config.data as string);
      return config.url === '/public/check-in/qr123/trial'
        ? ok({ alreadyCheckedIn: false, gymName: 'Iron Temple', branchName: 'Kothrud', guestName: 'Kiran', checkInAt: '2026-10-28T07:05:00Z', trialEnd: '2026-10-30' })
        : fail(404, 'NOT_FOUND');
    });
    renderRoute('/check-in/qr123/trial', '/check-in/:token/trial', <TrialCheckInPage />);
    fireEvent.change(await screen.findByLabelText('Trial code'), { target: { value: 'TRL-4821' } });
    fireEvent.change(screen.getByLabelText('Phone'), { target: { value: '+91 98765 43210' } });
    fireEvent.click(screen.getByRole('button', { name: 'Check in' }));

    expect(await screen.findByText('Welcome, Kiran!')).toBeInTheDocument();
    expect(screen.getByText(/Iron Temple, Kothrud/)).toBeInTheDocument();
    expect(screen.getByText(/Your trial runs until/)).toBeInTheDocument();
    expect(body).toEqual({ trialCode: 'TRL-4821', phone: '+91 98765 43210' });
  });

  it('shows the reason when the trial has not started or has ended', async () => {
    useServer(() => fail(422, 'INVALID_STATUS_TRANSITION', { message: 'Your trial ended on 26 Oct' }));
    renderRoute('/check-in/qr123/trial', '/check-in/:token/trial', <TrialCheckInPage />);
    fireEvent.change(await screen.findByLabelText('Trial code'), { target: { value: 'TRL-4821' } });
    fireEvent.change(screen.getByLabelText('Phone'), { target: { value: '9876543210' } });
    fireEvent.click(screen.getByRole('button', { name: 'Check in' }));
    expect(await screen.findByText('Your trial ended on 26 Oct')).toBeInTheDocument();
  });

  it('offers the trial check-in on login only when the branch QR sent the visitor there', async () => {
    useServer(() => ok());
    const { unmount } = renderRoute('/login?next=%2Fapp%2Fcheck-in%2Fqr123', '/login', <LoginPage />);
    expect(await screen.findByRole('link', { name: /Trial pass\? Check in without an account/ })).toHaveAttribute('href', '/check-in/qr123/trial');
    unmount();
    renderRoute('/login', '/login', <LoginPage />);
    await waitFor(() => expect(screen.getByRole('button', { name: 'Log in' })).toBeInTheDocument());
    expect(screen.queryByRole('link', { name: /Trial pass/ })).not.toBeInTheDocument();
  });

  it('sends staff to Enquiries when a trial ends', () => {
    expect(destinationFor('TRIAL_ENDED', 'BRANCH_ADMIN')).toBe('/branch/enquiries');
    expect(destinationFor('TRIAL_ENDED', 'MEMBER')).toBeNull();
  });
});
