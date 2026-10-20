import { beforeEach, describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import { QueryError } from '../ui/state';
import { FeatureGate, FeatureList } from './features';

const me = (planFeatures: string[]) => {
  apiClient.defaults.adapter = vi.fn(async (config) => ({
    status: 200,
    statusText: '',
    headers: {},
    config,
    data: { success: true, data: { id: 1, role: 'GYM_OWNER', fullName: 'Asha Kulkarni', planFeatures } },
  }));
};

describe('plan features (D48)', () => {
  beforeEach(() => signIn('GYM_OWNER'));

  it('shows the screen when the plan includes the feature', async () => {
    me(['ENQUIRIES']);
    renderAt('/x', <Route path="/x" element={<FeatureGate feature="ENQUIRIES"><p>Enquiries screen</p></FeatureGate>} />);
    expect(await screen.findByText('Enquiries screen')).toBeInTheDocument();
  });

  it('shows the upgrade card with owner copy when it does not', async () => {
    me(['FREEZE']);
    renderAt('/x', <Route path="/x" element={<FeatureGate feature="CLASSES"><p>Classes screen</p></FeatureGate>} />);
    expect(await screen.findByRole('heading', { name: 'Classes and booking' })).toBeInTheDocument();
    expect(screen.getByText('Contact PulsePort to upgrade your plan and turn this on.')).toBeInTheDocument();
    expect(screen.queryByText('Classes screen')).not.toBeInTheDocument();
  });

  it('turns a FEATURE_NOT_IN_PLAN answer into the upgrade card', () => {
    const config = { headers: {} } as InternalAxiosRequestConfig;
    const error = new AxiosError('Forbidden', '403', config, null, {
      status: 403,
      statusText: 'Forbidden',
      headers: {},
      config,
      data: { success: false, errorCode: 'FEATURE_NOT_IN_PLAN', message: 'This feature is not part of your plan' },
    });
    renderAt('/x', <Route path="/x" element={<QueryError error={error} />} />);
    expect(screen.getByRole('heading', { name: 'Not in your plan' })).toBeInTheDocument();
  });

  it('lists included features and, when asked, the missing ones muted', () => {
    renderAt('/x', <Route path="/x" element={<FeatureList features={['ENQUIRIES', 'CLASSES']} showMissing />} />);
    const items = screen.getAllByRole('listitem');
    expect(items[0]).toHaveTextContent('Enquiries and trial passes');
    expect(items[1]).toHaveTextContent('Classes and booking');
    expect(items).toHaveLength(11);
    expect(items[2]).toHaveTextContent('(not in your plan)');
  });
});
