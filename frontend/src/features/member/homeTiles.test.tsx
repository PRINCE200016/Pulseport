import { beforeEach, describe, expect, it, vi } from 'vitest';
import { screen, waitFor } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { App as AntdApp } from 'antd';
import { type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import '../../i18n/strings/member';
import { HomePage } from './pages/HomePage';

vi.setConfig({ testTimeout: 45_000 });

const serve = (home: unknown, features: string[]) => {
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const data =
      config.url === '/me/home' ? home
        : config.url === '/auth/me' ? { id: 1, role: 'MEMBER', planFeatures: features }
          : config.url === '/me/profile' ? { fullName: 'Rahul Sharma', gymName: 'Iron Temple', branchName: 'Baner' }
            : config.url === '/me/plans' ? []
              : config.url === '/me/attendance' ? { attendanceEnabled: false, visits: { items: [], totalItems: 0 } }
                : config.url === '/me/attendance/current' ? { punchInAllowed: false, reason: 'FEATURE_OFF', autoOutMinutes: 180 }
                  : config.url === '/me/announcements' ? { items: [], totalItems: 0 }
                    : config.url === '/me/progress' ? { days: [] }
                  : {};
    return { status: 200, statusText: '', headers: {}, config, data: { success: true, data } };
  });
};

const today = { steps: 0, sleepMinutes: 0, waterGlasses: 0, logged: false };
const renderHome = () => renderAt('/app', <Route path="/app" element={<AntdApp><HomePage /></AntdApp>} />);

describe('member Home (D63)', () => {
  beforeEach(() => signIn('MEMBER'));

  it('puts one clear card first when the member has no running membership', async () => {
    serve({ fullName: 'Rahul Sharma', date: '2026-10-24', today, membership: { state: 'EXPIRED', alert: true } }, []);
    renderHome();
    expect(await screen.findByRole('heading', { name: 'Your membership has ended' })).toBeInTheDocument();
    expect(screen.getByText('Contact your gym to renew. Your history stays safe.')).toBeInTheDocument();
  });

  it('shows the gym features as tiles, only those in the plan, and no ended card while covered', async () => {
    serve({ fullName: 'Rahul Sharma', date: '2026-10-24', today, membership: { state: 'ACTIVE', paidUntil: '2026-12-31' } }, ['CLASSES']);
    renderHome();
    expect(await screen.findByRole('heading', { name: 'Your gym' })).toBeInTheDocument();
    await waitFor(() => expect(screen.getByRole('link', { name: /Classes.*Book a group class/ })).toHaveAttribute('href', '/app/classes'));
    expect(screen.getByRole('link', { name: /Membership.*Paid until/ })).toHaveAttribute('href', '/app/me/membership');
    expect(screen.queryByRole('link', { name: /My plan/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Invite friends/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Your membership has ended' })).not.toBeInTheDocument();
  });
});
