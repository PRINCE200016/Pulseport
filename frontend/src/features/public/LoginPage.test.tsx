import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen } from '@testing-library/react';
import { setNavigator } from '../../app/navigation';
import { useAuthStore } from '../../store/authStore';
import { LoginPage } from './LoginPage';
import { fail, ok, renderRoute, useServer } from './testing';

const owner = { id: 41, fullName: 'Rahul Sharma', role: 'GYM_OWNER', gymId: 7, status: 'ACTIVE' };

const logIn = async (path = '/login') => {
  renderRoute(path, '/login', <LoginPage />);
  fireEvent.change(screen.getByLabelText('Email, phone or staff ID'), { target: { value: 'rahul.sharma@irontemple.in' } });
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'Str0ngPass!' } });
  fireEvent.click(screen.getByRole('button', { name: 'Log in' }));
};

describe('LoginPage', () => {
  const navigate = vi.fn();
  beforeEach(() => {
    useAuthStore.getState().logout();
    navigate.mockReset();
    setNavigator(navigate);
  });

  it('stores the session and honours ?next= inside the role area', async () => {
    const server = useServer(() => ok({ accessToken: 'jwt', user: owner, mustChangePassword: false }));
    await logIn('/login?next=%2Fowner%2Fmembers');
    expect(await screen.findByTestId('where')).toHaveTextContent('/owner/members');
    expect(JSON.parse(server.mock.calls[0]![0].data)).toEqual({ identifier: 'rahul.sharma@irontemple.in', password: 'Str0ngPass!' });
    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'jwt', status: 'signedIn', mustChangePassword: false });
  });

  it('ignores a next= link into another area', async () => {
    useServer(() => ok({ accessToken: 'jwt', user: owner, mustChangePassword: false }));
    await logIn('/login?next=%2Fplatform');
    expect(await screen.findByTestId('where')).toHaveTextContent(/^\/owner$/);
  });

  it('sends a temporary password to the forced change', async () => {
    useServer(() => ok({ accessToken: 'jwt', user: { ...owner, role: 'BRANCH_ADMIN' }, mustChangePassword: true }));
    await logIn();
    expect(await screen.findByTestId('where')).toHaveTextContent('/change-password');
    expect(useAuthStore.getState().mustChangePassword).toBe(true);
  });

  it.each([
    [fail(401, 'INVALID_CREDENTIALS'), 'Email, phone, staff ID or password is incorrect.'],
    [fail(400, 'PHONE_LOGIN_AMBIGUOUS'), 'This phone number is used by more than one account. Log in with your email.'],
    [fail(429, 'RATE_LIMITED', {}, { 'retry-after': '540' }), 'Too many attempts. Try again in 9 minutes.'],
  ])('shows %#: the inline error', async (reply, text) => {
    useServer(() => reply);
    await logIn();
    expect(await screen.findByRole('alert')).toHaveTextContent(text);
    expect(useAuthStore.getState().status).toBe('signedOut');
  });

  it('leaves account states to the status pages', async () => {
    useServer(() => fail(403, 'ACCOUNT_PENDING'));
    await logIn();
    await vi.waitFor(() => expect(navigate).toHaveBeenCalledWith('/pending', expect.anything()));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('validates empty fields without calling the API', async () => {
    const server = useServer(() => ok());
    renderRoute('/login', '/login', <LoginPage />);
    fireEvent.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByText('Enter your email, phone number or staff ID.')).toBeInTheDocument();
    expect(screen.getByText('Enter your password.')).toBeInTheDocument();
    expect(server).not.toHaveBeenCalled();
  });

  it('sends a signed-in user to their home', () => {
    useAuthStore.getState().setAuth({ id: 2, fullName: 'Asha Rao', role: 'MEMBER' }, 'jwt');
    renderRoute('/login', '/login', <LoginPage />);
    expect(screen.getByTestId('where')).toHaveTextContent('/app');
  });
});
