/// <reference types="vitest" />
import { defineConfig, type Plugin } from 'vite';
import react from '@vitejs/plugin-react';
import { config } from './src/config';

declare const process: { env: Record<string, string | undefined> };

/**
 * Canonical, og:url and an absolute og:image need this site's own address: config.SITE_URL, or on
 * Vercel the project's production domain. Without either (a local build) the canonical and og:url
 * tags are left out and og:image stays relative, so nothing points at a wrong domain.
 */
const siteUrl = (): Plugin => ({
  name: 'site-url',
  transformIndexHtml: {
    order: 'pre',
    handler: (html: string) => {
      const vercel = process.env.VERCEL_PROJECT_PRODUCTION_URL;
      const base = (config.SITE_URL || (vercel ? `https://${vercel}` : '')).replace(/\/$/, '');
      if (base) return html.replaceAll('%SITE_URL%', base);
      return html
        .split('\n')
        .filter((line) => !/rel="canonical"|property="og:url"/.test(line))
        .join('\n')
        .replaceAll('%SITE_URL%', '');
    },
  },
});

export default defineConfig({
  plugins: [react(), siteUrl()],
  build: { sourcemap: false },
  test: { environment: 'jsdom', globals: true },
});
