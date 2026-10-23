import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { signIn, signInAdmin } from './helpers';

// F5 accessibility pass: WCAG 2.1 A/AA checks (labels, contrast, ARIA, keyboard reach) on the main
// screens of every role, at 360 px, in light and dark mode.
const WCAG = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];
const MODES = ['light', 'dark'] as const;

type Area = { name: string; signIn: (page: Page) => Promise<void>; paths: string[] };

const AREAS: Area[] = [
  { name: 'public', signIn: async () => {}, paths: ['/', '/login', '/forgot-password'] },
  {
    name: 'platform',
    signIn: signInAdmin,
    paths: ['/platform', '/platform/gym-requests', '/platform/gyms', '/platform/plans', '/platform/buddy-templates', '/platform/ai-usage', '/platform/pulsy', '/platform/settings'],
  },
  {
    name: 'owner',
    signIn: (page) => signIn(page, 'owner@irontemple.demo'),
    paths: ['/owner', '/owner/members', '/owner/branches', '/owner/reports', '/owner/transfers', '/owner/announcements', '/owner/pulsy', '/owner/delete-requests', '/owner/gym', '/owner/gym-page', '/owner/whatsapp', '/owner/whatsapp/templates'],
  },
  {
    name: 'branch',
    signIn: (page) => signIn(page, 'kothrud@irontemple.demo'),
    paths: ['/branch', '/branch/approvals', '/branch/renewals', '/branch/attendance', '/branch/inactive-members', '/branch/pulsy', '/branch/delete-requests', '/branch/whatsapp'],
  },
  {
    name: 'member',
    signIn: (page) => signIn(page, 'aarav.sharma0@member.demo'),
    paths: ['/app', '/app/log', '/app/progress', '/app/buddy', '/app/me', '/app/me/badges', '/app/me/settings', '/app/me/data'],
  },
];

/**
 * Waits until requests, skeletons and animations have settled, so the scan judges the final colours
 * (a list fading in is blended with the background and would be reported as low contrast).
 */
const settle = async (page: Page) => {
  await page.waitForLoadState('networkidle');
  await expect(page.locator('.ant-skeleton')).toHaveCount(0, { timeout: 15_000 });
  await page.waitForFunction(() => document.getAnimations().every((a) => a.playState !== 'running'), null, { timeout: 15_000 });
};

test.use({ contextOptions: { reducedMotion: 'reduce' } });

for (const mode of MODES) {
  for (const area of AREAS) {
    test(`${area.name} screens have no WCAG A/AA violations (${mode})`, async ({ page }) => {
      await page.addInitScript((m) => localStorage.setItem('pp-theme', m), mode);
      await area.signIn(page);
      const found: string[] = [];
      for (const path of area.paths) {
        await page.goto(path);
        await settle(page);
        const { violations } = await new AxeBuilder({ page }).withTags(WCAG).analyze();
        for (const v of violations) {
          for (const node of v.nodes) found.push(`${path} | ${v.id} (${v.impact}) | ${node.target.join(' ')} | ${node.failureSummary?.split('\n')[1]?.trim() ?? ''}`);
        }
      }
      expect(found, found.join('\n')).toEqual([]);
    });
  }
}
