import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { renderAt, signIn } from '../../test/render';
import '../../i18n/strings/member';
import MembershipPage from '../../features/member/pages/MembershipPage';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { paymentOf } from '../../features/staff/MembershipFields';
import { opensOutsideApp, ReceiptButton } from './ReceiptButton';

const native = vi.hoisted(() => ({ on: false }));
vi.mock('@capacitor/core', async (actual) => {
  const real = await actual<typeof import('@capacitor/core')>();
  return { ...real, Capacitor: { ...real.Capacitor, isNativePlatform: () => native.on } };
});

type Handler = (c: InternalAxiosRequestConfig) => { status?: number; data: unknown } | undefined;
const serve = (handler: Handler) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const reply = handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: 'No' } };
    const status = reply.status ?? 200;
    const response = { status, statusText: '', headers: {}, config, data: reply.data };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const renderButton = (scope: 'manage' | 'me' = 'manage') =>
  render(
    <AntdApp>
      <ReceiptButton scope={scope} membershipId={77} receiptNo="R00042" />
    </AntdApp>,
  );

describe('payment of a membership (#4, D70)', () => {
  it('sends a mode only with an amount above 0, Cash unless chosen', () => {
    expect(paymentOf(1500, undefined)).toEqual({ amount: 1500, paymentMode: 'CASH' });
    expect(paymentOf(1500, 'UPI')).toEqual({ amount: 1500, paymentMode: 'UPI' });
    expect(paymentOf(0, 'UPI')).toEqual({ amount: 0, paymentMode: undefined });
    expect(paymentOf(null, 'CARD')).toEqual({ amount: undefined, paymentMode: undefined });
  });
});

describe('receipt button (#4, D70)', () => {
  const share = vi.fn();
  beforeEach(() => {
    native.on = false;
    share.mockReset().mockResolvedValue(undefined);
  });
  afterEach(() => {
    Object.defineProperty(navigator, 'canShare', { value: undefined, configurable: true });
    Object.defineProperty(navigator, 'share', { value: undefined, configurable: true });
  });

  it('shares the PDF in the language of the app when the phone can share files', async () => {
    Object.defineProperty(navigator, 'canShare', { value: () => true, configurable: true });
    Object.defineProperty(navigator, 'share', { value: share, configurable: true });
    const adapter = serve((c) => (c.url === '/manage/memberships/77/receipt' ? { data: new Blob(['%PDF'], { type: 'application/pdf' }) } : undefined));
    renderButton();
    fireEvent.click(screen.getByRole('button', { name: 'Receipt R00042' }));

    await waitFor(() => expect(share).toHaveBeenCalledTimes(1));
    const { files, title } = share.mock.calls[0][0] as { files: File[]; title: string };
    expect(files[0].name).toBe('receipt-R00042.pdf');
    expect(files[0].type).toBe('application/pdf');
    expect(title).toBe('Payment receipt R00042');
    expect(adapter.mock.calls[0][0]).toMatchObject({ params: { lang: 'en' }, responseType: 'blob' });
  });

  it('downloads the PDF when the browser cannot share files', async () => {
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    URL.createObjectURL = vi.fn(() => 'blob:receipt');
    URL.revokeObjectURL = vi.fn();
    serve((c) => (c.url === '/me/memberships/77/receipt' ? { data: new Blob(['%PDF'], { type: 'application/pdf' }) } : undefined));
    renderButton('me');
    fireEvent.click(screen.getByRole('button', { name: 'Receipt R00042' }));

    await waitFor(() => expect(click).toHaveBeenCalledTimes(1));
    expect((click.mock.contexts[0] as HTMLAnchorElement).download).toBe('receipt-R00042.pdf');
    click.mockRestore();
  });

  it('shows the server message when there is no receipt', async () => {
    serve(() => ({
      status: 404,
      data: new Blob([JSON.stringify({ success: false, errorCode: 'NOT_FOUND', message: 'No receipt for this membership' })], { type: 'application/json' }),
    }));
    renderButton();
    fireEvent.click(screen.getByRole('button', { name: 'Receipt R00042' }));
    expect(await screen.findByText('No receipt for this membership')).toBeInTheDocument();
  });

  it('in the Android app opens a fresh link outside the app', async () => {
    native.on = true;
    const assign = vi.fn();
    Object.defineProperty(window, 'location', { value: { ...window.location, host: 'localhost:3000', assign }, configurable: true });
    const adapter = serve((c) =>
      c.url === '/manage/memberships/77/receipt-link'
        ? { data: { success: true, data: { url: 'https://api.example.com/api/v1/public/receipts/tok', expiresAt: '2026-10-27T10:05:00Z' } } }
        : undefined,
    );
    renderButton();
    fireEvent.click(screen.getByRole('button', { name: 'Receipt R00042' }));

    await waitFor(() => expect(assign).toHaveBeenCalledWith('https://api.example.com/api/v1/public/receipts/tok'));
    expect(adapter.mock.calls[0][0]).toMatchObject({ method: 'post', params: { lang: 'en' } });
  });

  it('in the Android app explains instead of opening a link on the app host, which would show nothing', async () => {
    native.on = true;
    const assign = vi.fn();
    Object.defineProperty(window, 'location', { value: { ...window.location, host: 'syno.example.com', assign }, configurable: true });
    serve(() => ({ data: { success: true, data: { url: 'https://syno.example.com/api/v1/public/receipts/tok', expiresAt: '2026-10-27T10:05:00Z' } } }));
    renderButton();
    fireEvent.click(screen.getByRole('button', { name: 'Receipt R00042' }));

    expect(await screen.findByText(/Open SYNO in Chrome to get this receipt/)).toBeInTheDocument();
    expect(assign).not.toHaveBeenCalled();
  });

  it('tells links on another host apart from the app host', () => {
    Object.defineProperty(window, 'location', { value: { ...window.location, host: 'syno.example.com' }, configurable: true });
    expect(opensOutsideApp('https://api.example.com/x')).toBe(true);
    expect(opensOutsideApp('https://syno.example.com/x')).toBe(false);
    expect(opensOutsideApp('not a url')).toBe(false);
  });
});

describe('member membership page receipts (#4, D70)', () => {
  it('lists how each membership was paid with its receipt, and none for older payments', async () => {
    native.on = false;
    signIn('MEMBER');
    serve((c) =>
      c.url === '/me/membership'
        ? {
            data: {
              success: true,
              data: {
                current: { id: 77, planName: 'Monthly', startDate: '2026-10-01', endDate: '2026-10-30', status: 'ACTIVE', paymentMode: 'UPI', receiptNo: 'R00042' },
                history: [{ id: 60, planName: 'Monthly', startDate: '2026-09-01', endDate: '2026-09-30', status: 'EXPIRED', paymentMode: null, receiptNo: null }],
              },
            },
          }
        : { data: { success: true, data: [] } },
    );
    renderAt('/app/me/membership', <Route path="/app/me/membership" element={<AntdApp><MembershipPage /></AntdApp>} />);

    const receipts = (await screen.findByRole('heading', { name: 'Payment receipts' }, { timeout: 15_000 })).closest('section')!;
    expect(within(receipts).getByText('UPI · R00042')).toBeInTheDocument();
    expect(within(receipts).getByRole('button', { name: 'Receipt R00042' })).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /^Receipt/ })).toHaveLength(1);
  });
});
