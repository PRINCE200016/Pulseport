// Captures the product screenshots the showcase shows, as WebP files in public/shots/.
//
// What it needs
//   1. The backend on a DEMO database only (never production data), e.g. pulseport_showcase with the
//      fictional FitZone Gym, on http://localhost:8080.
//   2. The frontend dev server on http://localhost:5173 (cd frontend && npm run dev); it proxies /api.
//   3. One Chromium for Playwright: npx playwright install chromium
//   4. The demo logins as environment variables (nothing is stored in the repo):
//        SHOWCASE_OWNER=owner@...    SHOWCASE_OWNER_PASSWORD=...
//        SHOWCASE_ADMIN=<staff ID>   SHOWCASE_ADMIN_PASSWORD=...   (a branch admin)
//        SHOWCASE_MEMBER=member@...  SHOWCASE_MEMBER_PASSWORD=...  (an active member with some logs)
//        SHOWCASE_PLATFORM=admin@... SHOWCASE_PLATFORM_PASSWORD=...
//      Optional: SHOWCASE_BASE (default http://localhost:5173), SHOWCASE_GYM (default FitZone),
//      SHOWCASE_ONLY=owner,member to run some roles only.
//      SHOWCASE_NOW=2026-11-13T10:30:00+05:30 sets the browser clock, so greetings and
//      "inside since" read like a gym morning (match it to when the demo data was seeded).
//
// Run:  npm run capture        Then: npm run og (the social card uses two of the shots).
//
// Sizes: desktop 1440x900 at 1x -> 1440x900; mobile 390x844 at 2x -> 780x1688. These match SIZE in
// src/App.tsx so the page reserves the right space. Member screens use the Android app UI (v3).
import { chromium } from '@playwright/test';
import sharp from 'sharp';
import { makeVariants } from './variants.mjs';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const OUT = path.join(root, 'public', 'shots');
const RAW = path.join(root, 'scripts', '.raw');
fs.mkdirSync(OUT, { recursive: true });
fs.mkdirSync(RAW, { recursive: true });

const BASE = (process.env.SHOWCASE_BASE ?? 'http://localhost:5173').replace(/\/$/, '');
const API = `${BASE}/api/v1`;
const GYM = process.env.SHOWCASE_GYM ?? 'FitZone';
const ONLY = process.env.SHOWCASE_ONLY?.split(',').map((s) => s.trim());
const NOW = process.env.SHOWCASE_NOW ? new Date(process.env.SHOWCASE_NOW) : null;
/**
 * A new page whose Date starts at SHOWCASE_NOW and keeps ticking. Only Date is shifted:
 * Playwright's page.clock also stops the animation clock, which leaves lists faded out.
 */
async function newPage(context) {
  const page = await context.newPage();
  if (NOW)
    await page.addInitScript((target) => {
      const Real = Date;
      const offset = target - Real.now();
      class Shifted extends Real {
        constructor(...args) {
          if (args.length === 0) super(Real.now() + offset);
          else super(...args);
        }
        static now() {
          return Real.now() + offset;
        }
      }
      globalThis.Date = Shifted;
    }, NOW.getTime());
  return page;
}
const login = (role) => {
  const id = process.env[`SHOWCASE_${role}`];
  const password = process.env[`SHOWCASE_${role}_PASSWORD`];
  if (!id || !password) throw new Error(`Set SHOWCASE_${role} and SHOWCASE_${role}_PASSWORD`);
  return { id, password };
};

const VIEW = {
  desktop: { viewport: { width: 1440, height: 900 }, deviceScaleFactor: 1 },
  mobile: { viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true },
};
const problems = [];
const done = [];

/** A logged-in page for one role, device, language and theme. */
async function session(browser, { role, device, lang = 'en', theme = 'light', app = false }) {
  const context = await browser.newContext({ ...VIEW[device], colorScheme: theme, locale: lang === 'hi' ? 'hi-IN' : 'en-IN', timezoneId: 'Asia/Kolkata' });
  await context.addInitScript(
    ([l, th, a]) => {
      localStorage.setItem('pp-lang', l);
      localStorage.setItem('pp-theme', th);
      localStorage.setItem('pp-setup-done', '1');
      for (const r of ['GYM_OWNER', 'BRANCH_ADMIN', 'MEMBER', 'PLATFORM_ADMIN']) localStorage.setItem(`pp-guide-seen-${r}`, '1');
      if (a) localStorage.setItem('pp-app-ui', '1');
    },
    [lang, theme, app],
  );
  const page = await newPage(context);
  page.on('response', (r) => {
    if (r.url().includes('/api/') && r.status() >= 500) problems.push(`${role}/${device}: ${r.status()} ${new URL(r.url()).pathname}`);
  });
  const { id, password } = login(role);
  await page.goto(`${BASE}/login`);
  await page.locator('#root input:not([type=radio]):not([type=password])').first().fill(id);
  await page.locator('input[type=password]').fill(password);
  await page.locator('button[type=submit]').click();
  await page.waitForURL((u) => !u.pathname.startsWith('/login'), { timeout: 60_000 });
  return { context, page };
}

