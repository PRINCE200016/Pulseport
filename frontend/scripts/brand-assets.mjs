// Renders the SYNO brand bitmaps (D61) from the same ring geometry as the inline logo
// (src/components/brand/PulseTrace.tsx): PWA icons, favicon and the Android launcher and splash.
// Usage (from frontend/): node scripts/brand-assets.mjs
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname } from 'node:path';
import { chromium } from '@playwright/test';

const NAVY = '#0B2B3A';
const RING_PATH = 'M26.34 12.24A11 11 0 1 1 19.76 5.66';
const ring = (size, id = 'g') => `
  <svg width="${size}" height="${size}" viewBox="0 0 32 32" xmlns="http://www.w3.org/2000/svg">
    <defs><linearGradient id="${id}" x1="5" y1="27" x2="27" y2="5" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#22C55E"/><stop offset="1" stop-color="#14B8A6"/></linearGradient></defs>
    <path d="${RING_PATH}" fill="none" stroke="url(#${id})" stroke-width="6.5" stroke-linecap="round"/>
  </svg>`;

/** A tile: background (none, rounded square, circle or full) with the ring centred at `scale` of its size. */
const tile = (size, { bg = 'none', scale = 0.62 } = {}) => {
  const radius = bg === 'rounded' ? size * 0.22 : bg === 'circle' ? size / 2 : 0;
  const background = bg === 'none' ? 'transparent' : NAVY;
  return `<div style="width:${size}px;height:${size}px;display:grid;place-items:center;background:${background};border-radius:${radius}px">${ring(Math.round(size * scale))}</div>`;
};

/** Splash: navy screen with the white SYNO lockup (SYN + ring) in the middle. */
const splash = (w, h) => {
  const font = Math.round(Math.min(w, h) * 0.14);
  return `<div style="width:${w}px;height:${h}px;display:grid;place-items:center;background:${NAVY}">
    <span style="display:inline-flex;align-items:center;gap:${font * 0.06}px;font:800 ${font}px/1 Poppins, sans-serif;letter-spacing:0.02em;color:#fff">SYN${ring(Math.round(font * 0.8))}</span></div>`;
};

const targets = [
  ['public/icons/icon-192.png', 192, 192, tile(192, { bg: 'rounded' })],
  ['public/icons/icon-512.png', 512, 512, tile(512, { bg: 'rounded' })],
  ['public/icons/maskable-512.png', 512, 512, tile(512, { bg: 'full', scale: 0.46 })],
  ['public/icons/apple-touch-icon.png', 180, 180, tile(180, { bg: 'full', scale: 0.58 })],
];
const res = 'android/app/src/main/res';
for (const [dpi, legacy, fg] of [['mdpi', 48, 108], ['hdpi', 72, 162], ['xhdpi', 96, 216], ['xxhdpi', 144, 324], ['xxxhdpi', 192, 432]]) {
  targets.push([`${res}/mipmap-${dpi}/ic_launcher.png`, legacy, legacy, tile(legacy, { bg: 'rounded', scale: 0.6 })]);
  targets.push([`${res}/mipmap-${dpi}/ic_launcher_round.png`, legacy, legacy, tile(legacy, { bg: 'circle', scale: 0.56 })]);
  // Adaptive foreground: the launcher crops to a 66/108 safe zone, so the ring stays within it
  targets.push([`${res}/mipmap-${dpi}/ic_launcher_foreground.png`, fg, fg, tile(fg, { scale: 0.46 })]);
}
for (const [dir, w, h] of [['drawable', 480, 320], ['drawable-land-mdpi', 480, 320], ['drawable-land-hdpi', 800, 480], ['drawable-land-xhdpi', 1280, 720],
  ['drawable-land-xxhdpi', 1600, 960], ['drawable-land-xxxhdpi', 1920, 1280], ['drawable-port-mdpi', 320, 480], ['drawable-port-hdpi', 480, 800],
  ['drawable-port-xhdpi', 720, 1280], ['drawable-port-xxhdpi', 960, 1600], ['drawable-port-xxxhdpi', 1280, 1920]]) {
  targets.push([`${res}/${dir}/splash.png`, w, h, splash(w, h)]);
}
const favicons = [['favicon-32', 32], ['favicon-48', 48]];

const browser = await chromium.launch();
const page = await browser.newPage({ deviceScaleFactor: 1 });
const shot = async (html, w, h) => {
  await page.setViewportSize({ width: w, height: h });
  await page.setContent(`<html><head><link href="https://fonts.googleapis.com/css2?family=Poppins:wght@800&display=block" rel="stylesheet"></head>
    <body style="margin:0;background:transparent">${html}</body></html>`);
  await page.evaluate(() => document.fonts.ready);
  return page.screenshot({ omitBackground: true, clip: { x: 0, y: 0, width: w, height: h } });
};
for (const [file, w, h, html] of targets) {
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, await shot(html, w, h));
  console.log('wrote', file);
}

// favicon.ico: an ICO directory holding PNG images (supported by every current browser)
const pngs = [];
for (const [, size] of favicons) pngs.push([size, await shot(tile(size, { bg: 'rounded', scale: 0.64 }), size, size)]);
await browser.close();
const header = Buffer.alloc(6 + 16 * pngs.length);
header.writeUInt16LE(0, 0);
header.writeUInt16LE(1, 2);
header.writeUInt16LE(pngs.length, 4);
let offset = header.length;
pngs.forEach(([size, png], i) => {
  const e = 6 + i * 16;
  header.writeUInt8(size, e);
  header.writeUInt8(size, e + 1);
  header.writeUInt16LE(1, e + 4);
  header.writeUInt16LE(32, e + 6);
  header.writeUInt32LE(png.length, e + 8);
  header.writeUInt32LE(offset, e + 12);
  offset += png.length;
});
writeFileSync('public/favicon.ico', Buffer.concat([header, ...pngs.map(([, png]) => png)]));
console.log('wrote public/favicon.ico');

// favicon.svg: the ring alone, crisp at any size
writeFileSync('public/favicon.svg', ring(32).trim() + '\n');
console.log('wrote public/favicon.svg');
