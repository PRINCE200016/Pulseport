import { expect, test } from '@playwright/test';
import { openSelect, selectOptions, signIn } from './helpers';

// Renewal flow (MASTER_PLAN F5). The renewal is cancelled at the end so the member is due again next run.
test('the Kothrud branch admin renews an expiring member from Renewals', async ({ page }) => {
  await signIn(page, 'kothrud@irontemple.demo');
  await page.goto('/branch/renewals');
  await expect(page.getByRole('heading', { name: 'Renewals', level: 1 })).toBeVisible();

  const row = page.getByRole('article').first();
  const memberLink = row.getByRole('link').first();
  const name = (await memberLink.innerText()).trim();
  const memberPath = await memberLink.getAttribute('href');
  // The tag text uses a no-break space between the number and the unit
  const tag = (await row.getByText(/^(Ends today|\d+\sdays?\sleft)$/).innerText()).trim();
  const oldDaysLeft = tag === 'Ends today' ? 0 : Number.parseInt(tag, 10);

  await row.getByRole('button', { name: 'Renew' }).click();
  const sheet = page.getByRole('dialog', { name: `Renew ${name}` });
  await expect(sheet.getByText('Leave empty to start the day after the current membership ends.')).toBeVisible();
  await openSelect(sheet.getByLabel('Membership plan'));
  const option = selectOptions(page).first();
  const duration = Number((await option.innerText()).match(/(\d+)\sdays/)?.[1]);
  await option.click();
  // The read-only End date field announces the computed end through its live region
  const end = sheet.locator('.pp-field').filter({ hasText: /^End date/ }).locator('[aria-live="polite"]');
  await expect(end).not.toHaveText('Choose a plan to see the end date');
  const endPreview = (await end.innerText()).trim();
  await sheet.getByRole('button', { name: 'Renew membership' }).click();

  await expect(page.getByText(`Membership renewed until ${endPreview}`)).toBeVisible();
  // Names repeat in the demo data, so the renewed row is identified by its member link
  await expect(page.getByRole('main').getByRole('link', { name, exact: true }).and(page.locator(`[href="${memberPath}"]`))).toHaveCount(0);

  // Member detail: new paid-until date and the days left until it
  await page.goto(`${memberPath}?tab=membership`);
  const current = page.getByRole('region', { name: 'Current membership' });
  await expect(current.getByRole('definition').nth(1)).toHaveText(endPreview);
  const daysLeft = oldDaysLeft + duration;
  await expect(current.getByRole('definition').nth(2)).toHaveText(String(daysLeft));
  await expect(page.getByText(`${daysLeft} days left`)).toBeVisible();

  // Cleanup: cancel the renewal so this member stays due for the next run
  const history = page.getByRole('list', { name: 'History' });
  const renewal = history.getByRole('listitem').filter({ has: page.getByRole('button', { name: 'Cancel membership' }) }).first();
  await renewal.getByRole('button', { name: 'Cancel membership' }).click();
  const dialog = page.getByRole('dialog', { name: /^Cancel the .* membership\?$/ });
  await dialog.getByLabel('Reason').fill('E2E cleanup');
  await dialog.getByRole('button', { name: 'Cancel membership' }).click();
  await expect(page.getByText('Membership cancelled')).toBeVisible();
});
