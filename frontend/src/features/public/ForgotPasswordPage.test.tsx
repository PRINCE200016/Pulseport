import { describe, expect, it } from 'vitest';
import { fireEvent, screen } from '@testing-library/react';
import { ForgotPasswordPage, maskEmail } from './ForgotPasswordPage';
import { fail, ok, renderRoute, useServer } from './testing';

const sendEmail = (email = 'rahul.sharma@gmail.com') => {
  renderRoute('/forgot-password', '/forgot-password', <ForgotPasswordPage />);
  fireEvent.change(screen.getByLabelText('Email'), { target: { value: email } });
  fireEvent.click(screen.getByRole('button', { name: 'Send code' }));
};

const fillReset = (code: string) => {
  fireEvent.paste(screen.getByLabelText('Digit 1 of 6'), { clipboardData: { getData: () => code } });
  fireEvent.change(screen.getByLabelText('New password'), { target: { value: 'NewStr0ngPass' } });
  fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: 'NewStr0ngPass' } });
  fireEvent.click(screen.getByRole('button', { name: 'Reset password' }));
};

describe('ForgotPasswordPage', () => {
  it('masks the email', () => {
    expect(maskEmail('rahul.sharma@gmail.com')).toBe('r***@gmail.com');
  });

  it('goes from the email step to the code step and resets the password', async () => {
    const server = useServer((config) => (config.url === '/auth/forgot-password' || config.url === '/auth/reset-password' ? ok() : fail(404, 'NOT_FOUND')));
    sendEmail();
    expect(await screen.findByText("If an account exists for r***@gmail.com, we've sent a 6-digit code.")).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Resend code in 60 s/ })).toBeDisabled();

    fillReset('48 29 13');
    expect(await screen.findByTestId('where')).toHaveTextContent('/login');
    const reset = server.mock.calls.find(([c]) => c.url === '/auth/reset-password')![0];
    expect(JSON.parse(reset.data)).toEqual({ email: 'rahul.sharma@gmail.com', otp: '482913', newPassword: 'NewStr0ngPass' });
  });

  it('shows a wrong code inline and stays on the step', async () => {
    useServer((config) => (config.url === '/auth/reset-password' ? fail(401, 'INVALID_CREDENTIALS') : ok()));
    sendEmail();
    await screen.findByLabelText('Digit 1 of 6');
    fillReset('111111');
    expect(await screen.findByRole('alert')).toHaveTextContent('This code is wrong or has expired. Request a new code.');
  });

  it('asks for all six digits before calling the API', async () => {
    const server = useServer(() => ok());
    sendEmail();
    await screen.findByLabelText('Digit 1 of 6');
    fillReset('123');
    expect(await screen.findByText('Enter the 6-digit code.')).toBeInTheDocument();
    expect(server).toHaveBeenCalledTimes(1);
  });

  it('keeps the email step when too many codes were requested', async () => {
    useServer(() => fail(429, 'RATE_LIMITED', {}, { 'retry-after': '1800' }));
    sendEmail();
    expect(await screen.findByRole('alert')).toHaveTextContent("You've asked for too many codes. Try again in 30 minutes.");
    expect(screen.getByRole('button', { name: 'Send code' })).toBeInTheDocument();
  });
});
