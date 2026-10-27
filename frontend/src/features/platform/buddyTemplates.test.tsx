import { afterEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { platformRoutes } from './routes';
import { previewText, unknownPlaceholders } from './BuddyTemplates';

type Reply = { status?: number; data?: unknown };

const useServer = (handler: (config: InternalAxiosRequestConfig) => Reply | undefined) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const reply = handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: 'Not found' } };
    const status = reply.status ?? 200;
    const data = status < 400 ? { success: true, data: reply.data } : reply.data;
    const response = { status, data, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const renderPlatform = (path: string) => {
  signIn('PLATFORM_ADMIN');
  const router = createMemoryRouter([{ path: '/platform', children: platformRoutes }], { initialEntries: [path] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <RouterProvider router={router} />
      </AntdApp>
    </QueryClientProvider>,
  );
  return router;
};

const page = <T,>(items: T[]) => ({ items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 });
const LONG = { timeout: 15000 };
/** The newest open dialog (a confirm opens above the edit sheet), once its title shows. */
const topDialog = async (title: string) => {
  await screen.findByText(title, {}, LONG);
  return (await screen.findAllByRole('dialog')).at(-1)!;
};
const TEMPLATE = { id: 9, category: 'STREAK', language: 'HINGLISH', conditionKey: 'ANY', messageText: '{streak} din ka streak, {buddy_name} proud hai!', active: true };

afterEach(() => vi.restoreAllMocks());

describe('buddy template text', () => {
  it('fills known placeholders in the preview and flags unknown ones', () => {
    const sample = { buddy_name: 'Pulsy', streak: '5', days: '3', steps: '8,240' };
    expect(previewText('{buddy_name}: {streak} days, {steps} steps, {mood}', sample)).toBe('Pulsy: 5 days, 8,240 steps, {mood}');
    expect(unknownPlaceholders('{buddy_name} {mood} {} {days}')).toEqual(['mood', '']);
  });
});

describe('buddy templates', () => {
  it('passes URL filters to the list', async () => {
    const adapter = useServer((config) => (config.url === '/platform/buddy-templates' ? { data: page([TEMPLATE]) } : undefined));
    renderPlatform('/platform/buddy-templates?category=STREAK&active=true');
    expect(await screen.findByText(TEMPLATE.messageText, {}, LONG)).toBeInTheDocument();
    expect(adapter.mock.calls[0]![0].params).toMatchObject({ category: 'STREAK', active: 'true' });
    expect(screen.getByText('Streak · Hinglish')).toBeInTheDocument();
  });

  it('inserts a placeholder chip, previews it and shows the server field error under the message', async () => {
    let body: Record<string, unknown> | null = null;
    useServer((config) => {
      if (config.url === '/platform/buddy-templates' && config.method === 'post') {
        body = JSON.parse(config.data as string);
        return {
          status: 400,
          data: { success: false, errorCode: 'VALIDATION_ERROR', message: 'Validation failed', fieldErrors: [{ field: 'messageText', message: 'Unknown placeholder {mood}' }] },
        };
      }
      if (config.url === '/platform/buddy-templates') return { data: page([]) };
      return undefined;
    });
    renderPlatform('/platform/buddy-templates/new');

    const sheet = await screen.findByRole('dialog', {}, LONG);
    fireEvent.mouseDown(await within(sheet).findByRole('combobox', { name: 'When it is sent' }, { timeout: 15_000 }));
    fireEvent.click(await screen.findByTitle('Morning message', {}, LONG));
    const message = within(sheet).getByLabelText('Message');
    fireEvent.change(message, { target: { value: 'Good morning! ' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Insert {buddy_name}' }));
    await waitFor(() => expect(message).toHaveValue('Good morning! {buddy_name}'), LONG);
    expect(within(sheet).getByText('Good morning! Pulsy')).toBeInTheDocument();

    fireEvent.click(within(sheet).getByRole('button', { name: 'Add template' }));
    await waitFor(() =>
      expect(body).toEqual({ category: 'MORNING', language: 'HINGLISH', conditionKey: 'ANY', messageText: 'Good morning! {buddy_name}', active: true }),
      LONG,
    );
    expect(await within(sheet).findByText('Unknown placeholder {mood}', {}, LONG)).toBeInTheDocument();
    expect(message).toHaveAttribute('aria-invalid', 'true');
  });

  it('returns to the list after adding a template, without the unsaved-changes prompt', async () => {
    useServer((config) => {
      if (config.url === '/platform/buddy-templates' && config.method === 'post') return { status: 201, data: { ...TEMPLATE, id: 10 } };
      if (config.url === '/platform/buddy-templates') return { data: page([]) };
      return undefined;
    });
    const router = renderPlatform('/platform/buddy-templates/new');

    const sheet = await screen.findByRole('dialog', {}, LONG);
    fireEvent.mouseDown(await within(sheet).findByRole('combobox', { name: 'When it is sent' }, { timeout: 15_000 }));
    fireEvent.click(await screen.findByTitle('Morning message', {}, LONG));
    fireEvent.change(within(sheet).getByLabelText('Message'), { target: { value: 'Good morning, {buddy_name} here!' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Add template' }));

    await waitFor(() => expect(router.state.location.pathname).toBe('/platform/buddy-templates'), LONG);
    expect(screen.queryAllByText('Leave without saving?')).toHaveLength(0);
  });

  it('deactivates and deletes only after a confirm', async () => {
    let put: Record<string, unknown> | null = null;
    let deleted = false;
    useServer((config) => {
      if (config.url === '/platform/buddy-templates/9' && config.method === 'put') {
        put = JSON.parse(config.data as string);
        return { data: { ...TEMPLATE, active: false } };
      }
      if (config.url === '/platform/buddy-templates/9' && config.method === 'delete') {
        deleted = true;
        return { data: null };
      }
      if (config.url === '/platform/buddy-templates/9') return { data: TEMPLATE };
      if (config.url === '/platform/buddy-templates') return { data: page([TEMPLATE]) };
      return undefined;
    });
    const router = renderPlatform('/platform/buddy-templates/9');

    fireEvent.click(await screen.findByRole('button', { name: 'Deactivate template' }, LONG));
    expect(put).toBeNull();
    const confirm = await topDialog('Deactivate this template?');
    fireEvent.click(within(confirm).getByRole('button', { name: 'Deactivate template' }));
    await waitFor(() => expect(put).toMatchObject({ active: false, messageText: TEMPLATE.messageText }), LONG);
    await waitFor(() => expect(router.state.location.pathname).toBe('/platform/buddy-templates'), LONG);

    await router.navigate('/platform/buddy-templates/9');
    fireEvent.click(await screen.findByRole('button', { name: 'Delete template' }, LONG));
    const del = await topDialog('Delete this template?');
    expect(deleted).toBe(false);
    fireEvent.click(within(del).getByRole('button', { name: 'Delete template' }));
    await waitFor(() => expect(deleted).toBe(true), LONG);
  }, 40000); // two confirm dialogs and two navigations over a slow antd sheet in jsdom
});
