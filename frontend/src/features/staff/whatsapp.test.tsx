import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { MotionGlobalConfig } from 'motion/react';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { MotionProvider } from '../../components/motion/motion';
import { signIn } from '../../test/render';
import { staffRoutes } from './routes';
import { previewMessage, unknownPlaceholders } from './WhatsappPage';

vi.setConfig({ testTimeout: 45_000 });

type Reply = { status?: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply | undefined;
type Role = 'GYM_OWNER' | 'BRANCH_ADMIN';

const useServer = (role: Role, handler: Handler, features: string[] = ['WHATSAPP_TOOLS']) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const reply =
      config.url === '/auth/me'
        ? { data: { id: 5, role, fullName: 'Priya Nair', planFeatures: features } }
        : handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: `No mock for ${config.url}` } };
    const status = reply.status ?? 200;
    const body = status >= 400 ? reply.data : { success: true, data: reply.data };
    const response = { status, data: body, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const page = <T,>(items: T[]) => ({ items, page: 0, size: 100, totalItems: items.length, totalPages: items.length ? 1 : 0 });
const summary = { counts: { RENEWAL_DUE: 2, EXPIRED: 0, BIRTHDAY: 1, INACTIVE: 4, FOLLOW_UP: 0 }, followUpsAvailable: false };
const rahul = {
  kind: 'RENEWAL_DUE', targetId: 21, name: 'Rahul Sharma', phone: '9876543210', branchId: 11, branchName: 'Kothrud',
  planName: 'Monthly', date: '2026-10-26', days: 3, refKey: 'm9-2026-10-26', language: 'ENGLISH',
  message: 'Hi Rahul, your Monthly membership at Iron Temple ends on 26 Oct 2026.',
};
const noPhone = { ...rahul, targetId: 22, name: 'Neha Joshi', phone: undefined, refKey: 'm10-2026-10-27' };

const renderAt = (role: Role, path: string) => {
  const base = role === 'GYM_OWNER' ? '/owner' : '/branch';
  signIn(role, { branchId: role === 'BRANCH_ADMIN' ? 11 : undefined, fullName: 'Priya Nair' });
  const router = createMemoryRouter([{ path: base, children: staffRoutes(role) }], { initialEntries: [`${base}${path}`] });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AntdApp>
        <MotionProvider>
          <RouterProvider router={router} />
        </MotionProvider>
      </AntdApp>
    </QueryClientProvider>,
  );
  return router;
};

beforeAll(() => {
  MotionGlobalConfig.skipAnimations = true;
});
afterEach(() => vi.restoreAllMocks());

describe('template helpers', () => {
  it('previews with sample values and finds unknown placeholders', () => {
    expect(previewMessage('Hi {name}, {plan} at {gym}. {oops}', { name: 'Rahul', plan: 'Monthly', gym: 'Iron Temple' })).toBe(
      'Hi Rahul, Monthly at Iron Temple. {oops}',
    );
    expect(unknownPlaceholders('Hi {name} {amount} {Date}', ['name', 'plan'])).toEqual(['{amount}', '{Date}']);
  });
});

describe('WhatsApp reminders (M7.11)', () => {
  it('opens WhatsApp with the message ready, then marks the row as sent', async () => {
    let posted: Record<string, unknown> | null = null;
    useServer('BRANCH_ADMIN', (c) => {
      if (c.url === '/manage/whatsapp/summary') return { data: summary };
      if (c.url === '/manage/whatsapp/lists/RENEWAL_DUE') return { data: page([rahul, noPhone]) };
      if (c.url === '/manage/whatsapp/sends') {
        posted = JSON.parse(c.data as string);
        return { data: { kind: 'RENEWAL_DUE', targetId: 21, refKey: rahul.refKey, sentAt: '2026-10-23T09:30:00Z', sentByName: 'Priya Nair' } };
      }
      return undefined;
    });
    renderAt('BRANCH_ADMIN', '/whatsapp');

    const card = (await screen.findByText('Rahul Sharma')).closest('article')!;
    expect(within(card).getByText(/Ends .* \(in 3 days\)/)).toBeInTheDocument();
    expect(within(card).getByText(rahul.message)).toBeInTheDocument();
    const button = within(card).getByRole('link', { name: 'Send a WhatsApp message to Rahul Sharma' });
    expect(button).toHaveAttribute('href', `https://wa.me/919876543210?text=${encodeURIComponent(rahul.message)}`);
    expect(button).toHaveAttribute('target', '_blank');
    // No enquiries feature: no follow-up tab; counts in the tabs
    expect(screen.queryByText(/Enquiry follow-ups/)).not.toBeInTheDocument();
    expect(screen.getByText('Renewals due · 2')).toBeInTheDocument();
    // A member without a phone number cannot be messaged
    expect(within(screen.getByText('Neha Joshi').closest('article')!).getByText('No phone number')).toBeInTheDocument();

    fireEvent.click(button);
    await waitFor(() => expect(posted).toEqual({ kind: 'RENEWAL_DUE', targetId: 21, refKey: rahul.refKey }));
    expect(await within(card).findByText('Sent')).toBeInTheDocument();
    expect(within(card).getByText(/Sent by Priya Nair/)).toBeInTheDocument();
    expect(within(card).getByRole('link', { name: 'Send another WhatsApp message to Rahul Sharma' })).toBeInTheDocument();
  });

  it('switches list and message language through the URL', async () => {
    const adapter = useServer('BRANCH_ADMIN', (c) => {
      if (c.url === '/manage/whatsapp/summary') return { data: summary };
      if (c.url?.startsWith('/manage/whatsapp/lists/')) return { data: page([]) };
      return undefined;
    });
    const router = renderAt('BRANCH_ADMIN', '/whatsapp');

    expect(await screen.findByText('No renewals due in the next 7 days')).toBeInTheDocument();
    fireEvent.click(screen.getByText('Birthdays · 1'));
    expect(await screen.findByText('No birthdays today')).toBeInTheDocument();
    fireEvent.click(screen.getByText('Hindi'));
    await waitFor(() =>
      expect(adapter.mock.calls.some(([c]) => c.url === '/manage/whatsapp/lists/BIRTHDAY' && c.params?.language === 'HINDI')).toBe(true),
    );
    expect(router.state.location.search).toContain('list=BIRTHDAY');
  });

  it('shows the upgrade card when the plan has no WhatsApp tools', async () => {
    const adapter = useServer('BRANCH_ADMIN', () => undefined, []);
    renderAt('BRANCH_ADMIN', '/whatsapp');
    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.url === '/auth/me')).toBe(true));
    expect(await screen.findByText('Ask the gym owner to upgrade the PulsePort plan to use this.')).toBeInTheDocument();
    expect(screen.queryByText('No renewals due in the next 7 days')).not.toBeInTheDocument();
  });
});

