// Visual review: signs in as each role and captures key screens at phone and desktop widths.
// Usage: node screens.mjs <outDir> [light|dark] [en|hi]
import { chromium } from '@playwright/test';
import { mkdirSync } from 'node:fs';

const [outDir, theme = 'light', lang = 'en'] = process.argv.slice(2);
mkdirSync(outDir, { recursive: true });
const BASE = 'http://localhost:5173';
const PASSWORD = 'Demo@Pulse2026';

const plans = [
  { name: 'public', email: null, paths: ['/', '/login', '/join/does-not-exist'] },
  { name: 'owner', email: 'owner@irontemple.demo', paths: ['/owner', '/owner/approvals', '/owner/members', '/owner/renewals', '/owner/branches', '/owner/subscription'] },
  { name: 'branch', email: 'kothrud@irontemple.demo', paths: ['/branch', '/branch/members', '/branch/qr'] },
  { name: 'member', email: 'aarav.sharma0@member.demo', paths: ['/app', '/app/log', '/app/progress', '/app/me'] },
];

const browser = await chromium.launch();
for (const viewport of [{ width: 360, height: 800, tag: 'phone' }, { width: 1280, height: 800, tag: 'desktop' }]) {
  for (const plan of plans) {
    const context = await browser.newContext({ viewport, colorScheme: theme, locale: lang === 'hi' ? 'hi-IN' : 'en-IN' });
    await context.addInitScript((l) => localStorage.setItem('pp-lang', l), lang);
    const page = await context.newPage();
    const errors = [];
    page.on('pageerror', (e) => errors.push(e.message));
    page.on('console', (m) => m.type() === 'error' && errors.push(m.text()));
    if (plan.email) {
      await page.goto(`${BASE}/login`);
      await page.getByLabel(/email or phone|ईमेल या फ़ोन/i).fill(plan.email);
      await page.getByLabel(/^password$|^पासवर्ड$/i).fill(PASSWORD);
      await page.getByRole('button', { name: /log in|लॉग इन/i }).click();
      await page.waitForURL((url) => !url.pathname.startsWith('/login'), { timeout: 30000 });
    }
    for (const path of plan.paths) {
      await page.goto(`${BASE}${path}`);
      await page.waitForLoadState('networkidle');
      await page.waitForTimeout(800);
      const file = `${outDir}/${viewport.tag}-${plan.name}-${path.replace(/[/:?=]+/g, '_') || 'root'}.png`;
      await page.screenshot({ path: file, fullPage: viewport.tag === 'phone' });
      const overflow = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth);
      console.log(`${viewport.tag} ${plan.name} ${path}${overflow ? '  HORIZONTAL-OVERFLOW' : ''}`);
    }
    if (errors.length) console.log(`  errors (${plan.name}):`, [...new Set(errors)].slice(0, 5));
    await context.close();
  }
}
await browser.close();
