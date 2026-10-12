import { expect, request, test, type Page } from '@playwright/test';
import { ADMIN_EMAIL, ADMIN_PASSWORD, signIn, signInAdmin, sql } from './helpers';

// Gym block -> service unavailable (MASTER_PLAN F5). The gym is activated again so reruns work.
const GYM = 'Shakti Fitness';
const gymId = sql(`select id from gyms where name = '${GYM}'`);
const memberEmail = sql(
  `select email from users where gym_id = ${gymId} and role = 'MEMBER' and status = 'ACTIVE' order by id limit 1`,
);

const openGym = async (page: Page) => {
  await page.goto('/platform/gyms');
  await page.getByLabel('Search gyms').fill('Shakti');
  await page.getByRole('link', { name: new RegExp(`^${GYM}`) }).click();
  await expect(page).toHaveURL(new RegExp(`/platform/gyms/${gymId}`));
  return page.getByRole('region', { name: 'Danger zone' });
};

const expectServicePaused = async (page: Page, email: string) => {
  await signIn(page, email);
  await expect(page).toHaveURL(/\/unavailable\?reason=blocked/);
  await expect(page.getByRole('heading', { name: 'Service paused' })).toBeVisible();
};

// Safety net: never leave the demo gym blocked, even when an assertion above failed
test.afterAll(async ({ baseURL }) => {
  if (sql(`select status from gyms where id = ${gymId}`) !== 'BLOCKED') return;
  const api = await request.newContext({ baseURL });
  const login = await api.post('/api/v1/auth/login', { data: { identifier: ADMIN_EMAIL, password: ADMIN_PASSWORD } });
  const token = (await login.json()).data.accessToken as string;
  await api.patch(`/api/v1/platform/gyms/${gymId}/activate`, { headers: { Authorization: `Bearer ${token}` } });
  await api.dispose();
});

test('a blocked gym sends its owner and members to the service unavailable page', async ({ page, browser }) => {
  await signInAdmin(page);
  let danger = await openGym(page);
  await danger.getByRole('button', { name: 'Block gym' }).click();
  const dialog = page.getByRole('dialog', { name: `Block ${GYM}?` });
  await dialog.getByLabel('Reason').fill('E2E test: payment overdue');
  await dialog.getByRole('button', { name: 'Block gym' }).click();
  await expect(page.getByText('Gym blocked')).toBeVisible();

  const other = await browser.newContext();
  const otherPage = await other.newPage();
  await expectServicePaused(otherPage, 'owner@shakti.demo');
  await other.clearCookies();
  await expectServicePaused(otherPage, memberEmail);
  await other.close();

  danger = await openGym(page);
  await danger.getByRole('button', { name: 'Activate gym' }).click();
  const activate = page.getByRole('dialog', { name: `Activate ${GYM}?` });
  await activate.getByRole('button', { name: 'Activate gym' }).click();
  await expect(page.getByText(`${GYM} is now Active.`)).toBeVisible();
});