/** Waits for the screen to settle, runs an optional action, saves <key>-<device>.webp. */
async function shot(page, key, device, url, action) {
  try {
    if (url) await page.goto(`${BASE}${url}`);
    await page.waitForLoadState('networkidle', { timeout: 20_000 }).catch(() => undefined);
    await page.waitForTimeout(800);
    if (action) await action(page);
    await page.waitForLoadState('networkidle', { timeout: 10_000 }).catch(() => undefined);
    // No blinking carets, no half-finished animations in a still picture
    await page.addStyleTag({ content: '*{caret-color:transparent!important;animation-duration:0s!important;transition-duration:0s!important}' });
    await page.waitForTimeout(500);
    const raw = path.join(RAW, `${key}-${device}.png`);
    await page.screenshot({ path: raw });
    const file = path.join(OUT, `${key}-${device}.webp`);
    await sharp(raw).webp({ quality: device === 'desktop' ? 80 : 82, effort: 6 }).toFile(file);
    done.push(`${key}-${device}`);
  } catch (e) {
    problems.push(`${key}-${device}: ${String(e.message).split('\n')[0]}`);
  }
}

const both = ['desktop', 'mobile'];

/** Gym owner: the admin screens, at both sizes. */
async function owner(browser) {
  for (const device of both) {
    const { context, page } = await session(browser, { role: 'OWNER', device });
    await shot(page, 'owner-dashboard', device, '/owner');
    await shot(page, 'owner-money', device, '/owner/money');
    await shot(page, 'owner-expenses', device, '/owner/expenses');
    await shot(page, 'owner-members', device, '/owner/members');
    await shot(page, 'owner-member-add', device, '/owner/members/new');
    await shot(page, 'owner-approvals', device, '/owner/approvals');
    await shot(page, 'owner-renewals', device, '/owner/renewals');
    await shot(page, 'owner-attendance', device, '/owner/attendance');
    await shot(page, 'owner-classes', device, '/owner/classes');
    await shot(page, 'owner-training', device, '/owner/training');
    await shot(page, 'owner-plans', device, '/owner/plans');
    await shot(page, 'owner-staff', device, '/owner/branch-admins');
    await shot(page, 'owner-branches', device, '/owner/branches');
    await shot(page, 'owner-whatsapp', device, '/owner/whatsapp');
    await shot(page, 'owner-enquiries', device, '/owner/enquiries');
    await shot(page, 'owner-reports', device, '/owner/reports');
    await shot(page, 'owner-monthly-report', device, '/owner/gym', async (p) => {
      await p.locator('#pp-monthly-report').scrollIntoViewIfNeeded();
    });
    if (device === 'desktop') await shot(page, 'owner-import', device, '/owner/import');
    await context.close();
  }
  // Hindi (light) and dark (English)
  for (const device of both) {
    const hi = await session(browser, { role: 'OWNER', device, lang: 'hi' });
    await shot(hi.page, 'hi-owner-dashboard', device, '/owner');
    await hi.context.close();
    const dark = await session(browser, { role: 'OWNER', device, theme: 'dark' });
    await shot(dark.page, 'dark-owner-money', device, '/owner/money');
    await dark.context.close();
  }
}

/** Branch admin: the staff ID sign-in, today and the punch-in QR. */
async function admin(browser) {
  const ctx = await browser.newContext({ ...VIEW.mobile, colorScheme: 'light', locale: 'en-IN' });
  await ctx.addInitScript(() => localStorage.setItem('pp-lang', 'en'));
  const p = await newPage(ctx);
  await shot(p, 'admin-login', 'mobile', '/login', async (pg) => {
    await pg.locator('#root input:not([type=radio]):not([type=password])').first().fill(login('ADMIN').id);
  });
  await ctx.close();
  for (const device of both) {
    const { context, page } = await session(browser, { role: 'ADMIN', device });
    await shot(page, 'admin-today', device, '/branch');
    await shot(page, 'admin-qr', device, '/branch/qr');
    await context.close();
  }
}

