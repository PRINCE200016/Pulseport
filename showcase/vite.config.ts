/// <reference types="vitest" />
import { defineConfig, type Plugin } from 'vite';
import react from '@vitejs/plugin-react';
import { config } from './src/config';

/** Absolute og:url / og:image from SITE_URL in src/config.ts (social cards need full URLs). */
const siteUrl = (): Plugin => ({
  name: 'site-url',
  transformIndexHtml: { order: 'pre', handler: (html: string) => html.replaceAll('%SITE_URL%', config.SITE_URL.replace(/\/$/, '')) },
});

export default defineConfig({
  plugins: [react(), siteUrl()],
  build: { sourcemap: false },
  test: { environment: 'jsdom', globals: true },
});