describe('WhatsApp templates (M7.11)', () => {
  const templates = {
    placeholders: ['name', 'plan', 'date', 'days', 'gym', 'branch'],
    templates: ['RENEWAL_DUE', 'EXPIRED', 'BIRTHDAY', 'INACTIVE', 'FOLLOW_UP'].flatMap((kind) =>
      ['ENGLISH', 'HINDI'].map((language) => ({
        kind, language, body: `Hi {name}, ${kind} ${language}`, defaultBody: `Hi {name}, ${kind} ${language}`, custom: false,
      })),
    ),
  };

  it('the owner edits a template: unknown placeholders block saving, a valid one is saved', async () => {
    let put: { url?: string; body?: unknown } | null = null;
    useServer('GYM_OWNER', (c) => {
      if (c.url === '/manage/whatsapp/summary') return { data: summary };
      if (c.url?.startsWith('/manage/whatsapp/lists/')) return { data: page([]) };
      if (c.url === '/manage/whatsapp/templates') return { data: templates };
      if (c.method === 'put') {
        put = { url: c.url, body: JSON.parse(c.data as string) };
        return { data: { kind: 'RENEWAL_DUE', language: 'ENGLISH', body: 'Hey {name}, renew {plan}', defaultBody: 'x', custom: true } };
      }
      return undefined;
    });
    renderAt('GYM_OWNER', '/whatsapp/templates');

    const sheet = await screen.findByRole('dialog');
    const box = await within(sheet).findByRole('textbox');
    expect(box).toHaveValue('Hi {name}, RENEWAL_DUE ENGLISH');
    expect(within(sheet).getByText('Built-in')).toBeInTheDocument();

    fireEvent.change(box, { target: { value: 'Hey {name}, pay {amount}' } });
    expect(await within(sheet).findByText('Unknown placeholder: {amount}')).toBeInTheDocument();
    expect(within(sheet).getByRole('button', { name: 'Save template' })).toBeDisabled();

    fireEvent.change(box, { target: { value: 'Hey {name}, renew ' } });
    fireEvent.click(within(sheet).getByRole('button', { name: '{plan}' }));
    expect(box).toHaveValue('Hey {name}, renew {plan}');
    expect(within(sheet).getByText('Hey Rahul, renew Monthly')).toBeInTheDocument();
    fireEvent.click(within(sheet).getByRole('button', { name: 'Save template' }));
    await waitFor(() => expect(put).toEqual({ url: '/manage/whatsapp/templates/RENEWAL_DUE/ENGLISH', body: { body: 'Hey {name}, renew {plan}' } }));
  });

  it('Branch Admins read the templates but cannot edit them', async () => {
    useServer('BRANCH_ADMIN', (c) => {
      if (c.url === '/manage/whatsapp/summary') return { data: summary };
      if (c.url?.startsWith('/manage/whatsapp/lists/')) return { data: page([]) };
      if (c.url === '/manage/whatsapp/templates') return { data: templates };
      return undefined;
    });
    renderAt('BRANCH_ADMIN', '/whatsapp/templates');
    const sheet = await screen.findByRole('dialog');
    expect(await within(sheet).findByText(/Only the gym owner can change the wording/)).toBeInTheDocument();
    expect(within(sheet).getByRole('textbox')).toHaveAttribute('readonly');
    expect(within(sheet).queryByRole('button', { name: 'Save template' })).not.toBeInTheDocument();
  });
});
