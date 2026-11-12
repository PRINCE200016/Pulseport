// Puts the server-rendered page into dist/index.html. Runs after `vite build` and
// `vite build --ssr src/prerender.tsx --outDir dist-ssr` (see the build script in package.json).
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const { render } = await import(pathToFileURL(path.join(root, 'dist-ssr', 'prerender.js')).href);
const file = path.join(root, 'dist', 'index.html');
const html = fs.readFileSync(file, 'utf8');
if (!html.includes('<div id="root"></div>')) throw new Error('dist/index.html has no empty #root');
let out = html.replace('<div id="root"></div>', `<div id="root">${render()}</div>`);
// Inline the stylesheet: one round trip less before the first paint on slow mobile networks
out = out.replace(/<link rel="stylesheet"[^>]*href="(\/assets\/[^"]+\.css)"[^>]*>/, (_, href) => {
  // font-display: optional (with the preload below): fast connections get Inter at once, slow ones keep
  // the system font for that visit instead of re-drawing the headline late (LCP) or shifting text
  const css = fs.readFileSync(path.join(root, 'dist', href), 'utf8').replaceAll('font-display:swap', 'font-display:optional');
  return `<style>${css}</style>`;
});
// Fetch the Latin text font straight away so the swap from the fallback font does not move text
const font = out.match(/\/assets\/inter-latin-wght-normal-[^)"']+\.woff2/);
if (font) out = out.replace('</title>', `</title>
    <link rel="preload" href="${font[0]}" as="font" type="font/woff2" crossorigin />`);
fs.writeFileSync(file, out);
fs.rmSync(path.join(root, 'dist-ssr'), { recursive: true, force: true });
console.log('prerendered dist/index.html');
