/// <reference types="vitest" />
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { VitePWA } from 'vite-plugin-pwa';
import { copyFileSync, mkdirSync, readdirSync, rmSync } from 'node:fs';
import { execSync } from 'node:child_process';
import { join, resolve } from 'node:path';
import type { Plugin } from 'vite';

/**
 * Source maps are built "hidden" (no sourceMappingURL in the bundle) so a crash stack copied from
 * the error screen can be mapped, but they are never deployed: after the build they are deleted
 * from dist, or moved to SOURCEMAP_DIR when that is set (a private place, never the site).
 */
const keepSourceMapsPrivate = (): Plugin => ({
  name: 'syno-private-sourcemaps',
  apply: 'build',
  enforce: 'post',
  closeBundle() {
    const dist = resolve(__dirname, 'dist');
    const target = process.env.SOURCEMAP_DIR ? resolve(process.env.SOURCEMAP_DIR) : null;
    const walk = (dir: string): string[] =>
      readdirSync(dir, { withFileTypes: true }).flatMap((e) => (e.isDirectory() ? walk(join(dir, e.name)) : [join(dir, e.name)]));
    for (const file of walk(dist).filter((p) => p.endsWith('.map'))) {
      if (target) {
        const to = join(target, file.slice(dist.length + 1));
        mkdirSync(resolve(to, '..'), { recursive: true });
        copyFileSync(file, to);
        rmSync(file);
      } else {
        rmSync(file);
      }
    }
  },
});

/** The commit this build is made from (Vercel sets VERCEL_GIT_COMMIT_SHA), shown on the crash screen. */
const buildId = () => {
  if (process.env.VERCEL_GIT_COMMIT_SHA) return process.env.VERCEL_GIT_COMMIT_SHA.slice(0, 7);
  try {
    return execSync('git rev-parse --short=7 HEAD', { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
  } catch {
    return 'dev';
  }
};

// https://vitejs.dev/config/
export default defineConfig({
  define: { __BUILD_ID__: JSON.stringify(buildId()) },
  build: { sourcemap: 'hidden' },
  plugins: [
    react(),
    keepSourceMapsPrivate(),
    VitePWA({
      // src/pwa/register.ts registers the worker and owns the single, guarded reload onto a new build
      registerType: 'prompt',
      injectRegister: false,
      // A new worker takes over at once; the service worker gets no source map (it would be served next to it)
      // public/push-sw.js adds the web push handlers (#16)
      workbox: { sourcemap: false, skipWaiting: true, clientsClaim: true, importScripts: ['/push-sw.js'] },
      includeAssets: ['favicon.ico', 'favicon.svg', 'icons/*.png'],
      manifest: {
        name: 'SYNO',
        short_name: 'SYNO',
        description: 'Gym management for every branch, and a pocket wellness tracker for members',
        theme_color: '#0B2B3A',
        background_color: '#F3F7F7',
        display: 'standalone',
        orientation: 'portrait',
        icons: [
          {
            src: '/icons/icon-192.png',
            sizes: '192x192',
            type: 'image/png',
          },
          {
            src: '/icons/icon-512.png',
            sizes: '512x512',
            type: 'image/png',
          },
          {
            src: '/icons/maskable-512.png',
            sizes: '512x512',
            type: 'image/png',
            purpose: 'maskable',
          },
        ],
      },
    }),
  ],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
  test: {
    globals: true,
    environment: 'jsdom',
    setupFiles: ['./src/setupTests.ts'],
    // Screen tests with antd sheets take several seconds on a busy machine; 5 s was flaky
    testTimeout: 20_000,
    // Playwright end-to-end specs run with `npm run e2e`, not with Vitest
    exclude: ['e2e/**', 'node_modules/**', 'dist/**'],
  },
});
