// Makes the smaller copies the page offers in srcset: <key>-desktop-720.webp and <key>-mobile-390.webp
// next to each full-size screenshot in public/shots. capture.mjs runs it at the end; it can also run
// on its own: node scripts/variants.mjs
import sharp from 'sharp';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const SMALL = { desktop: 720, mobile: 390 };

export async function makeVariants(dir) {
  let n = 0;
  for (const file of fs.readdirSync(dir)) {
    const m = file.match(/^(.+)-(desktop|mobile)\.webp$/);
    if (!m) continue;
    const width = SMALL[m[2]];
    await sharp(path.join(dir, file)).resize({ width }).webp({ quality: 78, effort: 6 }).toFile(path.join(dir, `${m[1]}-${m[2]}-${width}.webp`));
    n++;
  }
  return n;
}

if (process.argv[1] && fileURLToPath(import.meta.url) === path.resolve(process.argv[1])) {
  const dir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', 'public', 'shots');
  console.log(`${await makeVariants(dir)} smaller copies written`);
}
