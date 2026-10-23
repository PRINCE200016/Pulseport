// PulsePort load test (k6, https://k6.io). Measures how many concurrent users the backend serves
// and checks that it degrades safely under overload: "busy, retry" (429) answers are acceptable,
// server errors (5xx) and timeouts are not.
//
// Run (Docker, no install needed):
//   docker run --rm -i -e BASE_URL=https://<service>.onrender.com -e ADMIN_EMAIL=<email> \
//     -e ADMIN_PASSWORD=<password> grafana/k6 run - < scripts/load-test.js
// Options: -e MAX_VUS=100 (peak virtual users), -e STAGE_SECONDS=60 (length of each step),
// -e MIX=owner (gym owner screens; ADMIN_EMAIL is then a gym owner, such as perf.owner1@perf.test on
// the scripts/perf-seed.sql data set). The default MIX=platform uses Platform Admin screens.
//
// Every virtual user shares one admin token, so the per-user rate limit (120/min) would throttle
// the test itself. To measure raw capacity, raise API_RATE_LIMIT_PER_USER and API_RATE_LIMIT_PER_IP
// on the target for the duration of the test, then restore them. Never load test production.

import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Rate, Trend } from 'k6/metrics';

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');
const MAX_VUS = parseInt(__ENV.MAX_VUS || '100', 10);
const STAGE = `${parseInt(__ENV.STAGE_SECONDS || '60', 10)}s`;

const served = new Counter('served_ok');            // 2xx
const busy = new Counter('rejected_busy');          // 429 from the overload guard or database timeout
const limited = new Counter('rejected_rate_limit'); // 429 from a rate limit
const serverErrors = new Rate('server_errors');     // 5xx or no response at all
const okLatency = new Trend('ok_latency', true);

export const options = {
  scenarios: {
    ramp: {
      executor: 'ramping-vus',
      startVUs: 1,
      stages: [
        { duration: STAGE, target: Math.max(1, Math.round(MAX_VUS / 4)) },
        { duration: STAGE, target: Math.max(1, Math.round(MAX_VUS / 2)) },
        { duration: STAGE, target: MAX_VUS },
        { duration: '20s', target: 0 },
      ],
      gracefulRampDown: '10s',
    },
  },
  thresholds: {
    // The app must never crash or time out: no 5xx, no dropped connections
    server_errors: ['rate<0.01'],
    // Requests that are served must stay usable
    ok_latency: ['p(95)<2000'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'max'],
};

export function setup() {
  const email = __ENV.ADMIN_EMAIL;
  const password = __ENV.ADMIN_PASSWORD;
  if (!email || !password) {
    throw new Error('Set ADMIN_EMAIL and ADMIN_PASSWORD (an admin whose initial password was already changed)');
  }
  const res = http.post(`${BASE_URL}/api/v1/auth/login`, JSON.stringify({ identifier: email, password }), {
    headers: { 'Content-Type': 'application/json' },
  });
  if (res.status !== 200) {
    throw new Error(`Login failed with HTTP ${res.status}: ${res.body}`);
  }
  const data = res.json('data');
  if (data.mustChangePassword) {
    throw new Error('Change the initial admin password first (smoke-test -ChangePassword)');
  }
  return { token: data.accessToken };
}

// A realistic mix: dashboards and lists hit the database, plans are a light public read
const MIXES = {
  platform: [
    { weight: 4, path: '/api/v1/platform/dashboard', auth: true },
    { weight: 3, path: '/api/v1/platform/gyms?page=0&size=20', auth: true },
    { weight: 2, path: '/api/v1/auth/me', auth: true },
    { weight: 1, path: '/api/v1/public/subscription-plans', auth: false },
  ],
  // A gym owner's day: dashboard, member list and search, renewals, inactive members, attendance
  owner: [
    { weight: 4, path: '/api/v1/manage/dashboard', auth: true },
    { weight: 3, path: '/api/v1/manage/members?page=0&size=20', auth: true },
    { weight: 2, path: '/api/v1/manage/members?page=0&size=20&search=M12', auth: true },
    { weight: 2, path: '/api/v1/manage/renewals-due?days=7', auth: true },
    { weight: 1, path: '/api/v1/manage/inactive-members?days=7&page=0&size=20', auth: true },
    { weight: 1, path: '/api/v1/notifications/unread-count', auth: true },
    { weight: 1, path: '/api/v1/auth/me', auth: true },
  ],
};
const REQUESTS = MIXES[__ENV.MIX || 'platform'];
if (!REQUESTS) {
  throw new Error(`Unknown MIX ${__ENV.MIX}; use one of ${Object.keys(MIXES).join(', ')}`);
}
const TOTAL_WEIGHT = REQUESTS.reduce((sum, r) => sum + r.weight, 0);

function pick() {
  let n = Math.random() * TOTAL_WEIGHT;
  for (const r of REQUESTS) {
    n -= r.weight;
    if (n < 0) return r;
  }
  return REQUESTS[0];
}

export default function (data) {
  const request = pick();
  const headers = { Accept: 'application/json' };
  if (request.auth) headers.Authorization = `Bearer ${data.token}`;

  const res = http.get(`${BASE_URL}${request.path}`, {
    headers,
    timeout: '30s',
    tags: { endpoint: request.path.split('?')[0] },
  });

  if (res.status >= 200 && res.status < 300) {
    served.add(1);
    okLatency.add(res.timings.duration);
  } else if (res.status === 429) {
    const message = (res.json('message') || '').toString();
    if (message.includes('busy')) busy.add(1);
    else limited.add(1);
  }
  serverErrors.add(res.status === 0 || res.status >= 500);
  check(res, { 'no server error': (r) => r.status !== 0 && r.status < 500 });

  // A person clicks through screens about once every 1 to 3 seconds
  sleep(1 + Math.random() * 2);
}
