// Renders og/og.html to public/og-image.png (1200x630) for Open Graph and Twitter cards.
// Run after the screenshots exist (npm run capture), so the card shows the real product:
//   npm run og
// Needs a Chromium for Playwright once: npx playwright install chromium
import { chromium } from '@playwright/test';
import { fileURLToPath, pathToFileURL } from 'node:url';
import path from 'node:path';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 1200, height: 630 }, deviceScaleFactor: 1 });
await page.goto(pathToFileURL(path.join(root, 'og', 'og.html')).href);
await page.waitForLoadState('networkidle').catch(() => undefined);
await page.evaluate(() => document.fonts.ready);
const out = path.join(root, 'public', 'og-image.png');
await page.screenshot({ path: out, type: 'png' });
await browser.close();
console.log(`wrote ${path.relative(root, out)}`);
