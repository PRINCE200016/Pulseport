import { describe, expect, it } from 'vitest';
import { fireEvent, screen } from '@testing-library/react';
import { RegisterGymPage } from './RegisterGymPage';
import { fail, ok, renderRoute, useServer } from './testing';

const type = (label: string, value: string, index = 0) =>
  fireEvent.change(screen.getAllByLabelText(label)[index]!, { target: { value } });

const fillForm = () => {
  type('Gym name', 'Iron Temple Fitness');
  type('City', 'Bengaluru', 0);
  type('State', 'Karnataka');
  type('Branch name', 'Koramangala');
  type('City', 'Bengaluru', 1);
  type('Your full name', 'Rahul Sharma');
  type('Email', 'rahul.sharma@irontemple.in');
  type('Mobile number', '9876543210');
  type('Password', 'Str0ngPass!');
};

describe('RegisterGymPage', () => {
  it('shows the invalid-link page for an unknown token', async () => {
    useServer(() => fail(404, 'NOT_FOUND'));
    renderRoute('/register-gym/abc', '/register-gym/:token', <RegisterGymPage />);
    expect(await screen.findByRole('heading', { name: 'This registration link is not valid' })).toBeInTheDocument();
  });

  it('maps nested server field errors onto their fields', async () => {
    useServer((config) =>
      config.method === 'get'
        ? ok({ valid: true })
        : fail(409, 'DUPLICATE', { fieldErrors: [{ field: 'owner.email', message: 'Email is already registered' }] }),
    );
    renderRoute('/register-gym/tok', '/register-gym/:token', <RegisterGymPage />);
    await screen.findByLabelText('Gym name');
    fillForm();
    fireEvent.click(screen.getByRole('button', { name: 'Register gym' }));
    expect(await screen.findByText('Email is already registered')).toBeInTheDocument();
    expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true');
  });

  it('submits the nested body and goes to the pending page', async () => {
    const server = useServer((config) => (config.method === 'get' ? ok({ valid: true }) : { status: 201, data: { success: true, data: { gymName: 'Iron Temple Fitness', status: 'PENDING' } } }));
    renderRoute('/register-gym/tok', '/register-gym/:token', <RegisterGymPage />);
    await screen.findByLabelText('Gym name');
    fillForm();
    fireEvent.click(screen.getByRole('button', { name: 'Register gym' }));
    expect(await screen.findByTestId('where')).toHaveTextContent('/pending');
    const post = server.mock.calls.find(([c]) => c.method === 'post')![0];
    expect(post.url).toBe('/public/gym-registration/tok');
    expect(JSON.parse(post.data)).toEqual({
      gym: { name: 'Iron Temple Fitness', city: 'Bengaluru', state: 'Karnataka' },
      firstBranch: { name: 'Koramangala', city: 'Bengaluru' },
      owner: { fullName: 'Rahul Sharma', email: 'rahul.sharma@irontemple.in', phone: '9876543210', password: 'Str0ngPass!' },
    });
  });

  it('validates nested fields on the client', async () => {
    const server = useServer(() => ok({ valid: true }));
    renderRoute('/register-gym/tok', '/register-gym/:token', <RegisterGymPage />);
    await screen.findByLabelText('Gym name');
    type('Mobile number', '12345');
    fireEvent.click(screen.getByRole('button', { name: 'Register gym' }));
    expect(await screen.findByText('Enter a 10-digit mobile number.')).toBeInTheDocument();
    expect(server).toHaveBeenCalledTimes(1);
  });
});
