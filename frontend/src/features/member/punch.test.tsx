import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import '../../i18n/strings/member';
import { PunchCard } from './components/PunchCard';

vi.setConfig({ testTimeout: 45_000 });

type Reply = { status?: number; data?: unknown; errorCode?: string };

const serve = (handler: (c: InternalAxiosRequestConfig) => Reply | undefined) => {
  const calls: string[] = [];
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    calls.push(`${config.method} ${config.url}`);
    const reply = handler(config) ?? { status: 404, errorCode: 'NOT_FOUND' };
    const status = reply.status ?? 200;
    if (status >= 400) {
      const response = { status, statusText: '', headers: {}, config, data: { success: false, errorCode: reply.errorCode, message: 'No' } };
      throw new AxiosError('failed', String(status), config, null, response);
    }
    return { status, statusText: '', headers: {}, config, data: { success: true, data: reply.data } };
  });
  return calls;
};

const tenMinutesAgo = () => new Date(Date.now() - 10 * 60_000).toISOString();
// The API leaves null fields out
const out = { punchInAllowed: true, autoOutMinutes: 180 };
const inside = (checkInAt = tenMinutesAgo()) => ({ visit: { id: 9, memberId: 5, checkInAt, method: 'APP' }, punchInAllowed: false, autoOutMinutes: 180 });

const renderCard = () => renderAt('/app', <Route path="/app" element={<AntdApp><PunchCard /></AntdApp>} />);

