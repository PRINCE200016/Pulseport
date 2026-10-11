import { beforeEach, describe, expect, it } from 'vitest';
import { fireEvent, screen } from '@testing-library/react';
import { useAuthStore } from '../../store/authStore';
import { ForcedChangePasswordPage } from './ChangePasswordForm';
import { fail, ok, renderRoute, useServer } from './testing';

const submit = () => {
  fireEvent.change(screen.getByLabelText('Current password'), { target: { value: 'Tq7mRk4pWz2a' } });
  fireEvent.change(screen.getByLabelText('New password'), { target: { value: 'NewStr0ngPass' } });
  fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: 'NewStr0ngPass' } });
  fireEvent.click(screen.getByRole('button', { name: 'Change password' }));
};

describe('ForcedChangePasswordPage', () => {
  beforeEach(() => {
    useAuthStore.getState().setAuth({ id: 9, fullName: 'Meera Iyer', role: 'BRANCH_ADMIN' }, 'old', true);
  });

  it('stores the new token, clears the flag and goes home', async () => {
    useServer(() => ok({ accessToken: 'fresh' }));
    renderRoute('/change-password', '/change-password', <ForcedChangePasswordPage />);
    submit();
    expect(await screen.findByTestId('where')).toHaveTextContent('/branch');
    expect(useAuthStore.getState()).toMatchObject({ accessToken: 'fresh', mustChangePassword: false });
  });

  it('puts a wrong current password on its field', async () => {
    useServer(() => fail(401, 'INVALID_CREDENTIALS'));
    renderRoute('/change-password', '/change-password', <ForcedChangePasswordPage />);
    submit();
    expect(await screen.findByText('Current password is incorrect.')).toBeInTheDocument();
    expect(useAuthStore.getState().mustChangePassword).toBe(true);
  });

  it('needs a session', () => {
    useAuthStore.getState().logout();
    renderRoute('/change-password', '/change-password', <ForcedChangePasswordPage />);
    expect(screen.getByTestId('where')).toHaveTextContent('/login');
  });
});
