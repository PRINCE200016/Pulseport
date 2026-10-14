import { expect, test } from '@playwright/test';
import { openSelect, selectOptions, signIn, sql, stamp } from './helpers';

// QR registration -> branch admin approval -> first log (MASTER_PLAN F5). Uses one public join per run.
test('a member joins by QR, is approved by the branch admin and saves a first log', async ({ browser }) => {
  const id = stamp();
  const name = `E2E Member ${id}`;
  const email = `e2e.member.${id}@example.com`;
  const phone = `9${Date.now().toString().slice(-9)}`;
  const password = 'E2E@Member2026';
  const kothrudToken = sql("select member_qr_token from branches where name = 'Kothrud'");

  // 1. Join from the Kothrud QR with consent
  const memberContext = await browser.newContext();
  const member = await memberContext.newPage();
  await member.goto(`/join/${kothrudToken}`);
  // The QR opens the gym's welcome page first (add-on W1); Join opens the form
  await expect(member.getByRole('article', { name: /Welcome to Iron Temple/ })).toBeVisible();
  await expect(member.getByRole('heading', { level: 1 })).toHaveText(/Iron Temple/);
  await member.getByRole('button', { name: /^Join Iron Temple/ }).click();
  await expect(member).toHaveURL(/step=form/);
  await member.getByLabel('Full name').fill(name);
  await member.getByLabel('Mobile number').fill(phone);
  await member.getByLabel('Email').fill(email);
  await member.getByLabel('Password', { exact: true }).fill(password);
  await member.getByRole('checkbox', { name: /I agree to PulsePort storing my health/ }).check();
  await member.getByRole('button', { name: /^Join Iron Temple/ }).click();
  await expect(member).toHaveURL(/\/pending\?from=join/);
  await expect(member.getByRole('heading', { name: 'Your registration is waiting for approval' })).toBeVisible();

  // 2. The Kothrud branch admin approves with a plan and a start date
  const staffContext = await browser.newContext();
  const staff = await staffContext.newPage();
  await signIn(staff, 'kothrud@irontemple.demo');
  await staff.goto('/branch/approvals');
  const card = staff.getByRole('article', { name });
  await card.getByRole('button', { name: 'Approve member' }).click();
  const sheet = staff.getByRole('dialog', { name: `Approve ${name}` });
  await openSelect(sheet.getByLabel('Membership plan'));
  await selectOptions(staff).first().click();
  await expect(sheet.getByLabel('Start date')).not.toHaveValue('');
  await expect(sheet.getByText('Choose a plan to see the end date')).toHaveCount(0);
  await sheet.getByRole('button', { name: 'Approve member' }).click();
  await expect(staff.getByText(new RegExp(`${name} approved\\. Member code `))).toBeVisible();
  await expect(card).toHaveCount(0);
  await staffContext.close();

  // 3. The new member signs in, logs steps and sees them saved and on Home
  await signIn(member, email, password);
  await expect(member).toHaveURL(/\/app$/);
  await member.getByRole('navigation', { name: 'Main navigation' }).getByRole('link', { name: 'Log' }).click();
  await expect(member).toHaveURL(/\/app\/log$/);
  const steps = member.getByRole('textbox', { name: 'Steps', exact: true });
  await steps.fill('7654');
  await member.getByRole('button', { name: 'Save log' }).click();
  await expect(member.getByRole('button', { name: 'Saved' })).toBeVisible();

  await member.reload();
  await expect(member.getByRole('textbox', { name: 'Steps', exact: true })).toHaveValue(/7,?654/);
  await member.getByRole('navigation', { name: 'Main navigation' }).getByRole('link', { name: 'Home' }).click();
  await expect(member.getByText(/^Today: 7,654 of [\d,]+ steps/)).toBeAttached();
  await memberContext.close();
});