describe('member punch card (M7.13)', () => {
  beforeEach(() => signIn('MEMBER'));

  it('punches in with the button and then shows the time inside and Punch out', async () => {
    let state: unknown = out;
    const calls = serve((c) => {
      if (c.url === '/me/attendance/current') return { data: state };
      if (c.url === '/me/attendance/punch-in') {
        state = inside(new Date().toISOString());
        return { data: (state as ReturnType<typeof inside>).visit };
      }
    });
    renderCard();
    expect(await screen.findByRole('heading', { name: 'At the gym?' })).toBeInTheDocument();
    expect(screen.getByText('Or scan the check-in QR at the desk')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Punch in/ }));
    expect(await screen.findByRole('button', { name: /Punch out/ })).toBeInTheDocument();
    expect(calls).toContain('post /me/attendance/punch-in');
    expect(screen.getByText('Counted out automatically after 3 hours')).toBeInTheDocument();
  });

  it('shows how long the member is inside and punches out', async () => {
    let state: unknown = inside();
    const calls = serve((c) => {
      if (c.url === '/me/attendance/current') return { data: state };
      if (c.url === '/me/attendance/punch-out') {
        state = out;
        return { data: { id: 9 } };
      }
    });
    renderCard();
    expect(await screen.findByRole('heading', { name: "You're at the gym" })).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent(/In since .* · 10\s?m/);
    fireEvent.click(screen.getByRole('button', { name: /Punch out/ }));
    expect(await screen.findByRole('button', { name: /Punch in/ })).toBeInTheDocument();
    expect(calls).toContain('post /me/attendance/punch-out');
  });

  it('treats a refused punch-out as already counted out and refreshes', async () => {
    let state: unknown = inside();
    serve((c) => {
      if (c.url === '/me/attendance/current') return { data: state };
      if (c.url === '/me/attendance/punch-out') {
        state = out;
        return { status: 422, errorCode: 'INVALID_STATUS_TRANSITION' };
      }
    });
    renderCard();
    fireEvent.click(await screen.findByRole('button', { name: /Punch out/ }));
    expect(await screen.findByText('You were already counted out.')).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: /Punch in/ })).toBeInTheDocument();
  });

  it('explains why punch in is not possible, and hides the card without the feature', async () => {
    serve((c) => (c.url === '/me/attendance/current' ? { data: { visit: null, punchInAllowed: false, reason: 'FROZEN', autoOutMinutes: 180 } } : undefined));
    const { unmount } = renderCard();
    expect(await screen.findByText('Your membership is frozen, so punch in is paused.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Punch in/ })).not.toBeInTheDocument();
    unmount();

    serve((c) => (c.url === '/me/attendance/current' ? { data: { visit: null, punchInAllowed: false, reason: 'FEATURE_OFF', autoOutMinutes: 180 } } : undefined));
    renderCard();
    await waitFor(() => expect(screen.queryByRole('heading', { name: 'At the gym?' })).not.toBeInTheDocument());
    expect(screen.queryByText(/punch in/i)).not.toBeInTheDocument();
  });

  it("shows today's visit instead of a button once the member has been (one visit a day)", async () => {
    const checkInAt = new Date(new Date().setHours(6, 42, 0, 0)).toISOString();
    const checkOutAt = new Date(new Date().setHours(8, 10, 0, 0)).toISOString();
    serve((c) => (c.url === '/me/attendance/current' ? { data: { punchInAllowed: false, reason: 'DONE_TODAY', autoOutMinutes: 180, todayVisit: { id: 3, checkInAt, checkOutAt } } } : undefined));
    renderCard();
    expect(await screen.findByRole('heading', { name: 'Done for today' })).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent(/In 6:42\sam, out 8:10\sam$/i);
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });

  it('marks the out time as automatic when the visit was not punched out', async () => {
    const checkInAt = new Date(new Date().setHours(6, 42, 0, 0)).toISOString();
    serve((c) => (c.url === '/me/attendance/current' ? { data: { punchInAllowed: false, reason: 'DONE_TODAY', autoOutMinutes: 180, todayVisit: { id: 3, checkInAt } } } : undefined));
    renderCard();
    expect(await screen.findByRole('status')).toHaveTextContent(/In 6:42\sam, out 9:42\sam \(auto\)/i);
  });

  it('shows a refused punch-in (already visited today) as information and refreshes', async () => {
    let state: unknown = out;
    serve((c) => {
      if (c.url === '/me/attendance/current') return { data: state };
      if (c.url === '/me/attendance/punch-in') {
        state = { punchInAllowed: false, reason: 'DONE_TODAY', autoOutMinutes: 180 };
        return { status: 422, errorCode: 'INVALID_STATUS_TRANSITION' };
      }
    });
    renderCard();
    fireEvent.click(await screen.findByRole('button', { name: /Punch in/ }));
    expect(await screen.findByRole('heading', { name: 'Done for today' })).toBeInTheDocument();
    // The server's message is shown as information (the fake server answers "No")
    expect(await screen.findByText('No')).toBeInTheDocument();
  });

  describe('punch-in area (#2, D69)', () => {
    const fenced = { ...out, geofenceRequired: true };
    const useLocation = (success: boolean) => {
      const getCurrentPosition = vi.fn((ok: PositionCallback, fail: PositionErrorCallback) =>
        success
          ? ok({ coords: { latitude: 18.5204303, longitude: 73.8567437, accuracy: 18.4 } } as GeolocationPosition)
          : fail({ code: 1, PERMISSION_DENIED: 1 } as GeolocationPositionError),
      );
      Object.defineProperty(navigator, 'geolocation', { value: { getCurrentPosition }, configurable: true });
      return getCurrentPosition;
    };

    it('says the location is checked, then sends one fix with the punch-in', async () => {
      const locate = useLocation(true);
      let sent: unknown = null;
      serve((c) => {
        if (c.url === '/me/attendance/current') return { data: fenced };
        if (c.url === '/me/attendance/punch-in') {
          sent = JSON.parse(c.data as string);
          return { data: inside(new Date().toISOString()).visit };
        }
      });
      renderCard();
      expect(await screen.findByText('Punch-in checks that you are at the gym. Your location is not saved.')).toBeInTheDocument();
      fireEvent.click(screen.getByRole('button', { name: /Punch in/ }));
      await waitFor(() => expect(sent).toEqual({ latitude: 18.5204303, longitude: 73.8567437, accuracyM: 18 }));
      expect(locate).toHaveBeenCalledTimes(1);
    });

    it('shows the reason and the QR as the other way in when the member is too far', async () => {
      useLocation(true);
      apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
        if (config.url === '/me/attendance/current') return { status: 200, statusText: '', headers: {}, config, data: { success: true, data: fenced } };
        const response = {
          status: 422, statusText: '', headers: {}, config,
          data: { success: false, errorCode: 'LOCATION_TOO_FAR', message: 'You need to be at Kothrud to punch in. At the gym, you can also scan the QR code' },
        };
        throw new AxiosError('failed', '422', config, null, response);
      });
      renderCard();
      fireEvent.click(await screen.findByRole('button', { name: /Punch in/ }));
      const problem = await screen.findByRole('alert');
      expect(problem).toHaveTextContent('You need to be at Kothrud to punch in');
      expect(problem).toHaveTextContent('Scan the check-in QR at the desk with your phone camera instead.');
    });

    it('sends no location when it is denied, so the server can answer with the QR fallback', async () => {
      useLocation(false);
      let body: unknown = 'not sent';
      serve((c) => {
        if (c.url === '/me/attendance/current') return { data: fenced };
        if (c.url === '/me/attendance/punch-in') {
          body = c.data;
          return { status: 422, errorCode: 'LOCATION_REQUIRED' };
        }
      });
      renderCard();
      fireEvent.click(await screen.findByRole('button', { name: /Punch in/ }));
      expect(await screen.findByRole('alert')).toHaveTextContent('Scan the check-in QR');
      expect(body).toBeUndefined();
    });

    it('never asks for the location when the branch has no punch-in area', async () => {
      const locate = useLocation(true);
      let state: unknown = out;
      serve((c) => {
        if (c.url === '/me/attendance/current') return { data: state };
        if (c.url === '/me/attendance/punch-in') {
          state = inside(new Date().toISOString());
          return { data: (state as ReturnType<typeof inside>).visit };
        }
      });
      renderCard();
      fireEvent.click(await screen.findByRole('button', { name: /Punch in/ }));
      expect(await screen.findByRole('button', { name: /Punch out/ })).toBeInTheDocument();
      expect(locate).not.toHaveBeenCalled();
      expect(screen.queryByText(/Your location is not saved/)).not.toBeInTheDocument();
    });
  });
});
