import { expect, test } from '@playwright/test';
import { openSelect, selectOptions, signIn, sql } from './helpers';

// Owner/branch scoping (MASTER_PLAN F5): a branch admin never sees another branch's members.
const [banerId, banerEmail, banerName] = sql(
  "select u.id, u.email, u.full_name from users u join branches b on b.id = u.branch_id where b.name = 'Baner' and u.role = 'MEMBER' order by u.id limit 1",
).split('|');

test('the Kothrud branch admin sees no branch selector and no Baner members', async ({ page }) => {
  await signIn(page, 'kothrud@irontemple.demo');
  await page.goto('/branch/members');
  await expect(page.getByRole('heading', { name: 'Members', level: 1 })).toBeVisible();
  await expect(page.getByLabel('Branch', { exact: true })).toHaveCount(0);

  await page.getByLabel('Search members').fill(banerEmail);
  await expect(page.getByText(`No members match '${banerEmail}'.`)).toBeVisible();
  await expect(page.getByText(banerName)).toHaveCount(0);

  await page.goto(`/branch/members/${banerId}`);
  await expect(page.getByText("This member doesn't exist or isn't in your branch.")).toBeVisible();
  await expect(page.getByText(banerEmail)).toHaveCount(0);
  await expect(page.getByText(banerName)).toHaveCount(0);
});

test('the owner sees the branch selector with both branches and the Baner member', async ({ page }) => {
  await signIn(page, 'owner@irontemple.demo');
  await page.goto('/owner/members');
  const scope = page.getByLabel('Branch', { exact: true });
  await expect(scope).toBeVisible();
  await openSelect(scope);
  const options = selectOptions(page);
  await expect(options.filter({ hasText: /^Kothrud$/ })).toBeVisible();
  await expect(options.filter({ hasText: /^Baner$/ })).toBeVisible();
  await page.keyboard.press('Escape');

  await page.getByLabel('Search members').fill(banerEmail);
  // Names repeat across branches; the search is debounced, so wait for the single filtered row
  const rows = page.getByRole('link', { name: new RegExp(`^${banerName}`) });
  await expect(rows).toHaveCount(1);
  await expect(rows).toHaveAttribute('href', `/owner/members/${banerId}`);
  await page.goto(`/owner/members/${banerId}`);
  await expect(page.getByText(banerEmail)).toBeVisible();
});
