# SYNO showcase site

A static sales site for SYNO, separate from the product. It has its own package (Vite + React + TypeScript), makes no backend calls, and deploying it does not touch the main frontend.

## Commands

```bash
npm install
npm run dev       # local preview
npm test          # Vitest smoke tests
npm run build     # type-check, build to dist/, prerender the page into dist/index.html
npm run capture   # product screenshots -> public/shots/*.webp (see below)
npm run og        # social card -> public/og-image.png (run after capture)
```

## Before sharing the link

Edit `src/config.ts`:
- `SITE_URL` is this site's own address. It's used for the canonical link, og:url and the absolute social image.
  - While it's empty, a Vercel build uses the project's production domain.
  - A local build leaves those tags out.
  - Never use the app's domain here: `og-image.png` isn't there.
- `APP_URL` is the live app, for the "Open the app" links.
- Contact details:
  - With only an email set, "Book a free demo" opens an email with a prefilled request (gym, city, branches, members, preferred time).
  - Setting a WhatsApp number switches the button to WhatsApp.
  - An empty phone or WhatsApp hides that button.
- Privacy and terms links.

Pricing, testimonials, customer logos and the founder note stay hidden until you fill them in. Add only real content, with permission.

## Deploy (Vercel)

Create a new Vercel project from this repository and set **Root Directory = `showcase`**. Vercel then uses `vercel.json` here: Vite, `npm run build`, output `dist`. The main frontend project is unaffected.

## Screenshots

`scripts/capture.mjs` signs in as each role and saves the screens at 1440x900 (desktop) and 390x844 at 2x (phone), as WebP. Member screens use the Android app UI.

Use a demo database only, never real gym data. The FitZone demo is `pulseport_showcase`; how to seed it is in `scripts/demo/README.md` on the `showcase-demo` branch.

1. Start the backend on the demo database with `-Duser.timezone=UTC`. Without it, class times shift locally.
2. Start the frontend dev server on port 5173, with `/api` proxied to that backend. The backend only accepts the 5173 origin.
3. Pass the logins as environment variables (they are never stored in the repo): `SHOWCASE_OWNER`, `SHOWCASE_ADMIN` (a staff ID), `SHOWCASE_MEMBER`, `SHOWCASE_PLATFORM`, each with a matching `*_PASSWORD`.
4. Optional: `SHOWCASE_ONLY=owner,member` captures only those roles.

5. `SHOWCASE_NOW=2026-11-13T10:30:00+05:30` sets the browser clock, so greetings and "inside since" read like a gym morning. Match it to the date the demo data was seeded for.

The script header has the details. It also writes the smaller copies used in `srcset` (`scripts/variants.mjs`). Image sizes must match `SIZE` and `SMALL` in `src/App.tsx`.

## Performance notes

- The build prerenders the page and inlines the CSS; the client then hydrates it.
- Fonts are self-hosted (Inter, Noto Sans Devanagari) with `font-display: optional` and a preload.
- On phones, the features switch to an accordion after the first scroll, so load does no extra work.
- Lighthouse on the local preview: mobile 94–95 performance, desktop 100; accessibility, best practices and SEO are 100.
