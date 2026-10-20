import { beforeEach, describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import '../../i18n/strings/member';
import CheckInPage from './pages/CheckInPage';

const answer = (status: number, data: unknown) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const body = status >= 400 ? data : { success: true, data };
    const response = { status, statusText: '', headers: {}, config, data: body };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const open = () => renderAt('/app/check-in/abc123', <Route path="/app/check-in/:token" element={<CheckInPage />} />);

describe('self check-in page (M7.3)', () => {
  beforeEach(() => signIn('MEMBER'));

  it('checks in once with the token from the QR and says where', async () => {
    const adapter = answer(200, { alreadyCheckedIn: false, gymName: 'Iron Temple', branchName: 'Kothrud', checkInAt: '2026-10-20T03:30:00Z' });
    open();
    expect(await screen.findByRole('heading', { name: 'You are checked in' })).toBeInTheDocument();
    expect(screen.getByText('Iron Temple · Kothrud')).toBeInTheDocument();
    expect(adapter).toHaveBeenCalledTimes(1);
    expect(JSON.parse(adapter.mock.calls[0][0].data as string)).toEqual({ token: 'abc123' });
  });

  it('says so when the member already checked in today', async () => {
    answer(200, { alreadyCheckedIn: true, gymName: 'Iron Temple', branchName: 'Kothrud', checkInAt: '2026-10-20T03:30:00Z' });
    open();
    expect(await screen.findByRole('heading', { name: 'Already checked in today' })).toBeInTheDocument();
  });

  it('shows the server reason when check-in is refused', async () => {
    answer(403, { success: false, errorCode: 'FORBIDDEN', message: 'Your membership is for another branch' });
    open();
    expect(await screen.findByRole('heading', { name: 'Could not check you in' })).toBeInTheDocument();
    expect(screen.getByText('Your membership is for another branch')).toBeInTheDocument();
  });
});
