import { beforeEach, describe, expect, it, vi } from 'vitest';
import { screen, within } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import '../../i18n/strings/member';
import InvitePage from './pages/InvitePage';

vi.setConfig({ testTimeout: 45_000 });

const serve = (handler: (c: InternalAxiosRequestConfig) => unknown) => {
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => ({ status: 200, statusText: '', headers: {}, config, data: { success: true, data: handler(config) } }));
};

const mine = {
  code: 'K7M2QX9P',
  link: 'https://pulseport.example/join/abc?ref=K7M2QX9P',
  rewardDays: 7,
  daysEarned: 7,
  referrals: [
    { friendName: 'Rahul S.', status: 'REWARDED', rewardDays: 7, createdAt: '2026-10-20T10:00:00Z' },
    { friendName: 'Neha K.', status: 'PENDING', createdAt: '2026-10-22T10:00:00Z' },
  ],
};

describe('member invite friends (M7.8)', () => {
  beforeEach(() => signIn('MEMBER'));

  it('shows the code, a WhatsApp share with the link, the reward and friends', async () => {
    serve((c) => (c.url === '/me/referrals' ? mine : undefined));
    renderAt('/app/me/invite', <Route path="/app/me/invite" element={<InvitePage />} />);
    expect(await screen.findByText('K7M2QX9P')).toBeInTheDocument();
    expect(screen.getByText('Get 7 free days for every friend who joins')).toBeInTheDocument();
    const whatsapp = screen.getByRole('link', { name: /Send on WhatsApp/ });
    expect(decodeURIComponent(whatsapp.getAttribute('href') ?? '')).toContain(mine.link);
    expect(screen.getByText('You earned 7 free days')).toBeInTheDocument();

    const rahul = screen.getByText('Rahul S.').closest('li')!;
    expect(within(rahul).getByText('Reward given')).toBeInTheDocument();
    expect(within(rahul).getByText(/\+7 days/)).toBeInTheDocument();
    expect(within(screen.getByText('Neha K.').closest('li')!).getByText('Waiting for approval')).toBeInTheDocument();
  });

  it('works when the gym gives no reward and nobody joined yet', async () => {
    serve(() => ({ ...mine, rewardDays: 0, daysEarned: 0, referrals: [] }));
    renderAt('/app/me/invite', <Route path="/app/me/invite" element={<InvitePage />} />);
    expect(await screen.findByText('Bring your friends to your gym')).toBeInTheDocument();
    expect(screen.getByText('No friends yet')).toBeInTheDocument();
  });
});
