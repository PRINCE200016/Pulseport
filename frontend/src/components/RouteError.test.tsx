import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { useEffect } from 'react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import '../i18n/i18n';
import { RouteError } from './RouteError';

const Boom = (): JSX.Element => {
  throw new TypeError('n is not a function');
};

// The production crash: an effect whose cleanup is not a function, run when the screen unmounts
const BadCleanup = () => {
  useEffect(() => null as unknown as undefined, []);
  return <p>Bad cleanup screen</p>;
};

const renderAt = (path: string, element: JSX.Element) => {
  const router = createMemoryRouter(
    [{ errorElement: <RouteError />, children: [{ path: '/app/x', element }, { path: '/app', element: <p>Home</p> }] }],
    { initialEntries: [path] },
  );
  render(<RouterProvider router={router} />);
  return router;
};

describe('RouteError', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    sessionStorage.clear();
  });

  it('shows Reload, Go home and copyable details instead of the developer error page', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    renderAt('/app/x', <Boom />);
    expect(screen.getByRole('heading', { name: 'Something went wrong on this screen' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Reload' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Go to your home' })).toHaveAttribute('href', '/app');
    expect(screen.queryByText(/Unexpected Application Error/)).not.toBeInTheDocument();
    fireEvent.click(screen.getByText('Technical details'));
    expect(screen.getByText(/TypeError: n is not a function/)).toBeInTheDocument();
    expect(screen.getByText(/Screen: \/app\/x/)).toBeInTheDocument();
    expect(screen.getByText(/Build: \w+/)).toBeInTheDocument();
  });

  it('catches a cleanup that is not a function when the screen unmounts', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const router = renderAt('/app/x', <BadCleanup />);
    expect(screen.getByText('Bad cleanup screen')).toBeInTheDocument();
    await act(() => router.navigate('/app'));
    expect(screen.queryByText('Bad cleanup screen')).not.toBeInTheDocument();
  });

  it('reloads once when a chunk of an older deploy is gone', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const reload = vi.fn();
    vi.spyOn(window, 'location', 'get').mockReturnValue({ ...window.location, reload, pathname: '/app/x', search: '' } as Location);
    const Missing = (): JSX.Element => {
      throw new TypeError('Failed to fetch dynamically imported module: https://x/assets/a.js');
    };
    renderAt('/app/x', <Missing />);
    expect(reload).toHaveBeenCalledTimes(1);
  });
});