/** Member: the Android app UI (v3), phone only. */
async function member(browser) {
  const { context, page } = await session(browser, { role: 'MEMBER', device: 'mobile', app: true });
  await shot(page, 'member-today', 'mobile', '/app');
  await shot(page, 'member-quicklog', 'mobile', '/app/log', async (p) => {
    await p.locator('.ant-btn-primary.ant-btn-block').last().click();
    await p.locator('.ant-drawer-content, [role=dialog]').last().waitFor({ timeout: 10_000 });
  });
  await shot(page, 'member-stats', 'mobile', '/app/stats');
  await shot(page, 'member-balance', 'mobile', '/app/stats', async (p) => {
    // Body balance card at the top of the screen, under the header
    await p.locator('text=/body balance/i').first().evaluate((el) => {
      el.scrollIntoView({ block: 'start' });
      window.scrollBy(0, -72);
    });
  });
  await shot(page, 'member-journey', 'mobile', '/app/journey');
  await shot(page, 'member-diet', 'mobile', '/app/journey?view=diet');
  await shot(page, 'member-classes', 'mobile', '/app/classes');
  await shot(page, 'member-membership', 'mobile', '/app/me/membership');
  await shot(page, 'member-chat', 'mobile', '/app/buddy');
  await shot(page, 'member-notifications', 'mobile', '/app/notifications');
  await shot(page, 'member-setup', 'mobile', '/app/setup');
  await shot(page, 'member-data', 'mobile', '/app/me/data');
  await shot(page, 'member-reports', 'mobile', '/app/me/reports', async (p) => {
    const href = await p.locator('a[href*="/app/me/reports/"]').first().getAttribute('href');
    if (href) await page.evaluate((h) => sessionStorage.setItem('showcase-report', h), href);
  });
  const report = await page.evaluate(() => sessionStorage.getItem('showcase-report'));
  if (report) await shot(page, 'member-report', 'mobile', report);
  else problems.push('member-report: no report in the list (add a weekly report for this member)');
  await context.close();

  const hi = await session(browser, { role: 'MEMBER', device: 'mobile', app: true, lang: 'hi', theme: 'dark' });
  await shot(hi.page, 'hi-member-today', 'mobile', '/app');
  await hi.context.close();
}

/** Platform admin: the gyms directory and a branch join QR; also finds the public gym page. */
async function platform(browser) {
  const { context, page } = await session(browser, { role: 'PLATFORM', device: 'desktop' });
  await shot(page, 'platform-gyms', 'desktop', '/platform/gyms');
  await page.goto(`${BASE}/platform/gyms?search=${encodeURIComponent(GYM)}`);
  await page.waitForLoadState('networkidle').catch(() => undefined);
  const gymLink = await page.locator('a[href^="/platform/gyms/"]').first().getAttribute('href').catch(() => null);
  if (!gymLink) {
    problems.push(`platform: gym "${GYM}" not found`);
    await context.close();
    return;
  }
  await shot(page, 'platform-qr', 'desktop', `${gymLink}?tab=branches`, async (p) => {
    await p.locator('.pp-pbranch button').first().click();
    await p.locator('img.pp-pqr__img').waitFor({ timeout: 15_000 });
  });
  // The branch join link (shown with the QR) opens the public gym page with the enquiry form
  const joinUrl = await page.locator('code.pp-pqr__link').first().textContent({ timeout: 5_000 }).catch(() => null);
  await context.close();
  if (!joinUrl) {
    problems.push('public-gym-page: no join link found next to the branch QR');
    return;
  }
  const ctx = await browser.newContext({ ...VIEW.mobile, colorScheme: 'light', locale: 'en-IN' });
  await ctx.addInitScript(() => localStorage.setItem('pp-lang', 'en'));
  const p = await newPage(ctx);
  await shot(p, 'public-gym-page', 'mobile', new URL(joinUrl, BASE).pathname);
  await ctx.close();
}

const roles = { owner, admin, member, platform };
const browser = await chromium.launch();
try {
  for (const [name, run] of Object.entries(roles)) {
    if (ONLY && !ONLY.includes(name)) continue;
    console.log(`capturing ${name}...`);
    try {
      await run(browser);
    } catch (e) {
      problems.push(`${name}: ${String(e.message).split('\n')[0]}`);
    }
  }
} finally {
  await browser.close();
}
console.log(`${done.length} screenshots in public/shots, ${await makeVariants(OUT)} smaller copies`);
if (problems.length) {
  console.log(`\nPROBLEMS\n${problems.join('\n')}`);
  process.exitCode = 1;
}
