import { execFileSync } from 'node:child_process';
import { expect, type Locator, type Page } from '@playwright/test';

export const DEMO_PASSWORD = 'Demo@Pulse2026';
export const ADMIN_EMAIL = 'admin@pulseport.com';
export const ADMIN_INITIAL_PASSWORD = 'Admin@PulsePort2026!';
export const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD ?? 'Admin@PulsePortE2E1!';

const onLogin = (url: URL) => url.pathname.startsWith('/login');

/** Submits the real login form and returns where the app went (a home, a status page, or still /login). */
export const submitLogin = async (page: Page, identifier: string, password: string) => {
  await page.goto('/login');
  await page.getByLabel('Email or phone').fill(identifier);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Log in' }).click();
  const wrong = page.getByText('Email/phone or password is incorrect.');
  return Promise.race([
    page.waitForURL((url) => !onLogin(url)).then(() => 'left' as const),
    wrong.waitFor().then(() => 'wrong' as const),
  ]);
};

/** Signs in and waits until the app has left /login. */
export const signIn = async (page: Page, identifier: string, password = DEMO_PASSWORD) => {
  expect(await submitLogin(page, identifier, password), `log in as ${identifier}`).toBe('left');
};

/**
 * Platform Admin: the E2E password first; on a fresh database the initial password, then the forced
 * change to the E2E password. Costs at most one failed login per run.
 */
export const signInAdmin = async (page: Page) => {
  if ((await submitLogin(page, ADMIN_EMAIL, ADMIN_PASSWORD)) === 'left') {
    await expect(page).toHaveURL(/\/platform/);
    return;
  }
  await signIn(page, ADMIN_EMAIL, ADMIN_INITIAL_PASSWORD);
  await expect(page).toHaveURL(/\/change-password/);
  await page.getByLabel('Current password').fill(ADMIN_INITIAL_PASSWORD);
  await page.getByLabel('New password', { exact: true }).fill(ADMIN_PASSWORD);
  await page.getByLabel('Confirm new password').fill(ADMIN_PASSWORD);
  await page.getByRole('button', { name: 'Change password' }).click();
  await expect(page).toHaveURL(/\/platform/);
};

/** Reads one value for a test input the UI never exposes (e.g. a branch QR token). */
export const sql = (query: string): string =>
  execFileSync('docker', ['exec', process.env.E2E_DB_CONTAINER ?? 'pulseport-db', 'psql', '-U', 'postgres', '-d', process.env.E2E_DB_NAME ?? 'pulseport', '-tAc', query], {
    encoding: 'utf8',
  }).trim();

/** Options of the open AntD select (its role=option nodes are an invisible a11y mirror). */
export const selectOptions = (page: Page) => page.locator('.ant-select-dropdown:visible .ant-select-item-option');

/** Opens an AntD select from the keyboard: its value overlay covers the input and sheets slide in. */
export const openSelect = async (combobox: Locator) => {
  await combobox.focus();
  await combobox.press('ArrowDown');
};

export const stamp = () => Date.now().toString(36);
