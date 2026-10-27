import { beforeEach, describe, expect, it } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import '../../i18n/i18n';
import { FirstUseGuide, guideSeen, resetGuide } from './FirstUseGuide';

describe('first-use guide (#15, D81)', () => {
  beforeEach(() => localStorage.clear());

  it('shows once per role on this device; Skip remembers it', async () => {
    const { unmount } = render(<FirstUseGuide role="MEMBER" />);
    expect(await screen.findByText('Punch in at the gym')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Skip' }));
    expect(guideSeen('MEMBER')).toBe(true);
    unmount();
    render(<FirstUseGuide role="MEMBER" />);
    expect(screen.queryByText('Punch in at the gym')).not.toBeInTheDocument();
    // Another role on the same device still gets its own guide
    expect(guideSeen('GYM_OWNER')).toBe(false);
  });

  it('steps through four slides to Done; owners see plans, branch admins see Find a member', async () => {
    const { unmount } = render(<FirstUseGuide role="GYM_OWNER" />);
    expect(await screen.findByText('Today at a glance')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Next' }));
    fireEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(screen.getByText('Plans and prices')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Next' }));
    fireEvent.click(screen.getByRole('button', { name: 'Got it' }));
    expect(guideSeen('GYM_OWNER')).toBe(true);
    unmount();

    render(<FirstUseGuide role="BRANCH_ADMIN" />);
    fireEvent.click(await screen.findByRole('button', { name: 'Next' }));
    fireEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(screen.getByText('Find a member')).toBeInTheDocument();
  });

  it('waits while not ready (the member setup comes first) and Show guide again reopens it', async () => {
    const { rerender } = render(<FirstUseGuide role="MEMBER" ready={false} />);
    expect(screen.queryByText('Punch in at the gym')).not.toBeInTheDocument();
    rerender(<FirstUseGuide role="MEMBER" ready />);
    fireEvent.click(await screen.findByRole('button', { name: 'Skip' }));
    await waitFor(() => expect(screen.queryByText('Punch in at the gym')).not.toBeVisible());

    act(() => resetGuide('MEMBER'));
    await waitFor(() => expect(screen.getByText('Punch in at the gym')).toBeVisible());
    expect(guideSeen('MEMBER')).toBe(false);
  });
});
