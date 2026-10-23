# PulsePort — Frontend Design Specification (DESIGN.md)

> **Scan. Join. Track. Thrive.**
> Design system and screen specification for the PulsePort web app (React + Vite + TypeScript + Ant Design, PWA).
> Source of truth for product rules: *PulsePort Product & Technical Specification v1.0 (9 Oct 2026)*. Where this file and the spec disagree on behaviour, the spec wins; where they disagree on look and feel, this file wins.

| | |
|---|---|
| Version | 1.3 (visual refresh R1, section 1.6). 1.2: (mobile-first for every role, per-role shells, full screen inventory mapped to every backend endpoint, coverage matrix, backend gaps) |
| Date | 11 October 2026 |
| Audience | Frontend developers, UI/UX designers, QA |
| Backend status | Kept current by the backend team after every milestone. Implemented so far: Phase 1 (auth, gym onboarding, subscriptions, platform admin) and M2.0–M2.3 (rate limits, gym profile, branches, branch admins, branch QR, membership plans, set-password links, member registration and approvals, member management and memberships, bulk import) , Phase 3 (workout types, member health tracking, staff activity view) and Phase 4 (notifications, reminders, dashboards, demo data). Backend MVP complete. See section 13 and `docs/PROGRESS.md` |
| Scope | Web app MVP (all four roles plus public pages), installable PWA, designed phone first (360 px) for every role |
| Stack constraints | Ant Design 5 (theme tokens), React Router, Recharts, react-i18next (en / hi), light + dark mode |

---

## 0. How to use this file

**Designers and design tools:** read sections 1 to 6 for the visual language, then generate screens from section 8 (screen inventory). Each screen lists its route, shell, purpose, data, actions, states and handled error codes. Design every screen at 360 px first, then the tablet and desktop variants. Use the copy given here, not lorem ipsum.

**Reviewers:** Appendix A is the coverage matrix: every backend endpoint (95 operations) mapped to the role that calls it and the screen route where it is used. Section 14 lists open questions and backend gaps: screens or details that the backend does not support yet and that are therefore **not** designed as if they existed.

**Frontend developers:** section 3 contains the Ant Design `ThemeConfig` and CSS variables ready to paste. Section 7 lists every shared component with props and states. Section 9 maps backend error codes to UI behaviour. Section 13 is the backend API reference: every endpoint the backend supports today, with request and response shapes, roles, rules and errors. Screens in section 8 that need an endpoint not yet listed in section 13 belong to a later milestone; build them only when it appears there.

**QA:** section 10 is the visual acceptance checklist.

**Brief for a design generator (copy as-is):**

```
Design the PulsePort web app using DESIGN.md. Every role is designed phone first (360px).
Two personalities share one system:
(1) Member area: app-like, bottom tab bar, warm and motivating, built around the
"today pulse" ring.
(2) Admin areas (Platform Admin, Gym Owner, Branch Admin): calm and dense. On phones a
compact top bar plus a 5-item bottom navigation, lists as cards, filters in a bottom
sheet, sticky primary action. On desktop a sidebar with Ant Design tables and forms.
Use the Harbour / Pulse / Turmeric palette, Anek (display + numbers) and Mukta (body),
English and Hindi text, light and dark mode. Start with: Member Home, Member Log,
Branch Admin Dashboard, Pending Approvals (phone), Platform Gym detail (phone).
```

---

## 1. Design direction

### 1.1 What the product is, in one line
A gym management system for Indian gyms and gym chains, plus a pocket wellness tracker for their members, with an AI workout buddy that talks like a friend.

### 1.2 Two audiences, one family

| | Member area (`/app/*`) | Admin areas (`/platform/*`, `/owner/*`, `/branch/*`) |
|---|---|---|
| Who | Gym members, mostly on mid-range Android phones, often on mobile data | Gym owners, front-desk managers, the PulsePort team |
| Device | Phone first (360 to 430 px), installed as PWA | **Phone first as well** (front-desk staff and owners run the gym from a phone). Designed at 360 px, then expanded for tablet (768 px) and desktop (≥ 992 px) |
| Feeling | A training partner: energetic, warm, celebratory, never preachy | A front desk that runs itself: calm, dense, trustworthy |
| Job | Log a day in under 30 seconds, see progress, keep the streak | Approve, renew, spot problems (expiring, inactive), act quickly |
| Boldness | High: big numbers, the pulse ring, colour for wins | Low: neutral surfaces, colour only for status and action |

### 1.3 The idea: "the pulse and the port"
- **Pulse** — a single heartbeat line (an ECG-style trace) is the brand's only decorative motif. It appears as the logo mark, the streak trace on Home, the loading indicator and the empty-state illustration. Nowhere else. No gradients, blobs or abstract shapes.
- **Port** — entry is by scan. The QR poster and the join page are treated as the "front door" and get the most brand expression after the member Home.

### 1.4 Principles
1. **Spend boldness in one place per screen.** On member Home it is the Today Pulse ring. On admin dashboards it is the "needs action" strip. Everything else stays quiet.
2. **Colour means something.** Pulse pink = the member's own effort. Turmeric = streaks and badges (achievement). Status colours are reserved for status. Harbour blue = navigation and primary actions.
3. **Numbers are the hero.** Steps, minutes, days left: always big, condensed, tabular. Labels small and lowercase-sentence case.
4. **Hindi is first-class, not a translation.** Every layout must survive Devanagari text that is ~25% taller and up to 40% longer.
5. **Never shame.** No red for "missed" goals. Under-goal progress is shown in neutral, not as failure.
6. **Speed is a feature.** Skeletons, not spinners. Optimistic updates for logging. Every member screen usable on a slow 4G connection.
7. **Security lives in the backend.** UI hides what a role cannot do but never relies on it.
8. **Phone first for every role.** Each screen is designed at 360 px before any larger layout. A desktop layout may add columns and side panels; it never adds a feature the phone layout lacks.
9. **Design only what the backend supports.** A screen element that needs data or an action the API does not offer is listed in section 14, not drawn.

### 1.5 Craft rules (testable)

These rules turn general interface-quality guidance into checks a reviewer can run on any PulsePort screen. Each one is pass/fail.

**Design read.** PulsePort is a product UI for gym staff and members in India: calm and dense for staff, warm and celebratory for members, phone first for both. It uses Ant Design themed with the tokens in section 3, not a second design system.

**Avoid the templated look.**
- One accent per surface: Harbour for navigation and primary actions. Pulse and Turmeric only for the member's own effort and achievements (3.1). No gradients, glows, blobs or glassmorphism anywhere.
- No row of three identical cards as decoration. KPI rows are allowed because the numbers differ in meaning; each `StatCard` links to the list it counts.
- Cards only where a surface is a real unit (a gym, a branch, a pending registration). Group everything else with spacing and a single divider.
- One radius scale (3.3). Never mix pill buttons into a square-cornered admin form, except the documented pill uses (log quick buttons, segmented filters, water counter).
- Colored dots only for real status (the dot inside `StatusTag`). No decorative dots in menus, lists or headings.
- No eyebrow labels (small upper-case text above headings), no section numbering in the UI, no "Step 1 / Step 2" labels except the import wizard where the sequence is real.
- Sample data in designs uses realistic Indian names, gyms and numbers from section 13 (Iron Temple Fitness, Koramangala, GYM0007-M0042). No "John Doe", no lorem ipsum, no fake-perfect numbers.

**Copy and typography in the UI.**
- Sentence case for every label, heading and button (4.1). This is a deliberate project choice and overrides any Title Case guideline.
- UI strings use a hyphen or a sentence break, never an em dash or en dash as a separator. Ranges are written "1-30", "8-72 characters".
- Use the single ellipsis character "…" in loading text and placeholders ("Saving…", "Search by name or code…").
- Numbers: `font-variant-numeric: tabular-nums` in tables, KPIs and timers; dates and numbers formatted with `Intl` (`en-IN` / `hi-IN`), never hard-coded patterns; a non-breaking space between a number and its unit ("8,000 steps", "₹1,500").
- Long content never breaks a layout: names and emails truncate with an ellipsis in lists (full value in the detail view and in a `title` tooltip on pointer devices), flex children set `min-width: 0`, addresses wrap. Every list design is checked with a 4-character name, a 60-character Devanagari gym name and a 50-character email.
- Brand names and codes (PulsePort, GYM0007-B01, member codes) are never translated.

**States.** Every data screen designs five states: loading (skeleton shaped like the final layout, never a lone spinner), empty (message plus the action that fills it), error (what happened plus a retry or next step, with the request id), partial (some sections failed: the rest stays usable) and permission/status (the error codes in section 9). Buttons keep their label and show an inline spinner while their request runs; they are enabled until the request starts, then disabled until it ends (no double submit).

**Interaction.**
- Every pressable element has hover (pointer devices only, `@media (hover: hover) and (pointer: fine)`), pressed (`transform: scale(0.97)`, 120 ms) and focus-visible states, each stronger than the rest state.
- Destructive actions always ask first (`ConfirmDangerModal` or `ReasonModal`); the confirm button repeats the action name ("Block gym", not "Yes").
- Filters, tabs, search text and the page number live in the URL query, so back, refresh and shared links restore the view.
- Forms warn before leaving with unsaved changes (route change or closing a sheet).
- No gesture-only actions: everything a swipe does also has a visible button.


### 1.6 Visual refresh R1 (D46, 17 October 2026)

The user found the first look too close to a hospital app (white and teal, an ECG heartbeat logo) and asked for a premium fitness look, a new logo, photo backgrounds and motion across the app. R1 changes the look only; screens, data and behaviour are unchanged. Where this section and an older rule in sections 1-7 disagree, this section wins. The code is the source for exact values: `src/app/tokens.css`, `src/app/theme.ts`, `src/components/brand/*`.

**Palette.** Indigo replaces Harbour as the primary; Ember (orange) replaces Pulse pink as the member-effort accent; Turmeric stays for achievements; status colours are unchanged. All text pairs pass WCAG AA (checked: primary on white 7.9:1, white on Ember strong 5.2:1, dark-mode tertiary on raised 4.9:1).

| Token | Light | Dark |
|---|---|---|
| `--pp-primary` / hover / soft | `#4338CA` / `#3730A3` / `#ECEBFC` | `#A5A1FF` / `#BEBBFF` / `#2A2758` |
| `--pp-on-primary` | `#FFFFFF` | `#14123A` |
| `--pp-pulse` (Ember) / strong / soft | `#EA580C` / `#C2410C` / `#FFF0E6` | `#FF8A4C` / `#FF8A4C` / `#3A2014` |
| `--pp-on-pulse` | `#FFFFFF` | `#1F0E05` |
| `--pp-bg` / surface / raised | `#F6F6FB` / `#FFFFFF` / `#FFFFFF` | `#0F0E1D` / `#181730` / `#211F3D` |
| `--pp-border` / strong | `#E3E2EE` / `#C3C1D6` | `#2E2C52` / `#474470` |
| `--pp-text` / secondary / tertiary | `#17162B` / `#545372` / `#63627F` | `#ECECF7` / `#B0AFCB` / `#8E8DAD` |

Short aliases `--primary`, `--accent`, `--bg`, `--surface` and `--text` point at the tokens so the theme can be changed in one place. Light, dark and system modes stay (Account > Theme).

**Gradients and shadows (replaces "no gradients" and "borders, not shadows" in 1.3, 1.5 and 3.3).** Allowed in exactly these places: the logo mark; the brand gradient (`--pp-gradient-brand`, indigo to violet) on the avatar, the active More tile and the non-zero action-strip items; the Ember gradient on the member Log tab; and the photo overlay (`--pp-gradient-hero`). Cards, KPI tiles, list cards and tables use soft shadows (`--pp-shadow-sm`, lifting to `--pp-shadow-md` on hover with a fine pointer); sheets and modals use `--pp-shadow-lg`. Still no blobs, glows or glassmorphism.

**Radius.** `--pp-radius-sm` 8 px (inputs, tags), `--pp-radius-md` 12 px (buttons, cards), `--pp-radius-lg` 20 px (member cards, hero banners); sheets and modals 20-24 px at the top.

**Typography (replaces the 3.2 families).** Poppins for display (headings, KPI numbers, the wordmark; it includes Devanagari) and Inter for body and UI, with Mukta as the Devanagari body face (first in Hindi). One Google Fonts request. Anek is no longer used.

**Logo (replaces 2.1 and 2.2).** Mark: a rounded tile (radius 9 of 32) in the brand gradient with a bold white "P" and an Ember upward chevron for progress. Wordmark: "Pulse" in the text colour and "Port" in primary, Poppins 700. An inverse lockup (white wordmark) is used on photos. No cross, plus sign, heartbeat trace or other medical shape. Files: `public/favicon.svg`, `public/favicon.ico` (48 px), `public/icons/icon-192.png`, `icon-512.png`, `maskable-512.png` (mark in the 80% safe zone) and `apple-touch-icon.png`; manifest `theme_color` `#4338CA`, `background_color` `#F6F6FB`. The decorative motif (`PulseTrace`) is now a momentum line that steps up twice and ends in an Ember dot, used for loading, empty and status states.

**Photos (replaces "nowhere else" in 1.3).** Free-licence gym photos from Unsplash, loaded from the Unsplash image CDN at 640/1080/1600 px with `srcset`, `loading="lazy"`, `decoding="async"` and no referrer, fading in over the brand gradient (which stays if a photo fails or Data Saver is on), always under the dark overlay so white text keeps at least 4.5:1. Used only in: the sign-in pages (a photo band on phone; from md the whole page sits on the photo behind the centred card), the landing hero, and the greeting banner (`HeroBanner`) on the Platform, Owner/Branch and member Home dashboards.

**More sheet (replaces the 56 px row list in 6.2 and 7.1).** A custom bottom sheet (`components/nav/MoreSheet.tsx`): at most 80% of the dynamic viewport (`80dvh`, with an `80vh` fallback), 24 px top corners, a drag handle, a title with a 44 px close button, a search box when there are more than 8 destinations, then the destinations as icon tiles (44 px icon above a two-line label, about 84 px tall) in a 4-column grid (3 columns below 375 px), grouped under small headings (Operations, Members, Reports and insights, Catalogue, Gym setup, Settings), then the Account row. Only the body scrolls (`overflow-y: auto`, `-webkit-overflow-scrolling: touch`, `overscroll-behavior: contain`) and it keeps `env(safe-area-inset-bottom)` padding. The page behind is locked with the iOS-safe `position: fixed` body lock and its scroll offset is restored on close. It closes on a drag down from the handle (more than 96 px or a fast flick), a scrim tap, the close button, Esc, choosing a tile and any route change; the search text resets each time it opens. Focus moves into the sheet, Tab is trapped, and focus returns to More on close. Generic bottom sheets (`Sheet`) are capped at 90% height with a scrolling body and the same handle.

**Motion (amends section 5).** Pages enter with a 260 ms fade and 8 px rise on each path change (not on query-string changes). KPI tiles, list cards, action-strip items and More tiles enter staggered (40 ms apart, at most 8). Buttons press to `scale(0.97)`; KPI and list cards lift 2 px with a stronger shadow on hover (fine pointer only); modals scale and fade in 280 ms; the More sheet slides up in 280 ms and closes in 220 ms while the scrim fades. Only `transform` and `opacity` animate, and `prefers-reduced-motion` ends every animation at once (delays included).

---

## 2. Brand assets

### 2.1 Logo
- **Mark:** a rounded square "port" outline with a single pulse trace passing through it from left to right (flat line → one sharp peak → flat line). Stroke-based, 2 px at 24 px size, 1.5 px at 16 px.
- **Wordmark:** "PulsePort" in Anek, weight 700, width 87.5 (semi-condensed), no space, both P's capital.
- **Lockups:** horizontal (mark + wordmark) for headers; mark only for favicon, PWA icon, bottom-tab active state.
- **Colours:** mark trace in Pulse `#E8445A`, outline and wordmark in Harbour `#0D4A5E` (light) / Chalk `#EEF2F3` (dark).
- **Clear space:** height of the mark's peak on all sides.
- **Do not:** add gradients, outlines, shadows, or animate the logo except the loading state (section 6).

### 2.2 PWA icons
- `icons/icon-192.png`, `icons/icon-512.png`, `icons/maskable-512.png` (mark centred in 80% safe zone, Harbour background, white outline, Pulse trace).
- `theme_color`: `#0D4A5E`; `background_color`: `#F5F7F8`.

### 2.3 Optional gym branding (post-MVP, spec 11.7)
Member header can show the gym's logo (max 32 px tall, external URL) and name instead of the PulsePort wordmark. The rest of the system stays PulsePort. Leave a `GymBrandSlot` in `MemberLayout` header from day one.

---

## 3. Design tokens

### 3.1 Colour palette (core)

| Name | Hex | Role |
|---|---|---|
| **Harbour** | `#0D4A5E` | Primary brand, primary buttons, active nav, links |
| **Harbour 600** | `#13657F` | Hover on primary |
| **Harbour 50** | `#E6F0F3` | Selected rows, active nav background, info surfaces |
| **Pulse** | `#E8445A` | Member effort: activity ring, log button, Buddy accent. Never used for errors |
| **Turmeric** | `#E9A23B` | Streaks, badges, "goal hit" celebration |
| **Chalk** | `#F5F7F8` | App background (light) |
| **Iron** | `#1C2A31` | Primary text (light), base surface (dark) |

**Neutral ramp (cool, slightly blue to sit with Harbour):**

| Token | Light | Dark |
|---|---|---|
| `--pp-bg` | `#F5F7F8` | `#121D22` |
| `--pp-surface` | `#FFFFFF` | `#1A272E` |
| `--pp-surface-raised` | `#FFFFFF` | `#22323A` |
| `--pp-border` | `#DCE3E6` | `#2E4049` |
| `--pp-border-strong` | `#B8C5CB` | `#41565F` |
| `--pp-text` | `#1C2A31` | `#EEF2F3` |
| `--pp-text-secondary` | `#52646C` | `#A9B8BE` |
| `--pp-text-tertiary` | `#5F7077` | `#7D8F96` |
| `--pp-primary` | `#0D4A5E` | `#5FB3CC` |
| `--pp-primary-hover` | `#13657F` | `#7CC4D9` |
| `--pp-primary-soft` | `#E6F0F3` | `#173B47` |
| `--pp-pulse` | `#E8445A` | `#FF6B7E` |
| `--pp-pulse-strong` | `#D63A50` | `#FF6B7E` |
| `--pp-pulse-soft` | `#FDECEE` | `#3D1F26` |
| `--pp-turmeric` | `#E9A23B` | `#F2B85C` |
| `--pp-turmeric-soft` | `#FDF3E2` | `#3A2E19` |

**Semantic / status colours** (used only for status, alerts and validation):

| Token | Light | Dark | Used for |
|---|---|---|---|
| `--pp-success` | `#18784F` | `#4CC28F` | ACTIVE, approved, saved |
| `--pp-warning` | `#9A5B00` | `#E6A23C` | GRACE, expiring soon, PENDING |
| `--pp-danger` | `#C2362F` | `#F0716A` | BLOCKED, rejected, destructive actions, form errors |
| `--pp-info` | `#2F6FB0` | `#6EA8E0` | ON_HOLD, informational banners |
| `--pp-muted` | `#5F7077` | `#7D8F96` | INACTIVE, EXPIRED, CANCELLED, DELETED |

Each semantic colour has a `-soft` background at ~10% (light) / ~18% (dark) for tags and banners.

**Chart series (Recharts):** Steps `--pp-pulse`, Sleep `#5B6CD9` (indigo, light) / `#8C99F0` (dark), Water `#2A9BB8`, Calories `--pp-turmeric`, Weight `--pp-primary`. Goal lines are dashed `--pp-border-strong`.

**Contrast rule:** all text on its background ≥ 4.5:1; large numbers (≥ 24 px) ≥ 3:1; icons and other graphics ≥ 3:1. Pulse `#E8445A` on white is 3.9:1, so it is **never used for small text**; use it for rings, accents and icons. A Pulse fill that carries text (Log today, Save log, Join) uses `--pp-pulse-strong` `#D63A50` (white text 4.6:1) in light mode; dark mode keeps `#FF6B7E` with dark text. Checked in F5 with axe-core on every role's main screens in both modes (`frontend/e2e/accessibility.spec.ts`); status tags (`--pp-success`, `--pp-warning` on their `-soft`) and tertiary text were darkened then to pass.

### 3.2 Typography

Both families are on Google Fonts and include Devanagari, so English and Hindi share metrics.

| Role | Family | Notes |
|---|---|---|
| Display + numbers | **Anek Latin** / **Anek Devanagari** (variable, `wdth` 75 to 125) | Big stats use `wdth 87.5`, weight 600 to 700, `font-variant-numeric: tabular-nums` |
| Body + UI | **Mukta** (Latin + Devanagari), weights 400 / 500 / 600 / 700 | All forms, tables, chat |

```css
@import url('https://fonts.googleapis.com/css2?family=Anek+Devanagari:wdth,wght@75..100,500..700&family=Anek+Latin:wdth,wght@75..100,500..700&family=Mukta:wght@400;500;600;700&display=swap');

--pp-font-display: 'Anek Latin', 'Anek Devanagari', 'Mukta', system-ui, sans-serif;
--pp-font-body: 'Mukta', 'Noto Sans Devanagari', system-ui, -apple-system, 'Segoe UI', sans-serif;
```

When `i18n.language === 'hi'`, set `<html lang="hi">` and swap the order so the Devanagari face comes first.

**Type scale** (ratio ~1.25, base 16 px member / 14 px admin tables):

| Token | Size / line-height | Family / weight | Use |
|---|---|---|---|
| `stat-xl` | 48 / 52 | Display 700, wdth 87.5 | Today Pulse centre number |
| `stat-lg` | 32 / 36 | Display 700, wdth 87.5 | KPI numbers, ring values |
| `h1` | 28 / 34 | Display 600 | Page titles (member), landing hero |
| `h2` | 22 / 28 | Display 600 | Page titles (admin), section titles |
| `h3` | 18 / 24 | Body 600 | Card titles |
| `body-lg` | 17 / 26 | Body 400 | Buddy chat bubbles, member body |
| `body` | 15 / 22 | Body 400 | Default text |
| `body-sm` | 14 / 20 | Body 400 | Tables, secondary text |
| `caption` | 12 / 16 | Body 500 | Helper text, timestamps, axis labels |

Rules: sentence case everywhere (buttons, labels, headings, tags). **No all-caps labels**, including status tags (`Grace`, not `GRACE`). Line length ≤ 72 characters for prose. Hindi: add +2 px line-height to body tokens.

### 3.3 Spacing, radius, elevation

- **Spacing scale (4 px base):** 4, 8, 12, 16, 20, 24, 32, 40, 48, 64. No other values (no 13 px, no 18 px). Page padding: 16 px phone, 24 px tablet, 32 px desktop.
- **Vertical rhythm:** 8 px between a label and its field, 16 px between fields, 24 px between sections of a form or page, 32 px between page header and content on desktop (16 px on phone). List cards: 12 px inner padding, 8 px gap between cards.
- **Touch targets (all roles):** every tappable element is at least 44 × 44 px on touch devices (`pointer: coarse`), including icon buttons, tags that act as filters, table row actions and pagination. With a fine pointer, dense admin tables may use 36 px controls. Adjacent targets keep at least 8 px between hit areas.
- **Control heights:** 44 px inputs and buttons on phone (AntD `controlHeight` overridden to 44 under `pointer: coarse`), 40 px on desktop, 48 px for the one primary action in a sticky action bar.
- **Radius hierarchy** (deliberately not one radius for everything):
  - `--pp-radius-sm: 6px` inputs, tags, table chips
  - `--pp-radius-md: 10px` buttons, admin cards, modals
  - `--pp-radius-lg: 18px` member cards, bottom sheets
  - `--pp-radius-pill: 999px` log quick-buttons, water counter, segmented filters
- **Elevation:** admin surfaces use borders, not shadows. Member area uses one shadow only, for floating elements (bottom tab bar, bottom sheet, FAB): `0 -1px 0 var(--pp-border), 0 8px 24px rgba(13, 74, 94, 0.10)` (light); dark uses border only.

### 3.4 Breakpoints

| Name | Min width | Behaviour |
|---|---|---|
| `xs` | 0 | **Design baseline for every role: 360 px.** Admin: compact top bar + bottom navigation, lists as cards, filters in a bottom sheet, drawers open as full-screen sheets, sticky primary action |
| `sm` | 576 | Admin: KPI grid 2-up stays; sheets become 90% height bottom sheets with rounded top corners |
| `md` | 768 | Member content max-width 520 px, centred. Admin: bottom navigation is replaced by a 72 px navigation rail (icon + short label); lists may show as a 2-column card grid; drawers open from the right at 480 px |
| `lg` | 992 | Admin: full sidebar (232 px, collapsible to the rail); lists become tables; filters move inline into the `FilterBar` |
| `xl` | 1200 | Admin dashboards go 4-up KPI row; detail pages may show a right-hand summary column |
| `xxl` | 1600 | Admin content max-width 1440 px |

Design and test widths: 360, 390, 768, 1024, 1440 px. Nothing may scroll horizontally at 360 px except an explicit horizontal strip (`ActionStrip`, segmented filters) that shows a partial next item as a scroll hint.

(These match Ant Design's breakpoints so `Grid.useBreakpoint()` works directly.)

### 3.5 Iconography
- Ant Design Icons (outlined) for admin. Member bottom tabs use the same outlined set at 24 px with 2 px visual weight; active tab switches to filled + Harbour.
- Domain icons needed (custom, same stroke style): steps (footprint), sleep (crescent), water (glass), workout (dumbbell), weight (scale), streak (flame), Buddy (speech bubble with pulse trace).

### 3.6 Ant Design theme (paste into `src/app/theme.ts`)

```ts
import type { ThemeConfig } from 'antd';
import { theme } from 'antd';

const shared: ThemeConfig['token'] = {
  fontFamily: "'Mukta', 'Noto Sans Devanagari', system-ui, -apple-system, 'Segoe UI', sans-serif",
  fontSize: 15,
  borderRadius: 10,
  borderRadiusSM: 6,
  borderRadiusLG: 18,
  controlHeight: 40,
  controlHeightLG: 48,
  wireframe: false,
  motionDurationMid: '0.18s',
};

export const lightTheme: ThemeConfig = {
  algorithm: theme.defaultAlgorithm,
  token: {
    ...shared,
    colorPrimary: '#0D4A5E',
    colorLink: '#0D4A5E',
    colorSuccess: '#18784F',
    colorWarning: '#9A5B00',
    colorError: '#C2362F',
    colorInfo: '#2F6FB0',
    colorBgLayout: '#F5F7F8',
    colorBgContainer: '#FFFFFF',
    colorBorder: '#DCE3E6',
    colorBorderSecondary: '#E8EDEF',
    colorText: '#1C2A31',
    colorTextSecondary: '#52646C',
    colorTextTertiary: '#5F7077',
  },
  components: {
    Layout: { siderBg: '#FFFFFF', headerBg: '#FFFFFF', bodyBg: '#F5F7F8' },
    Menu: { itemSelectedBg: '#E6F0F3', itemSelectedColor: '#0D4A5E', itemBorderRadius: 8 },
    Table: { headerBg: '#F5F7F8', headerColor: '#52646C', rowHoverBg: '#F0F5F7', cellPaddingBlock: 12 },
    Card: { paddingLG: 20 },
    Button: { primaryShadow: 'none', fontWeight: 600 },
    Tag: { defaultBg: '#F5F7F8' },
  },
};

export const darkTheme: ThemeConfig = {
  algorithm: theme.darkAlgorithm,
  token: {
    ...shared,
    colorPrimary: '#5FB3CC',
    colorLink: '#5FB3CC',
    colorLinkHover: '#7CC4D9',   // the dark algorithm would derive #365C67 (2.1:1)
    colorLinkActive: '#7CC4D9',
    colorSuccess: '#4CC28F',
    colorWarning: '#E6A23C',
    colorError: '#F0716A',
    colorErrorText: '#F0716A',
    colorErrorTextHover: '#F48A84',
    colorErrorTextActive: '#F48A84',
    colorInfo: '#6EA8E0',
    colorBgLayout: '#121D22',
    colorBgContainer: '#1A272E',
    colorBgElevated: '#22323A',
    colorBorder: '#2E4049',
    colorBorderSecondary: '#26363E',
    colorText: '#EEF2F3',
    colorTextSecondary: '#A9B8BE',
    colorTextTertiary: '#7D8F96',
  },
  components: {
    Layout: { siderBg: '#1A272E', headerBg: '#1A272E', bodyBg: '#121D22' },
    Menu: { itemSelectedBg: '#173B47', itemSelectedColor: '#7CC4D9', itemBorderRadius: 8 },
    Table: { headerBg: '#1E2C33', headerColor: '#A9B8BE', rowHoverBg: '#1F2F37', cellPaddingBlock: 12 },
    Button: { primaryShadow: 'none', fontWeight: 600, primaryColor: '#0B2530', colorError: '#F0716A', colorErrorHover: '#F48A84', colorErrorActive: '#F0716A' }, // danger buttons would otherwise be #CF635D
  },
};
```

Theme selection: `system` (default, follows `prefers-color-scheme`) / `light` / `dark`, kept in a Zustand UI store and mirrored to `<html data-theme>`. UI preferences (theme, collapsed sidebar) may be persisted in localStorage; the access token never is (spec 11.5).

### 3.7 CSS variables (paste into `src/app/tokens.css`)

```css
:root {
  --pp-bg:#F5F7F8; --pp-surface:#FFFFFF; --pp-surface-raised:#FFFFFF;
  --pp-border:#DCE3E6; --pp-border-strong:#B8C5CB;
  --pp-text:#1C2A31; --pp-text-secondary:#52646C; --pp-text-tertiary:#5F7077;
  --pp-primary:#0D4A5E; --pp-primary-hover:#13657F; --pp-primary-soft:#E6F0F3;
  --pp-pulse:#E8445A; --pp-pulse-strong:#D63A50; --pp-pulse-soft:#FDECEE;
  --pp-turmeric:#E9A23B; --pp-turmeric-soft:#FDF3E2;
  --pp-success:#18784F; --pp-warning:#9A5B00; --pp-danger:#C2362F; --pp-info:#2F6FB0; --pp-muted:#5F7077;
  --pp-sleep:#5B6CD9; --pp-water:#2A9BB8;
  --pp-radius-sm:6px; --pp-radius-md:10px; --pp-radius-lg:18px; --pp-radius-pill:999px;
  --pp-font-display:'Anek Latin','Anek Devanagari','Mukta',system-ui,sans-serif;
  --pp-font-body:'Mukta','Noto Sans Devanagari',system-ui,-apple-system,'Segoe UI',sans-serif;
  --pp-tabbar-h:64px; --pp-topbar-h:56px; --pp-rail-w:72px; --pp-sider-w:232px; --pp-actionbar-h:72px;
  --pp-touch:44px;
  /* motion (section 5) */
  --pp-ease-out:cubic-bezier(0.23,1,0.32,1);
  --pp-ease-in-out:cubic-bezier(0.77,0,0.175,1);
  --pp-ease-drawer:cubic-bezier(0.32,0.72,0,1);
  --pp-dur-press:120ms; --pp-dur-fast:160ms; --pp-dur-base:200ms; --pp-dur-sheet:280ms;
  /* layers: never use other z-index values */
  --pp-z-sticky:100; --pp-z-nav:200; --pp-z-sheet:300; --pp-z-modal:400; --pp-z-toast:500;
}
:root[data-theme="dark"] {
  --pp-bg:#121D22; --pp-surface:#1A272E; --pp-surface-raised:#22323A;
  --pp-border:#2E4049; --pp-border-strong:#41565F;
  --pp-text:#EEF2F3; --pp-text-secondary:#A9B8BE; --pp-text-tertiary:#7D8F96;
  --pp-primary:#5FB3CC; --pp-primary-hover:#7CC4D9; --pp-primary-soft:#173B47;
  --pp-pulse:#FF6B7E; --pp-pulse-strong:#FF6B7E; --pp-pulse-soft:#3D1F26;
  --pp-turmeric:#F2B85C; --pp-turmeric-soft:#3A2E19;
  --pp-success:#4CC28F; --pp-warning:#E6A23C; --pp-danger:#F0716A; --pp-info:#6EA8E0; --pp-muted:#7D8F96;
  --pp-sleep:#8C99F0; --pp-water:#5CC0DA;
}
.pp-stat { font-family:var(--pp-font-display); font-variation-settings:'wdth' 87.5; font-weight:700; font-variant-numeric:tabular-nums; }
:lang(hi) body { line-height:1.6; }
html { color-scheme: light; -webkit-tap-highlight-color: transparent; }
:root[data-theme="dark"] { color-scheme: dark; }
button, a, [role="button"] { touch-action: manipulation; }
:focus-visible { outline:2px solid var(--pp-primary); outline-offset:2px; }
.pp-sheet, .ant-drawer-body, .ant-modal-wrap { overscroll-behavior: contain; }
/* Reduced motion: remove movement, keep short opacity/colour fades that help comprehension (section 5) */
@media (prefers-reduced-motion: reduce) {
  *,*::before,*::after { animation-duration:.01ms!important; animation-iteration-count:1!important; scroll-behavior:auto!important; }
  .pp-motion-move { transform:none!important; transition-property:opacity!important; transition-duration:120ms!important; }
}
```

---

## 4. Voice and copy

### 4.1 Interface voice (all roles)
- Plain verbs, sentence case, active voice. A button says exactly what happens: **Approve member**, **Record renewal**, **Save log**. Never "Submit" or "OK".
- An action keeps its name through the flow: button "Block gym" → confirm modal "Block Iron Temple Fitness?" → toast "Gym blocked".
- Errors say what happened and what to do. They don't apologise and are never vague.
  - Good: "This email is already registered. Log in or use a different email."
  - Bad: "Oops! Something went wrong."
- Empty states invite an action: "No pending approvals. New registrations from your branch QR will appear here." + `Download QR poster`.
- Numbers with units, always: "6,240 steps", "7 h 20 m", "12 days left". Indian digit grouping via `Intl.NumberFormat('en-IN')` (1,00,000).
- Dates: "Fri, 9 Oct" in UI; `DD MMM YYYY` in tables; relative ("2 days ago") only for activity feeds.

### 4.2 Buddy voice (member area only)
- Friend, not trainer. Short (max 3 sentences), warm, at most one emoji.
- Default language Hinglish (Latin script). Hindi option uses Devanagari. English option is casual English.
- Buddy copy is **only** shown in Buddy bubbles, the Home Buddy card and log reactions. The rest of the interface uses the neutral interface voice in the UI language (en/hi).

| Moment | Hinglish | English |
|---|---|---|
| Morning (good yesterday) | "Kal 9,200 steps! Aaj bhi waisa hi karte hain 💪" | "9,200 steps yesterday! Let's match it today 💪" |
| Log saved | "Done! Streak ab 5 din ka hai 🔥" | "Saved. That's a 5-day streak 🔥" |
| Comeback | "Wapas aa gaye! Aaj sirf 20 minute, bas itna." | "You're back! Just 20 minutes today, that's all." |
| Limit reached | "Aaj ke liye thak gaya yaar 😅 Quick log se save kar lo, kal milte hain!" | "I'm done for today 😅 Use quick log, see you tomorrow!" |
| AI failure | "Abhi soch nahi paa raha. Quick log se save kar lo?" | "Can't think right now. Want to use quick log instead?" |

### 4.3 Terminology (use exactly these words in UI)

| Say | Don't say |
|---|---|
| Member code | User ID, user_code |
| Membership (gym → member) | Subscription |
| Subscription (PulsePort → gym) | Membership, license |
| Branch | Location, centre |
| Pending approval | PENDING |
| Estimated calories | Calories burned (alone) |
| Log | Entry, record (in member area) |
| Pulse Buddy / your buddy name | AI, chatbot, assistant |

### 4.4 Status display names (en / hi)

| Code | English | Hindi | Colour token |
|---|---|---|---|
| PENDING | Pending approval | स्वीकृति बाकी | warning |
| ACTIVE | Active | सक्रिय | success |
| GRACE | Grace period | ग्रेस अवधि | warning |
| ON_HOLD | On hold | होल्ड पर | info |
| BLOCKED | Blocked | ब्लॉक | danger |
| DELETION_SCHEDULED | Deletion scheduled | हटाना निर्धारित | danger (outlined) |
| DELETED | Deleted | हटाया गया | muted |
| REJECTED | Rejected | अस्वीकृत | danger |
| INACTIVE | Inactive | निष्क्रिय | muted |
| EXPIRED | Expired | समाप्त | muted |
| CANCELLED | Cancelled | रद्द | muted |

---

## 5. Motion

Restraint: one orchestrated moment per surface, everything else answers a user action. Before adding any motion, answer "how often will the user see this?" and "what does it explain?". Motion seen tens of times a day (list navigation, tab switches, filter changes) is instant or nearly so; motion that is rare (goal hit, first load of the day) may delight.

**Tokens** (CSS variables in 3.7; AntD `motionDurationMid` stays 0.18 s):

| Token | Value | Use |
|---|---|---|
| `--pp-dur-press` | 120 ms | Pressed state (`scale(0.97)`) on buttons, cards, list rows, tabs |
| `--pp-dur-fast` | 160 ms | Tooltips, dropdowns, popovers, toggles, colour/background changes |
| `--pp-dur-base` | 200 ms | Modals, toasts, inline expand/collapse |
| `--pp-dur-sheet` | 280 ms | Bottom sheets, side drawers, navigation drawer |
| `--pp-ease-out` | `cubic-bezier(0.23, 1, 0.32, 1)` | Everything that enters or responds to a press |
| `--pp-ease-in-out` | `cubic-bezier(0.77, 0, 0.175, 1)` | Elements moving on screen (ring fill, segment indicator) |
| `--pp-ease-drawer` | `cubic-bezier(0.32, 0.72, 0, 1)` | Bottom sheets and drawers |

**Rules (each is testable):**
1. UI motion stays at or below 300 ms. The only longer motions are the Today Pulse first fill (700 ms) and the loading pulse trace loop.
2. Never `ease-in` for UI; never `transition: all`. List the properties (`transform`, `opacity`, `background-color`, `color`, `border-color`).
3. Animate only `transform` and `opacity` for movement. Never animate `width`, `height`, `top`, `left`, `margin` or `padding`.
4. Exits are faster than entries: a sheet opens in 280 ms and closes in 200 ms; a toast enters in 200 ms and leaves in 160 ms.
5. Nothing appears from `scale(0)`. Entering popovers start at `scale(0.96)` + `opacity: 0` and scale from their trigger (`transform-origin` at the trigger); modals stay centred.
6. Keyboard-initiated actions (Enter to submit, Esc to close, arrow keys in lists) are not animated beyond the default focus ring.
7. Interruptible: sheets, toggles and toasts use CSS transitions (not keyframes) so a second tap reverses smoothly. A bottom sheet can be dismissed by dragging down (velocity above 0.11 px/ms closes it regardless of distance) and always also by its close button, the scrim and Esc.
8. Hover motion only under `@media (hover: hover) and (pointer: fine)`. Cards may lift 2 px on hover and pages enter with a 260 ms fade and rise (R1, 1.6); no scroll-triggered entrances, no parallax.
9. Stagger only where a list arrives at once and only on first load: 40 ms between items, maximum 6 items staggered, never blocking interaction.
10. Reduced motion (`prefers-reduced-motion: reduce`): all movement (ring fill, slide-in, scale, trace loop) is removed; short opacity and colour fades (≤ 120 ms) stay because they explain state changes. The Today Pulse ring renders at its final value; the loading trace becomes a static trace with the text "Loading…".

| Where | Motion | Duration / easing |
|---|---|---|
| Member Home, first load of the day | Today Pulse ring fills from 0 to value, number counts up | 700 ms, `--pp-ease-in-out`. Only once per day (session flag) |
| Goal hit | Ring segment flashes Turmeric, a small bottom sheet confirms the goal | 400 ms, `--pp-ease-out` |
| Log saved | Button label changes to a check, toast slides up from above the tab bar | 160 ms / 200 ms, `--pp-ease-out` |
| Water counter tap | Glass fills one step | 150 ms, `--pp-ease-out` |
| Button, card, list row, bottom-nav item pressed | `scale(0.97)` | 120 ms, `--pp-ease-out` |
| Bottom sheet / drawer | Slides from its edge (`translateY(100%)` / `translateX(100%)`) with a scrim fading to 45% | open 280 ms, close 200 ms, `--pp-ease-drawer` |
| Bottom navigation active indicator | Indicator pill moves to the new item | 200 ms, `--pp-ease-in-out` |
| Loading / WakingUp | Pulse trace draws left to right repeatedly | 1.2 s loop, linear; static under reduced motion |
| Page enter (R1) | The shell main area fades in and rises 8 px on each path change | 260 ms, `--pp-ease-out` |

The Buddy typing indicator and badge celebrations belong to Phase 5 (section 14).

---

## 6. Layouts

Five shells. Every route in section 8 names its shell. All shells are designed at 360 px first.

| Shell | Used by | Phone (< md) | Tablet (md) | Desktop (≥ lg) |
|---|---|---|---|---|
| `PublicLayout` | Unauthenticated pages, status pages, forced password change | Edge-to-edge form, sticky primary button | Centred card 480 px | Centred card 480 px; landing full width |
| `PlatformShell` | `PLATFORM_ADMIN` | Top bar + bottom nav (4 + More) | Navigation rail | Sidebar |
| `OwnerShell` | `GYM_OWNER` | Top bar with branch scope chip + bottom nav (4 + More) | Navigation rail | Sidebar + branch selector in header |
| `BranchShell` | `BRANCH_ADMIN` | Top bar with branch name + bottom nav (4 + More) | Navigation rail | Sidebar |
| `MemberLayout` | `MEMBER` | Top bar + bottom tabs (5) | Same, content max 520 px centred | Same, content max 520 px centred |

The three admin shells share one `AdminLayout` implementation (6.2) configured per role (6.4). The role comes from `GET /auth/me`; a user who opens another role's area gets the in-shell `ErrorResult` 403 with a link to their own home (the backend would answer `FORBIDDEN` anyway).

### 6.1 PublicLayout

- **Phone (360 px):** 56 px top bar with the logo mark and wordmark left and the language switch (EN / हिं, 44 px tall) right. Content edge-to-edge on Chalk with 16 px padding; the form surface has no card border. The primary action sits in a sticky bottom bar (`StickyActionBar`, safe-area aware) once the form is taller than the viewport, so the button is never hidden behind the keyboard: the bar rides above the on-screen keyboard (`visualViewport`), and a focused input scrolls into view with 16 px clearance.
- **Tablet and desktop:** centred column, max-width 480 px, white surface with `radius-lg` and a 1 px border; the button returns inline at the end of the form. The landing page (`/`) is full width.
- Status pages (`/pending`, `/rejected`, `/inactive`, `/unavailable`) use the same shell with one illustration (the pulse trace, flat or paused), a heading, one paragraph and at most two actions.
- Uses `min-height: 100dvh`, never `100vh`.

### 6.2 AdminLayout (anatomy shared by the Platform, Owner and Branch shells)

**Phone, 360 px (design this first):**

```
┌──────────────────────────────┐
│ [logo] Page title   🔔3 (RS) │ ← AppTopBar 56px; back arrow replaces logo on detail pages
│ [Branch: All branches ▾]     │ ← Owner only: scope chip row (40px), hidden on detail pages
├──────────────────────────────┤
│ [Grace banner if GRACE]      │ ← StatusBanner, not dismissible, scrolls with content
│ Search…            [Filter 2]│ ← search + Filter button (opens FilterSheet) with active count
│ ┌──────────────────────────┐ │
│ │ Rahul Sharma       Active │ │ ← ListCard: title + StatusTag
│ │ GYM0007-M0042 · Monthly   │ │   meta line (max one middle dot)
│ │ Ends 14 Oct, 3 days left  │ │   key value
│ └──────────────────────────┘ │
│ ...                          │
├──────────────────────────────┤
│ [ Primary action (48px)    ] │ ← StickyActionBar, only when the page has one primary action
├──────────────────────────────┤
│  ⌂      ✓4     👥    ↻7   ≡  │ ← BottomNav 64px + safe area: 4 destinations + More
│ Home Approvals Members Renewals More│
└──────────────────────────────┘
```

- **AppTopBar (56 px):** logo mark (top-level pages) or back arrow (detail pages, 44 px target) left; page title (h3, one line, truncates); notification bell with unread badge (`NotificationBell`) and avatar button right. The avatar opens the **Account sheet**: name, role, gym and branch, language (EN / हिं), theme (System / Light / Dark), Change password, Log out.
- **BottomNav (64 px + `env(safe-area-inset-bottom)`):** exactly four role destinations plus **More**. Icon 24 px above a 12 px label (labels always visible, no icon-only navigation). Count badges (approvals, renewals) use warning-soft with warning text, never red. Active item: filled icon, Harbour text, indicator pill. **More** opens the `MoreSheet`: a grouped tile grid in a bottom sheet (section 1.6), followed by the Account row.
- **Lists:** server lists render as `ListCard` stacks (one card = one record, the whole card is tappable, minimum 44 px tall, chevron right). A **Load more** button at the end (not infinite scroll), so the page number stays in the URL.
- **Filters:** a search field (always visible) plus a **Filter** button that opens `FilterSheet` (bottom sheet with the filter controls, **Apply** and **Clear** in its sticky footer). Active filters show as removable chips under the search field.
- **Create / edit forms:** full-screen sheets on phone (route-backed, so Back closes them) with Close (×) and the title in the sheet header and the primary action in a sticky footer.
- **Detail pages:** header block (name, code, status), then sections as stacked groups; tabs become a horizontally scrollable segmented control pinned under the top bar. Destructive actions sit in a **Danger zone** group at the bottom, never in the top bar.
- **Row actions:** a More (⋯) icon button (44 px) on each card opens an action sheet; destructive items come last, in danger text.
- **Downloads** (QR PNG, poster PDF, import template, error file): a full-width secondary button naming the file type ("Download poster (PDF)"); on phone the file goes to the browser download or share flow. The request uses `responseType: 'blob'`; an error response is parsed as the JSON envelope.
- **KPIs:** 2-column grid of `StatCard`s; charts full width, 200 px tall, with a text summary under them.

**Tablet (md, 768-991 px):** the bottom nav is replaced by a 72 px **navigation rail** on the left (icon + short label, same items; More is the rail's last item and opens a menu). Lists may become a 2-column card grid. Create/edit sheets open as right drawers 480 px wide. Filters stay in the sheet.

**Desktop (≥ lg, 992 px):**

```
┌───────────────────────────────────────────────────────────────────────┐
│ [≡] PulsePort   Iron Temple Fitness / Branch: All branches ▾   🔔 3 (RS)│  ← header 56px
├──────────────┬────────────────────────────────────────────────────────┤
│ Dashboard    │ [Grace banner, only when X-Gym-Status: GRACE]           │
│ Approvals  4 │  Page title                         [Secondary] [Primary]│
│ Members      │  ─────────────────────────────────────────────────────  │
│ Renewals   7 │  FilterBar (search, selects, segmented) inline           │
│ Import       │                                                         │
│ ──────────── │  Content (table / cards / form)                          │
│ Branches     │                                                         │
│ ...          │                                                         │
└──────────────┴────────────────────────────────────────────────────────┘
  sider 232px (collapses to the 72px rail)
```

- **Header:** logo, context (gym name; Owner: branch selector "All branches / {branch}"), notification bell, avatar menu (same items as the Account sheet).
- **Sider:** role menu (6.4). Count badges as on phone.
- **Page header:** title (h2) left, actions right. Max two visible buttons; extra actions in a `More` dropdown. Destructive actions never sit in the header; they go in the detail page's Danger zone.
- **Lists:** `DataTable` with server pagination; the phone card's fields plus secondary columns.
- **Create / edit:** right drawer 480 px (forms) or modal (short confirmations).

### 6.3 MemberLayout

```
┌──────────────────────────────┐
│ (logo/gym)        🔔  (avatar)│ ← 56px, transparent over Chalk
├──────────────────────────────┤
│                              │
│       content (16px pad)     │
│                              │
│                              │
├──────────────────────────────┤
│  ⌂     ＋     💬     📈    👤  │ ← 64px + safe-area, floating shadow
│ Home  Log  Buddy Progress Me │
└──────────────────────────────┘
```

- Five tabs: **Home, Log, Buddy, Progress, Profile**. The Log tab icon sits in a 44 px Pulse circle (the one filled colour in the bar) because logging is the primary job. **Buddy** shows a "coming soon" screen until F6 builds the chat (the backend exists since M5.3, 13.2.17); it keeps its place so the tab bar does not change later.
- Content max-width 520 px centred on ≥ md, so it stays app-like on desktop; the tab bar stays at the bottom of the 520 px column.
- Respect `env(safe-area-inset-bottom)` for the installed PWA on iPhone.
- The membership alert appears at the top of Home only, not on every tab. Members never see the gym `GRACE` banner.
- The avatar opens Profile; the bell opens Notifications.

### 6.4 Role shells: navigation, home and what each role must never see

Each admin role gets its own navigation and its own home. Shared screens (approvals, members, renewals, import) are the same components mounted under each role's route prefix; the role changes scope, columns and filters, not the design.

**Platform Admin (`PlatformShell`, `/platform/*`)**

| | |
|---|---|
| Home | `/platform` Dashboard |
| Bottom nav (phone) | Home, Requests (badge `pendingRequests`), Gyms, Renewals (badge `renewalsDueIn15Days`), More |
| More sheet | Subscription plans, Workout types, Audit log, Settings (with registration QR), Account |
| Sider (desktop) | Dashboard, Gym requests, Gyms, Renewals due, Subscription plans, Workout types, Audit log, Settings |
| Header context | "PulsePort admin" (no gym, no branch selector) |
| Must never see | Member personal or health data (no endpoint exposes it to this role), owner or branch screens, the GRACE banner (Platform Admins are never subject to gym checks) |

**Gym Owner (`OwnerShell`, `/owner/*`)**

| | |
|---|---|
| Home | `/owner` Dashboard (whole gym with branch rows) |
| Bottom nav (phone) | Home, Approvals (badge `pendingApprovals`), Members, Renewals (badge `renewalsDueThisWeek`), More |
| More sheet | Bulk import, Branches, Branch admins, Membership plans, Gym profile, My subscription, Account |
| Sider (desktop) | Dashboard, Approvals, Members, Renewals, Bulk import, divider, Branches, Branch admins, Membership plans, divider, Gym profile, My subscription |
| Header context | Gym name + branch scope selector ("All branches" or one branch). The scope is a URL query (`?branchId=`) applied to dashboard, approvals, members, renewals and import; it is a filter, not a security boundary |
| Must never see | Platform areas, other gyms, a member's per-day sleep (D14: average only), PulsePort payment notes (not returned), a Branch Admin's temporary password (never returned) |

**Branch Admin (`BranchShell`, `/branch/*`)**

| | |
|---|---|
| Home | `/branch` Dashboard (own branch only) |
| Bottom nav (phone) | Home, Approvals (badge), Members, Renewals (badge), More |
| More sheet | Bulk import, QR poster, Account |
| Sider (desktop) | Dashboard, Approvals, Members, Renewals, Bulk import, QR poster |
| Header context | Gym and own branch name (branch name from `GET /manage/dashboard` → `branchName`); no branch selector, no branch column or filter anywhere |
| Must never see | Other branches, owner-only screens (branches, branch admins, membership plan management, gym profile, PulsePort subscription, revenue), member sleep detail (D14), any branch selector |

**Member (`MemberLayout`, `/app/*`)**

| | |
|---|---|
| Home | `/app` Home |
| Tabs | Home, Log, Buddy (coming soon), Progress, Profile |
| Must never see | Any other member's data, any admin shell, the GRACE banner, plan limits, the gym's subscription state |

**GRACE banner copy per role** (`X-Gym-Status: GRACE`, non-dismissible `StatusBanner`, warning tone):
- Owner: "Your PulsePort subscription has ended. Service continues until {graceEndDate}. Contact PulsePort to renew." (`graceEndDate` from `GET /owner/subscription` → `current`; without it: "Your PulsePort subscription has ended. Contact PulsePort to renew before service pauses.")
- Branch Admin: "This gym's PulsePort subscription needs renewal. Please tell the gym owner." (no dates: the Branch Admin has no subscription endpoint)
- Member and Platform Admin: no banner.

### 6.5 Mobile patterns (rules for every admin and member screen)

| Pattern | Rule |
|---|---|
| Table → card list | Below lg every `DataTable` renders its `mobileRender`: title (name), `StatusTag` top right, one meta line (code plus one secondary value), one key value line (the number the user acts on: days left, end date, count). Max 4 lines per card |
| Filters → bottom sheet | Below lg filters live in `FilterSheet`; search stays visible; active filters show as chips; **Apply** is sticky in the sheet footer |
| Sticky primary action | A page with one primary action shows it in `StickyActionBar` above the bottom nav (48 px button, full width, 16 px side padding). Pages with several equal actions show none sticky |
| Drawers → full-screen sheets | Below md every drawer and multi-field modal opens full screen with a header (Close, title) and a sticky footer action; Back closes it |
| Confirmations | Short confirms (`ConfirmDangerModal`, `ReasonModal`) open as bottom sheets on phone, centred modals on desktop |
| Tabs | Segmented control, horizontally scrollable, sticky under the top bar; tab state in the URL (`?tab=`) |
| Numbers | KPI grid 2-up on phone, 4-up on xl; `stat-lg` numbers with labels under them |
| Charts | Full width, 200 px tall on phone, legend below the chart, tooltip on tap; a text summary row always present |
| Long text | Names truncate in cards (1 line) and wrap in detail headers (max 2 lines); Devanagari gym and branch names may wrap |
| Phone numbers | Rendered as `tel:` links in member, approval and renewal cards (tap to call from the front desk) |
| Keyboard | Correct `type` and `inputMode` (`tel` + `numeric` for phones, `email`, `decimal` for amounts and weight, `numeric` for steps and OTP with `autocomplete="one-time-code"`); `autocomplete` on login, registration and password fields; spellcheck off for emails, codes and phones; paste never blocked |
| Safe areas | Bottom nav, sticky bars and sheets add `env(safe-area-inset-bottom)` |
| Offline | Thin top bar "You're offline. Changes will need a connection to save." Save buttons disabled |

---

## 7. Component library

Build these in `src/components/` (shared) and `src/features/*/components/` (feature-specific). All are themed via tokens; none hard-code colours.

### 7.1 Shared (all roles)

| Component | Purpose | Key props | States / notes |
|---|---|---|---|
| `StatusTag` | Renders any status code with display name and colour from 4.4 | `status`, `kind: 'gym'\|'user'\|'membership'\|'branch'\|'subscription'` | Sentence-case label, `radius-sm`, soft bg + strong text, 6 px dot before label |
| `StatCard` | KPI number with label and optional trend / link | `label`, `value`, `unit?`, `delta?`, `to?`, `tone?: 'neutral'\|'attention'` | `attention` tone gets a 3 px left border in warning. Loading → skeleton number |
| `PageHeader` | Title, breadcrumb, actions | `title`, `subtitle?`, `actions?`, `back?` | Actions collapse to `More` on xs |
| `ActionStrip` | Admin dashboard "needs action" row (the bold element on admin screens) | `items: {label, count, to}[]` | Horizontal scroll on phone; zero-count items render muted |
| `FilterBar` | Search + filters for list pages | `search`, `filters[]`, `onChange` | Debounced search (300 ms), filters sync to URL query. Below lg: search + Filter button opening `FilterSheet` |
| `DataTable` | Wrapper on AntD `Table` with server pagination, empty state, phone card fallback | `columns`, `query`, `mobileRender` | Page size 20 default, max 100. Below lg renders `ListCard`s with **Load more**. Numeric columns right-aligned, tabular numerals |
| `EmptyState` | Pulse-trace line illustration + message + action | `title`, `description`, `action?` | Copy invites action (4.1) |
| `ConfirmDangerModal` | Destructive confirm | `title`, `consequences[]`, `confirmText`, `requireTyping?: string`, `reasonRequired?` | Danger button disabled until typed name matches exactly (gym delete) or reason ≥ 5 chars |
| `ReasonModal` | Reject / hold / block / transfer reason input | `title`, `actionLabel`, `minLength` | Textarea, char counter |
| `StatusBanner` | Full-width top banner | `tone`, `message`, `action?`, `dismissible?` | Grace banner is **not** dismissible |
| `WakingUpScreen` | Cold-start screen | — | Logo + animated pulse trace + "Waking up the server, just a few seconds…" + retry countdown. Appears only if `/health` takes > 3 s |
| `PageSkeleton` | Skeleton per layout | `variant: 'table'\|'dashboard'\|'form'\|'memberHome'` | Never use a lone spinner for page loads |
| `NotificationBell` + `NotificationDrawer` | Unread count + list | — | Drawer right on desktop, full screen on phone; "Mark all as read". Data: `GET /notifications/unread-count` (poll every 60 s while visible, and after each navigation), `GET /notifications`, `PATCH /notifications/{id}/read` on open, `PATCH /notifications/read-all`. Icon per `type` (13.2.10) |
| `LanguageSwitch` | EN / हिं | — | Segmented control |
| `QRPosterPreview` | Shows QR with gym + branch name, download PNG / PDF | `branchId` | Preview at A4 ratio |
| `ErrorResult` | Full-page result for 403/404/500 | `code`, `requestId?` | Shows request ID in caption so support can trace |
| `AppTopBar` | Admin and member top bar (6.2, 6.3) | `title`, `back?`, `scope?` | 56 px; back arrow 44 px target; title truncates to one line; bell + avatar right |
| `BottomNav` | Phone navigation for every shell | `items[4]`, `more?` | 64 px + safe area; labels always visible; badge counts; active indicator pill moves 200 ms. Replaced by `NavRail` at md and the sider at lg |
| `NavRail` | Tablet navigation | `items` | 72 px wide, icon + short label, same items as `BottomNav` |
| `MoreSheet` | Overflow destinations on phone and tablet | `items` (with `group`), `groups`, `footer` | Bottom sheet up to 80dvh, grouped 4-column tile grid, search above 8 items; closes on selection, Esc, scrim tap, close button or drag down (1.6) |
| `AccountSheet` | Avatar menu | — | Name, role, gym/branch; language, theme, Change password, Log out. Same content as the desktop avatar dropdown |
| `ListCard` | Phone rendering of a table row | `title`, `status?`, `meta`, `keyValue`, `to?`, `actions?` | Whole card tappable (link, supports open-in-new-tab on desktop), min 44 px, max 4 lines, ⋯ action sheet |
| `FilterSheet` | Phone filters | `filters[]`, `value`, `onApply` | Bottom sheet; sticky **Apply** / **Clear**; writes to the URL query on Apply |
| `StickyActionBar` | One primary action on phone | `primary`, `secondary?` | 72 px bar above `BottomNav` or at the bottom of a sheet; 48 px full-width button; keyboard-aware |
| `ResponsiveSheet` | Create/edit container | `title`, `footer`, `routeKey` | Full-screen sheet < md, right drawer 480 px ≥ md; route-backed so Back closes it; asks before closing with unsaved changes |
| `DownloadButton` | Binary downloads (QR, poster, template, error file) | `url`, `fileName`, `label` | Fetches as blob with the access token; on error parses the JSON envelope and shows its message; spinner in the button while downloading |
| `RoleGuard` | Route guard per shell | `roles[]` | Unknown role for the area → in-shell `ErrorResult` 403; no token → `/login?next=` |

### 7.2 Member components

| Component | Purpose | Spec |
|---|---|---|
| `TodayPulse` | **The signature element.** Three concentric rings: outer Steps (Pulse), middle Sleep (sleep indigo), inner Water (water blue). Centre: steps number `stat-xl`, "of 8,000 steps" caption | 220 px on 360 width. Track colour `--pp-border`. Ring stroke 14 / 12 / 10 px, round caps. Over 100% → ring completes and a Turmeric tick appears at 12 o'clock. Tap a ring → jumps to that field on Log tab |
| `MetricChip` | Small row under the ring: icon + value + goal | Three chips: "7 h 20 m sleep", "5 / 8 glasses", "350 est. kcal". Under-goal = neutral text, never red |
| `StreakTrace` (Phase 5, hidden while `streak` is null) | Last 14 days as a pulse line: a peak for each logged day, flat for missed | Peaks in Turmeric, current streak number + flame on the right ("5-day streak"). Missed days are flat neutral, never red |
| `BuddyCard` (Phase 5, hidden while `buddyMessage` is null) | Home preview of today's Buddy message | Buddy avatar (speech bubble mark), buddy name, message in `body-lg`, "Chat with {name}" text button |
| `MembershipAlert` | Days-left warning | Shows when ≤ 7 days left: warning-soft card "Your membership ends in 3 days (Mon, 12 Oct). Renew at reception." Expired → muted card + "Renew at reception to keep tracking with your gym" |
| `QuickStepper` | Big numeric input for steps | 56 px tall input with `stat-lg` digits, +500 / +1000 pill buttons, numeric keyboard (`inputMode="numeric"`), range 0 to 100,000 |
| `SleepPicker` | Sleep and wake times | Two large time fields ("Slept at", "Woke up at") + computed duration shown live ("7 h 20 m"). Handles crossing midnight |
| `WaterCounter` | Glasses of water | Row of 8 glass icons (goal-based), tap to fill; − / + pills; number in `stat-lg` |
| `WorkoutRow` | Add workout | Workout type select (searchable, from `/me/workout-types`) + minutes stepper (1 to 600) + live "≈ 350 est. kcal" caption; list of today's workouts with edit / delete |
| `WeightInput` | Weight entry | kg with one decimal, shows last value and date |
| `DatePills` | Choose which day to log | Today + previous 6 days as pills; older dates not shown (7-day edit rule) |
| `ChatBubble` (Phase 5) | Buddy / member message | Member: right, Harbour fill, white text, `radius-lg` with 6 px tail corner. Buddy: left, surface with border, avatar. Max width 80% |
| `ProposalCard` (Phase 5) | Buddy log proposal | Inside the Buddy bubble: "Save this?" title, list of detected values with icons (each editable inline), primary **Save log** + text **Edit in form** + text **Not now**. Out-of-range values shown with danger outline and cannot be saved |
| `UsageMeter` (Phase 5) | Remaining Buddy messages | Small caption above input: "14 of 20 messages left today". At 0: input disabled, limit template message, quick log button |
| `BadgeTile` (Phase 5) | Badge in grid | Earned: Turmeric-soft bg, icon, name, date. Locked: muted outline, how to earn ("Log 7 days in a row") |
| `ProgressChart` | Recharts wrapper | Range segmented (Week / Month / 3 months); bars for steps, line for weight, bars for sleep; dashed goal line; tooltip with exact values (on tap on touch devices); average row beneath. Days with `logged: false` render as an empty slot, not a zero bar |

### 7.3 Admin components

| Component | Purpose | Spec |
|---|---|---|
| `ApprovalCard` | Pending registration | Name, phone, email, registered date, branch; inline **Plan** select + **Start date** picker (default today) + **Approve member** primary + **Reject** text-danger. Bulk select not in v1 |
| `MemberHeader` | Member detail top | Avatar initials, name, member code (copyable), status tag, membership tag with days left, branch, actions (**Renew membership** primary; **Edit** and **Deactivate / Activate** in More). Transfer is a later phase (section 14) |
| `MemberHealthPanel` | Admin view of member activity | Steps, workouts, est. calories, weight trend charts; **sleep shown as weekly average only** (privacy rule). Caption: "Detailed sleep times are private to the member." |
| `PlanLimitMeter` | Branch / member usage vs plan | "2 of 3 branches used" progress bar; at limit → warning and "Upgrade plan" info |
| `GymLifecycleTimeline` | Platform gym detail | Status path Pending → Active → Grace → Blocked with the current state highlighted and the known timestamps (`createdAt`, `approvedAt`, `blockedAt`). Horizontal on desktop, vertical list on phone |
| `DangerZone` | Destructive gym actions | Bordered `danger` group at the bottom of gym detail with the actions the backend supports: **Put on hold** (from Active / Grace), **Block gym** (from Active / Grace / On hold), **Activate gym** (from Grace / On hold / Blocked; not destructive, shown in the same group because it reverses them). An action the current status does not allow is hidden, not disabled. Export data, Schedule deletion and Delete permanently have no backend yet (section 14) |
| `ImportWizard` | Bulk import | 3 steps (this is a real sequence, so numbering is used): 1 Download template, 2 Upload file (file picker on phone, drag-drop on desktop, .xlsx, max 2 MB, max 1000 rows), 3 Result: "142 imported, 6 rejected" + Download rejected rows |
| `AttendanceDesk` (later phase, no backend) | Check-in by member code | Large code input with autofocus and autocomplete from member list, Check in button, today's live list with Check out actions |
| `RenewalRow` | Renewals list item | Member, plan, end date, days left (tag: ≤ 1 day danger-soft, ≤ 3 warning-soft, ≤ 7 neutral), **Renew** button opens drawer |

---

## 8. Screen inventory

### 8.0 How screens are specified

Every screen below lists: **route · shell · roles**, then **Purpose**, **Data** (endpoints, section 13), **Phone (360 px)** layout, **Wider** (tablet/desktop changes), **Actions**, **States** (loading / empty / error) and **Errors** (codes handled on that screen in addition to the global handling of section 9). Every screen also needs Hindi, dark mode and the five states of 1.5.

Global error handling applies everywhere and is not repeated per screen: `TOKEN_EXPIRED` (silent refresh), `TOKEN_INVALID`, `PASSWORD_CHANGE_REQUIRED`, `ACCOUNT_INACTIVE`, `BRANCH_INACTIVE`, `GYM_ON_HOLD`, `GYM_BLOCKED`, `GYM_PENDING_DELETION`, `ACCOUNT_PENDING`, `GYM_REJECTED`, `FORBIDDEN`, `RATE_LIMITED`, `INTERNAL_ERROR`, offline, and the `X-Gym-Status: GRACE` banner.

Shared screens (approvals, members, member detail, renewals, import) are one design used by two roles: `/owner/...` and `/branch/...`. Differences are listed under **Role differences**.

**Navigation map (all roles):**

```
Public ─ /  ─ /login ─ /forgot-password ─ /set-password?token= ─ /register-gym/:token ─ /join/:branchQrToken
          status: /pending  /rejected  /inactive  /unavailable?reason=  (+ /change-password when forced)

/platform ─┬─ (home) Dashboard
           ├─ gym-requests ── gym-requests/:gymId (approve | reject)
           ├─ gyms ── gyms/:gymId (overview | branches | subscriptions) ── gyms/:gymId/renew
           ├─ renewals
           ├─ plans ── plans/new, plans/:id
           ├─ workout-types ── workout-types/new, workout-types/:id
           ├─ audit-log
           ├─ settings
           └─ notifications · account

/owner ────┬─ (home) Dashboard [?branchId]
           ├─ approvals ── approvals/:memberId/approve
           ├─ members ── members/:id (overview | membership | activity) ── members/:id/renew, members/:id/edit
           ├─ renewals
           ├─ import
           ├─ branches ── branches/new, branches/:id (+ edit, QR)
           ├─ branch-admins ── branch-admins/new, branch-admins/:id
           ├─ plans ── plans/new, plans/:id
           ├─ gym
           ├─ subscription
           └─ notifications · account

/branch ───┬─ (home) Dashboard
           ├─ approvals ── approvals/:memberId/approve
           ├─ members ── members/:id (overview | membership | activity) ── members/:id/renew, members/:id/edit
           ├─ renewals
           ├─ import
           ├─ qr
           └─ notifications · account

/app ──────┬─ (home) Home
           ├─ log [?date=]
           ├─ buddy (coming soon)
           ├─ progress [?range=]
           ├─ me ── me/edit, me/goals, me/membership, me/settings, me/password
           └─ notifications
```

After login the app routes by `user.role`: `PLATFORM_ADMIN` → `/platform`, `GYM_OWNER` → `/owner`, `BRANCH_ADMIN` → `/branch`, `MEMBER` → `/app`. A `?next=` link is honoured only when it points inside the user's own area.

### 8.1 Public and status pages (`PublicLayout`, no sign-in)

**App boot and WakingUpScreen** · any route · all
- Purpose: survive the free-tier cold start and restore the session.
- Data: `GET /health` (never touches the database), then `POST /auth/refresh` and `GET /auth/me` when a session may exist.
- Phone: `WakingUpScreen` only if `/health` takes more than 3 s: logo, pulse trace, "Waking up the server, just a few seconds…", retry countdown; after 30 s "Still waking up. Check your connection or try again." + **Try again**. Otherwise a blank Chalk screen with the logo for at most 300 ms, then the route.
- Errors: refresh `TOKEN_INVALID` → treat as signed out (public routes render, protected routes go to `/login?next=`); `/auth/me` gym/account codes → their status page.

**Landing** · `/` · public
- Purpose: explain PulsePort to gym owners and show plans.
- Data: `GET /public/subscription-plans` (active plans).
- Phone: hero left-aligned: headline "Run every branch of your gym from one place." (max 2 lines at 360 px), sub "Members join by scanning a QR and log their day in 30 seconds." (≤ 20 words), CTAs **See pricing** (primary) and **Log in** (secondary) visible without scrolling; a real screenshot of Member Home below the CTAs (no drawn fake UI). Sections in this order, each with a different layout: How it works (Scan, Approve, Track: a real 3-step sequence, vertical list on phone), For gym owners (screenshot + 3 short points), For members (Today Pulse screenshot), Pricing (plan cards as a horizontal scroll-snap row on phone, grid on desktop: name, monthly/yearly, price in ₹, branches, members, "Pulse Buddy included" yes/no), Contact (email link), footer with Privacy policy and Terms.
- Wider: hero becomes a split (text left, phone + laptop screenshots right); pricing a grid.
- States: plans loading → 2 skeleton cards; plans error or empty → hide the pricing grid and show "Contact us for pricing" with the email link (the rest of the page is static).
- No sign-up button: gyms register only through the platform registration QR (D1). Pulse Buddy is described as "coming soon" until Phase 5.

**Login** · `/login` · public
- Data: `POST /auth/login`; on success `GET /auth/me` is not needed (login returns `user`).
- Phone: logo, h1 "Log in", fields **Email or phone** (`autocomplete="username"`, `inputmode="email"`), **Password** (show/hide toggle, `autocomplete="current-password"`), **Log in** full width, link **Forgot password?**. Language switch in the top bar.
- Actions: log in; forgot password.
- States: button spinner while submitting; inline error block above the button.
- Errors: `INVALID_CREDENTIALS` "Email/phone or password is incorrect."; `PHONE_LOGIN_AMBIGUOUS` "This phone number is used by more than one account. Log in with your email."; `RATE_LIMITED` "Too many attempts. Try again in {n} minutes." (from `Retry-After`); `VALIDATION_ERROR` (empty password) on the field; `ACCOUNT_PENDING` → `/pending`; `ACCOUNT_REJECTED` / `GYM_REJECTED` → `/rejected` with the API message as the reason; `ACCOUNT_INACTIVE` / `BRANCH_INACTIVE` → `/inactive`; `GYM_BLOCKED` / `GYM_PENDING_DELETION` → `/unavailable`. `mustChangePassword: true` → `/change-password` (forced).

**Change password** · `/change-password` (forced, `PublicLayout`) and `/{area}/account/password` (voluntary, inside the role shell; member: `/app/me/password`) · all signed-in roles
- Data: `POST /auth/change-password` (returns a new access token and cookie).
- Phone: forced variant heading "Set a new password" with "For your security, replace the temporary password before you continue."; fields Current password, New password (8-72 characters, hint under the field), Confirm new password; **Change password**; **Log out** text button (the only other action allowed while forced).
- Errors: `INVALID_CREDENTIALS` → field error on Current password "Current password is incorrect."; `VALIDATION_ERROR` field errors. Success → toast "Password changed" and the role's home.

**Forgot / reset password** · `/forgot-password` · public
- Data: `POST /auth/forgot-password`, `POST /auth/reset-password`.
- Phone: step 1 Email + **Send code**. Always continue to step 2 with "If an account exists for r***@gmail.com, we've sent a 6-digit code." Step 2: OTP (6 boxes, `autocomplete="one-time-code"`, auto-advance, paste fills all boxes) + New password + Confirm + **Reset password**; **Resend code** link enabled after 60 s.
- Errors: `RATE_LIMITED` (3 codes per hour) "You've asked for too many codes. Try again in {n} minutes."; reset `INVALID_CREDENTIALS` "This code is wrong or has expired. Request a new code." (codes expire after 10 minutes, 5 attempts); `VALIDATION_ERROR` field errors. Success → `/login` with toast "Password reset. Log in with your new password." (all sessions were signed out).

**Set password** · `/set-password?token=…` · public (imported members)
- Data: `POST /auth/set-password`.
- Phone: h1 "Set your password", New password + Confirm (8-72 characters), **Set password**.
- Errors: `VALIDATION_ERROR` on `token` → full-page "This link is invalid or has expired. Ask your gym to send a new one." (see section 14: staff cannot resend yet); other field errors inline. Success → `/login` with toast "Password set. Log in with your email."

**Gym registration** · `/register-gym/:token` · public (prospective owner)
- Data: `GET /public/gym-registration/{token}` on load; `POST /public/gym-registration/{token}`.
- Phone: one long form with three groups and a sticky **Register gym** bar: *Your gym* (name, city, state, address; the owner's phone is the gym's contact number), *First branch* (name, city, address, phone optional, "Same as gym address" checkbox), *Your account* (owner name, email, 10-digit mobile with +91 shown as a fixed prefix, password 8-72 characters). A progress hint at the top ("Gym, branch, account") jumps to each group.
- Wider: centred 480 px column; on ≥ lg a sticky section nav on the left.
- States: token check → skeleton of the form; invalid token (404) → full-page "This registration link is not valid. Ask PulsePort for a new one."
- Errors: `DUPLICATE` on owner email; `VALIDATION_ERROR` mapped to nested fields (`owner.email`, `firstBranch.city`), scroll to the first error; `RATE_LIMITED` (5 registrations per hour per network). Success → `/pending?from=registration` "Thanks. PulsePort will review your gym and email {email} once it's approved."

**Member join** · `/join/:branchQrToken` · public (prospective member)
- Data: `GET /public/join/{token}`; `POST /public/join/{token}`.
- Phone: branch card at the top (gym name h1, branch name and city) and the line "Not your branch? Don't submit. Ask reception for the right poster." Form: full name, phone (+91 prefix, 10 digits), email, gender (optional, segmented), date of birth (optional, native date input), password; consent checkbox (required) "I agree to PulsePort storing my health and activity data for my own tracking and my gym's member management" + **Read privacy policy**. Sticky **Join {gym name}** (label truncates the gym name at 24 characters).
- States: token check → skeleton of the branch card; unknown token (404) → "This join link is not valid. Ask the gym for the current QR poster."; `acceptingRegistrations: false` → full-page message by `unavailableReason` (`BRANCH_INACTIVE`: "This branch isn't taking registrations. Contact the gym."; `GYM_UNAVAILABLE`: "This gym isn't taking registrations right now.").
- Errors: `CONSENT_REQUIRED` (keep the form, highlight the checkbox, move focus to it); `DUPLICATE` on email "This email already has an account. Log in instead." (also for a previously rejected email); `VALIDATION_ERROR`; `RATE_LIMITED`. Success → `/pending?from=join` "{gym} · {branch} will review your registration. You'll get an email once you're approved."

**Approval pending** · `/pending` · owner of a pending gym, pending member
- Trigger: `ACCOUNT_PENDING` at login or on any request; after registration or join.
- Phone: flat pulse trace with a waiting dot, "Your registration is waiting for approval", sub by source (gym: "PulsePort will review it soon."; member: "{gym} will review it soon.") + "You'll get an email once you're approved." Actions: **Back to log in** (and **Log out** if a session exists).

**Registration not approved** · `/rejected` · rejected owner or member
- Trigger: `ACCOUNT_REJECTED` or `GYM_REJECTED`; the API `message` is the reason.
- Phone: heading "Your registration wasn't approved", the reason in a quoted block, next step (member: "Contact {gym} reception if you think this is a mistake."; owner: "Contact PulsePort if you think this is a mistake."), **Back to log in**.

**Account or branch inactive** · `/inactive?reason=account|branch` · any gym user
- Trigger: `ACCOUNT_INACTIVE` ("Your account is inactive. Contact your gym.") or `BRANCH_INACTIVE` ("This branch is inactive. Contact your gym owner."). Can happen mid-session. Action: **Log out**.

**Service unavailable** · `/unavailable?reason=blocked|on-hold|pending-deletion` · gym users
- Trigger: `GYM_BLOCKED`, `GYM_ON_HOLD` (login succeeds, the next call fails), `GYM_PENDING_DELETION`.
- Phone: icon, heading per reason (blocked: "Service paused"; on hold: "Service on hold"; pending deletion: "This gym is scheduled for deletion"), body by role: members and Branch Admins "{gym}'s PulsePort service is paused. Contact your gym owner."; owner "Contact PulsePort to renew or reactivate." Action: **Log out**. The gym name comes from the stored session if known, else "Your gym".

### 8.2 Platform Admin (`PlatformShell`, `/platform/*`)

**Dashboard** · `/platform`
- Data: `GET /platform/dashboard`; `GET /platform/renewals-due?days=15&size=5`.
- Phone: greeting + date; `ActionStrip` (horizontal scroll): Gym requests (`pendingRequests`), Renewals in 15 days (`renewalsDueIn15Days`), In grace (`gymsByStatus.GRACE`), Blocked (`gymsByStatus.BLOCKED`), each linking to the filtered list. KPI grid 2-up: Total gyms (`totalGyms`, excludes deleted and rejected), Active gyms, Revenue this month (₹), Revenue this year (₹). "Gyms by status" as a horizontal bar list with counts (text, not only bars). "Renewals due" top 5 as `ListCard`s + **See all**. "Inactive gyms" (`inactiveGymList`, "No logins for 14 days", `lastLoginAt` null shows "Never") with count `inactiveGyms`.
- Wider: KPI row 4-up on xl; status chart and the two lists in a 2-column grid.
- Actions: tap any count or row to open the filtered list or gym detail.
- States: skeleton matching the grid; empty lists "No renewals due in the next 15 days." / "Every active gym had a login in the last 14 days."; error → `ErrorResult` with **Try again**.
- M6.1 additions: KPI **Active members** (`activeMembers`, across all gyms except deleted and rejected). **Revenue, last 12 months**: `TrendChart` bars in `--pp-primary` from `revenueByMonth` (oldest first, zero months included; per gym pricing, D37), month ticks ("Oct"), y-axis in Indian units ("₹1.5L", Hindi "₹1.5 लाख"), tooltip and hidden table with the full month and rupee amount, summary "₹X recorded in 12 months. Best month: …". **Pulsy AI usage** card (`aiUsage`): "{used} of {cap} AI replies used today" with a bar to the cap ("Daily limit reached: members get ready-made replies until tomorrow." when `today ≥ globalDailyCap` and the cap is above 0), "{n} AI replies in the last 30 days · {m} members chatting", **See all** → `/platform/ai-usage`.

**AI usage** · `/platform/ai-usage` (M6.1)
- Data: `GET /platform/ai-usage?from=&to=&gymId=` (13.2.4); defaults to the last 30 days, at most 92 days.
- Phone: header "AI usage" + "Pulsy replies written by the AI, per gym and day."; `FilterBar` with Gym (search select), From and To (dates) in the URL; range line "{from} to {to} · platform limit {cap} replies a day"; KPI grid 2-up: AI replies, Members, Gyms, Tokens; "AI replies per day" `TrendChart` (bars in `--pp-pulse`, every day of the range including zero days, summary with the busiest day); "By gym" `ListCard`s (name, status tag, "{n} AI replies · {m} members", "Last used {date}"), each opening the gym detail.
- Wider: the per-gym list becomes a table (Gym, Status, AI replies, Members, Tokens, Last used; numbers right-aligned).
- States: an end before the start or a range over 92 days shows the reason under the filters and sends no request (the server refuses both with VALIDATION_ERROR on `to`); no usage → "No AI replies in this range."; error → `ErrorResult` with **Try again**.
- Nav: Platform Admin sider item "AI usage" (`LineChartOutlined`) after Buddy templates.

**Gym requests** · `/platform/gym-requests` → `/platform/gym-requests/:gymId`
- Data: `GET /platform/gyms?status=PENDING&sort=createdAt,asc`; detail `GET /platform/gyms/{gymId}`; plans `GET /platform/subscription-plans?active=true`; `PATCH /platform/gyms/{gymId}/approve`; `PATCH /platform/gyms/{gymId}/reject`.
- Phone: list of `ListCard`s (gym name, city, owner name, submitted "2 days ago"). Detail screen: gym, owner (name, email, phone as `tel:`), first branch, submitted date; `StickyActionBar` with **Approve gym** (primary) and **Reject** (secondary danger text). **Approve gym** opens a sheet: Plan (select, active plans, shows price and limits), Start date (required, defaults to today), Amount paid ₹ (optional, `inputmode="decimal"`), Payment note (optional, 500). **Reject** opens `ReasonModal` (required, max 500, "The owner will see this reason.").
- Wider: list + detail side by side (master-detail) on ≥ lg.
- States: empty "No gym requests. New registrations from the PulsePort QR appear here." + **Open registration QR** (to Settings).
- Errors: `VALIDATION_ERROR` on `planId` / `startDate`; `INVALID_STATUS_TRANSITION` (already decided by someone else) → toast with the API message, refresh the list; `NOT_FOUND` → "This request no longer exists." Success toasts: "Iron Temple Fitness approved. Gym code GYM0007." / "Registration rejected."

**Gyms** · `/platform/gyms`
- Data: `GET /platform/gyms` with `status`, `city`, `search`, `page`, `sort`.
- Phone: search ("Search by gym, owner, email or code…"), Filter sheet (status segmented: All, Active, Grace, On hold, Blocked, Pending, Rejected; city text). `ListCard`: name, `StatusTag`, meta "GYM0007 · Bengaluru", key value "Starter Monthly, paid until 31 Oct 2026" (or "No plan").
- Wider: table columns code, name, owner, city, plan, paid until, status; sortable by name, code, created date.
- States: empty with filters "No gyms match these filters." + **Clear filters**; empty without filters "No gyms yet."
- Errors: `VALIDATION_ERROR` (bad filter in a hand-edited URL) → reset filters.

**Gym detail** · `/platform/gyms/:gymId` (`?tab=overview|branches|subscriptions`)
- Data: `GET /platform/gyms/{gymId}`; `GET /platform/gyms/{gymId}/subscriptions`; `PATCH .../hold`, `.../block`, `.../activate`.
- Phone: header (name h2, code copyable, `StatusTag`, owner name with `tel:` and `mailto:`), `GymLifecycleTimeline` (vertical), tabs: **Overview** (address, timezone, current subscription card: plan, period, grace end, amount; upcoming subscription if any; usage meters "1 of 1 branches", "0 of 200 members" from `usage`; rejection reason when rejected), **Branches** (cards from `branches`: name, code, city, status), **Subscriptions** (paged history: plan, period, status, amount, payment note, recorded on). `StickyActionBar`: **Record renewal** (only for Active, Grace, On hold, Blocked). Danger zone at the bottom (`DangerZone`).
- Actions: Record renewal; Put on hold (`ReasonModal`, "Users of {gym} can still log in but will only see that the service is on hold."); Block gym (`ConfirmDangerModal` with reason, consequences "Owner, staff and members can't log in. Data is kept."); Activate gym (optional note; confirms the target status shown by the backend).
- States: skeleton; 404 → "This gym doesn't exist." + back to Gyms; pending gym → banner "This gym is waiting for approval." + link to its request.
- Errors: `INVALID_STATUS_TRANSITION` → toast with the API message (e.g. "Coverage has ended. Record a renewal first.") and refresh; `VALIDATION_ERROR` on reason/note.

**Record renewal** · `/platform/gyms/:gymId/renew` (sheet)
- Data: `GET /platform/subscription-plans?active=true`; `POST /platform/gyms/{gymId}/subscriptions`.
- Phone: full-screen sheet: Plan (select), Start date (optional; helper "Leave empty to start the day after the current period ends"), end date shown read-only once a plan and start are known (D11), Amount paid ₹ (required), Payment note (mode and reference, optional). Sticky **Record renewal**.
- Errors: `VALIDATION_ERROR` on `startDate` (overlap, message names the current end date) or `planId`; `PLAN_LIMIT_REACHED` on `planId` ("The gym has 3 active branches but this plan allows 1.") shown under the plan field; `INVALID_STATUS_TRANSITION` toast. Success toast "Renewal recorded. {gym} is active until 9 Oct 2027." and the gym detail refreshes (a held or blocked gym becomes active).

**Renewals due** · `/platform/renewals`
- Data: `GET /platform/renewals-due?days=7|15|30` (default 15).
- Phone: segmented 7 / 15 / 30 days; `RenewalRow` cards: gym, plan, end date, days left tag (negative → "In grace, ended 3 days ago"), owner phone `tel:`; tap → gym detail; **Record renewal** in the card's action sheet.
- States: empty "No gym subscriptions end in the next {n} days."

**Subscription plans** · `/platform/plans` → `/platform/plans/new`, `/platform/plans/:id`
- Data: `GET /platform/subscription-plans` (`active` filter); `POST`; `PUT /{id}`; `PATCH /{id}/status`.
- Phone: segmented Active / Inactive / All; cards: name, cycle, price ₹, "3 branches, 500 members" ("Unlimited members" when null), "Pulse Buddy: 20 messages a day" or "No Pulse Buddy", status tag. Sticky **Add plan**. Form sheet: name, billing cycle (segmented Monthly / Yearly), price ₹, max branches, max members (empty = unlimited, helper text), Pulse Buddy included (switch), daily messages per member (disabled when the switch is off). Status switch in the edit sheet with confirm "Gyms can no longer be given this plan. Existing subscriptions are not affected."
- Wider: table + right drawer.
- Errors: `DUPLICATE` on name; `PLAN_LIMIT_REACHED` on `maxBranches` ("A gym on this plan already has 2 active branches."); `VALIDATION_ERROR`; `NOT_FOUND`.

**Workout types** · `/platform/workout-types` → `new`, `:id`
- Data: `GET /platform/workout-types`; `POST`; `PUT /{id}`.
- Phone: list sorted by name: name, "MET 5.0", Active/Inactive tag; sticky **Add workout type**; sheet with name (max 60), MET value (0.1-25, one decimal, `inputmode="decimal"`), Active switch. Helper text: "Changing a MET value affects workouts logged from now on; saved workouts keep their calories."
- Wider: inline-editable table.
- Errors: `DUPLICATE` on name; `VALIDATION_ERROR`; `NOT_FOUND`.

**Audit log** · `/platform/audit-log`
- Data: `GET /platform/audit-logs` (`gymId`, `action`, `from`, `to`, page); gym picker uses `GET /platform/gyms?search=`.
- Phone: Filter sheet (gym search-select, action select from the codes in 13.2.4 with readable names, date range); cards: action name, time ("11 Oct, 10:15"), actor ("Rahul Sharma, Platform Admin" or "System"), target and gym; tap expands `details` as a key/value list.
- Wider: table with expandable rows.
- States: empty "No audit entries for these filters."
- Errors: `VALIDATION_ERROR` on `from` ("Start date must be on or before the end date").

**Settings** · `/platform/settings`
- Data: `GET /platform/settings`; `PUT /platform/settings`; `GET /platform/settings/registration-qr?format=png|pdf`.
- Phone: form group "Subscription rules": Grace period (0-30 days), Deletion retention (30-365 days), Chat retention (1-30 days), each with helper text ("A new grace period applies to subscriptions recorded from now on."); sticky **Save settings** (enabled only when changed). Group "Gym registration QR": QR preview, the registration URL (copy button), **Download QR (PNG)** and **Download poster (PDF)**, note "This QR never changes. Every registration still needs your approval."
- Errors: `VALIDATION_ERROR` field errors. Success toast "Settings saved".

### 8.3 Gym Owner (`OwnerShell`, `/owner/*`)

**Dashboard** · `/owner` (`?branchId=`)
- Data: `GET /manage/dashboard?branchId=`; branch list for the scope selector `GET /owner/branches?size=100`.
- Phone: greeting + gym name; scope chip "All branches ▾" (bottom sheet of branches). `ActionStrip`: Pending approvals (`pendingApprovals`), Renewals today (`renewalsDueToday`), Renewals this week (`renewalsDueThisWeek`), Expired this month (`expiredThisMonth`). KPI grid: Active members, New this month, Logged today, Expired this month. Activity trend: 14-day bar chart of `membersLogged` with the summary "{avg} members logged per day". Branch comparison (whole-gym view only, from `branches`): one `ListCard` per branch with active members, pending approvals, renewals this week, logged today, and its status tag.
- Wider: KPI row 4-up, chart and branch table side by side; the branch table is sortable on the client.
- States: skeleton; no members yet → `EmptyState` "No members yet. Share your branch QR poster to start registrations." + **Open branches**.
- Errors: `NOT_FOUND` for a stale `branchId` → reset scope to All branches.

**Approvals, Members, Member detail, Renewals, Bulk import** · `/owner/approvals`, `/owner/members`, `/owner/members/:id`, `/owner/renewals`, `/owner/import`
- Same designs as the Branch Admin screens in 8.4. **Role differences for the owner:** the branch scope applies (`branchId` query on approvals, members, renewals); list cards show the branch name; the member list Filter sheet adds a Branch filter; Bulk import step 2 adds a required **Branch** select (active branches only); approval and renew plan pickers pass the member's branch.

**Branches** · `/owner/branches` → `/owner/branches/new`, `/owner/branches/:id`
- Data: `GET /owner/branches` (`status` filter); `GET /owner/subscription` for the limit meter; `POST /owner/branches`; `GET /owner/branches/{id}`; `PUT /owner/branches/{id}`; `PATCH /owner/branches/{id}/status`; `PATCH /owner/branches/{id}/settings`; `GET /manage/branches/{id}/qr`; `GET /manage/branches/{id}/qr-poster`.
- Phone: `PlanLimitMeter` "2 of 3 branches used" (`usage.branchesUsed` / `branchesMax`); branch cards (name, code, city, status). Sticky **Add branch**, disabled at the limit with the reason under it ("Upgrade your plan to add more branches. Contact PulsePort."). Branch detail: header (name, code, status), contact (address, city, phone), **QR poster** group (`QRPosterPreview`, **Download QR (PNG)**, **Download poster (PDF)**, printing tip), Settings group (Attendance switch, see section 14), **Edit** (sheet: name, address, city, phone optional), Danger zone **Deactivate branch** (`ConfirmDangerModal`: "Admins and members of {branch} will lose access immediately.") or **Activate branch**.
- Wider: card grid (2 columns at md, 3 at xl); detail as a page with a right summary column.
- States: empty is impossible after approval (the first branch exists); inactive branches show muted with an Inactive tag.
- Errors: `PLAN_LIMIT_REACHED` (create or reactivate) → modal with the API message + "Contact PulsePort to upgrade."; `INVALID_STATUS_TRANSITION` toast; `VALIDATION_ERROR`; `NOT_FOUND`.

**Branch admins** · `/owner/branch-admins` → `/owner/branch-admins/new`, `/owner/branch-admins/:id`
- Data: `GET /owner/branch-admins` (`branchId`, `status`); `POST`; `GET /{id}`; `PUT /{id}`; `PATCH /{id}/status`; `POST /{id}/reset-password`; active branches for pickers `GET /owner/branches?status=ACTIVE`.
- Phone: cards: name, branch, status tag, "Last login 2 days ago" or "Never logged in"; tag "Temporary password" when `mustChangePassword` is true. Filter sheet: branch, status. Sticky **Add branch admin**: sheet with full name, email (sign-in, cannot be changed later: helper text), phone (optional), branch (active branches). Detail: profile, **Edit** (name, phone, branch; changing the branch warns "{name} will be signed out everywhere."), **Reset password** (confirm: "A new temporary password will be emailed. {name} will be signed out."; hidden for disabled admins), Danger zone **Disable** / **Enable**.
- Errors: `DUPLICATE` on email ("An account with this email already exists"); `VALIDATION_ERROR` on `branchId` ("Choose an active branch"); `INVALID_STATUS_TRANSITION` (reset of a disabled admin, same status); `NOT_FOUND`. Success toasts: "{name} was added. Sign-in details were emailed." / "Password reset. New sign-in details were emailed."

**Membership plans** · `/owner/plans` → `/owner/plans/new`, `/owner/plans/:id`
- Data: `GET /owner/membership-plans` (`branchId`, `accessType`, `active`); `POST`; `PUT /{id}`; `PATCH /{id}/status`.
- Phone: Filter sheet (branch, access, active); cards: name, access ("Arera Colony only" / "All branches"), duration ("30 days"), price ₹, status. Sticky **Add plan**: sheet with name (max 80), access (radio: This branch only / All branches; branch select when single-branch, active branches only), duration in days (1-3660), price ₹. Edit sheet: name, duration, price only; access and branch shown read-only with "Create a new plan to change who can use it." Status switch: "Inactive plans stay on existing memberships but can't be given to new ones."
- Errors: `DUPLICATE` on name (same scope); `VALIDATION_ERROR` on `branchId`; `NOT_FOUND`.

**Gym profile** · `/owner/gym`
- Data: `GET /owner/gym`; `PUT /owner/gym`.
- Phone: read-only header (gym code, status tag, timezone); form: gym name, owner name, contact email, contact phone, address, city, state; helper "These are contact details. Your sign-in email doesn't change." Sticky **Save profile**.
- Errors: `VALIDATION_ERROR`. Success toast "Gym profile saved".

**My subscription** · `/owner/subscription`
- Data: `GET /owner/subscription`.
- Phone: plan card (plan name, cycle, price, `StatusTag` of the gym, "Paid until 31 Oct 2026", days left; during grace "Ended {endDate}. Service continues until {graceEndDate}."); upcoming period card when present; `PlanLimitMeter`s for branches and members ("Unlimited" when null); "Pulse Buddy: included / not included"; history list (period, plan, status, amount, paid on); static note "Renew by contacting PulsePort. Payment is collected offline."
- States: no subscription → `EmptyState` "No active subscription. Contact PulsePort to renew."

### 8.4 Branch Admin (`BranchShell`, `/branch/*`) and shared staff screens

**Dashboard** · `/branch`

**Phone wireframe (360 px):**

```
┌──────────────────────────────┐
│ [logo] Dashboard    🔔2 (NN) │
├──────────────────────────────┤
│ Good morning, Neha           │ h2
│ Arera Colony branch          │ caption
│ ┌ Needs action ───────────── │ ActionStrip, scrolls sideways
│ │ 4 approvals │ 2 end today │ 7 this week │
│ [Active 248 ] [Logged today 96]│ KPI grid 2-up
│ [New 18     ] [Expired 9     ]│
│ Activity, last 14 days       │
│ ▁▂▃▅▆▅▇▆▅▇█▆▅▆               │ 200px chart
│ Avg 88 members a day         │ text summary
│ Ending today                 │
│ ┌ Rahul S. · Monthly  Renew ┐│ RenewalRow cards (top 5)
├──────────────────────────────┤
│  ⌂    ✓4    👥    ↻7    ≡    │
└──────────────────────────────┘
```

- Data: `GET /manage/dashboard`; `GET /manage/renewals-due?days=1&size=5` for "Ending today" (rows with `daysLeft` 0).
- Wider (desktop): ActionStrip full width, KPI row 4-up, trend chart left and "Ending today" right.
- States: skeleton matching the layout; a new branch with no members → `EmptyState` "No members yet. Put your QR poster at reception to start registrations." + **Open QR poster**.
- Not shown (no backend, section 14): inactive members count, recent registrations feed (use the Approvals badge instead).

**Pending approvals** · `/branch/approvals` (owner: `/owner/approvals`) → `.../approvals/:memberId/approve`
- Data: `GET /manage/approvals` (oldest first); plans `GET /manage/membership-plans?active=true&branchId={member's branch}`; `PATCH /manage/approvals/{memberId}/approve`; `PATCH /manage/approvals/{memberId}/reject`.
- Phone: `ApprovalCard` list: name, phone (`tel:`), email, gender and age from date of birth, "Registered 2 h ago", branch (owner only). Each card has **Approve** (primary) and **Reject** (danger text). **Approve** opens a full-screen sheet: Membership plan (only plans valid at the member's branch; shows duration and price), Start date (default today; allowed 30 days back to 90 days ahead, picker limited to that window), end date read-only (start + duration − 1), Amount ₹ and Notes (optional). Sticky **Approve member**. **Reject** opens `ReasonModal` (required, max 500, "The member will see this reason when they try to log in.").
- Wider: card list in 2 columns at md; approve as a right drawer.
- States: empty "No pending approvals. New registrations from your branch QR will appear here." + **Download QR poster** (Branch Admin) / **Open branches** (owner).
- Errors: `PLAN_LIMIT_REACHED` → modal "Your gym has reached its member limit ({n}). Contact the gym owner." (owner: "Contact PulsePort to upgrade."); `VALIDATION_ERROR` on `planId` / `startDate`; `INVALID_STATUS_TRANSITION` (already decided) → toast and remove the card; `NOT_FOUND` → toast "This registration is no longer here." and refresh. Success toast "{name} approved. Member code {code}."

**Members** · `/branch/members` (owner: `/owner/members`)
- Data: `GET /manage/members` (`search`, `status`, `membershipState`, `branchId` owner only, page, sort).
- Phone: search "Search by name, code, email or phone…"; quick segmented chips under it: All, Active, Expiring, Expired (membership state); Filter sheet adds status (Active / Inactive account) and, for the owner, branch. `ListCard`: name, membership tag (Active / Expiring / Expired) top right, meta "GYM0007-M0042 · Monthly", key value "3 days left" or "Expired". Inactive accounts show a muted Inactive tag instead.
- Wider: table: code, name, phone, branch (owner), plan, membership state + days left, account status; sort by name, code, approved date.
- States: empty "No members yet." + **Bulk import** / **Download QR poster**; no search results "No members match '{q}'."
- Not shown (no backend, section 14): last active / last log date.

**Member detail** · `/branch/members/:id` (owner: `/owner/members/:id`), `?tab=overview|membership|activity`
- Data: `GET /manage/members/{id}`; `PUT /manage/members/{id}`; `PATCH /manage/members/{id}/status`; `GET /manage/members/{id}/memberships`; `PATCH /manage/memberships/{id}/cancel`; `GET /manage/members/{id}/health?from=&to=`.
- Phone: `MemberHeader` (initials avatar, name, member code copyable, account status, membership tag with days left, branch, phone `tel:`), sticky **Renew membership**. Tabs:
  - **Overview:** contact (email read-only, phone), gender, date of birth, emergency contact, height and fitness goal (read-only, set by the member), health-data consent (Given on {date} / Not given), approved on, last login. **Edit** (More menu) opens a sheet: name, phone, gender, date of birth, emergency contact. Danger zone: **Deactivate member** (`ConfirmDangerModal` "{name} will be signed out immediately.") / **Activate member**.
  - **Membership:** current state card (paid until, days left), history from `GET .../memberships` (plan, period, status, amount, notes; cancelled rows greyed with "Cancelled on {date}: {reason}"); row action **Cancel membership** on active rows (`ReasonModal`).
  - **Activity:** range segmented 7 / 30 / 90 days (max 92); `MemberHealthPanel`: steps, water, estimated calories and workout minutes per day (bars), averages row (logged days, steps, sleep average, water, calories, workout minutes), 10 recent workouts, weight trend line. Caption: "Detailed sleep times are private to the member." Consent not given → info "{name} hasn't turned on activity tracking yet."
- States: 404 → "This member doesn't exist or isn't in your branch." + back to Members; Activity with no logs → "No activity logged in this period."
- Errors: `VALIDATION_ERROR` (edit fields; `from` after `to`); `INVALID_STATUS_TRANSITION` (same status; cancel of a non-active membership); `PLAN_LIMIT_REACHED` on reactivation; `NOT_FOUND`.

**Renew membership** · `.../members/:id/renew` (sheet)
- Data: `GET /manage/membership-plans?active=true&branchId={member's branch}`; `POST /manage/members/{id}/memberships`.
- Phone: full-screen sheet: Plan, Start date (empty = "Starts the day after the current membership ends", or today when expired), end date read-only, Amount ₹, Notes. Sticky **Renew membership**.
- Errors: `VALIDATION_ERROR` on `startDate` (overlap; the message names the first free date) or `planId`; `INVALID_STATUS_TRANSITION` (member inactive: "Activate the member first."). Success toast "Membership renewed until 12 Jan 2027".

**Renewals** · `/branch/renewals` (owner: `/owner/renewals`)
- Data: `GET /manage/renewals-due?days=1|3|7` (owner adds `branchId`).
- Phone: segmented Today / 3 days / 7 days (Today = `days=1` rows with `daysLeft` 0); `RenewalRow` cards: name, code, plan, end date, days-left tag (0-1 day danger-soft, 2-3 warning-soft, 4-7 neutral), phone `tel:`, **Renew** button (opens the Renew sheet). Renewed members drop off the list.
- States: empty "No memberships end {today / in the next 3 days / this week}."

**Bulk import** · `/branch/import` (owner: `/owner/import`)
- Data: `GET /manage/members/import/template`; `POST /manage/members/import` (multipart, owner `branchId`); `GET /manage/members/import/errors/{id}`.
- Phone: `ImportWizard` as three stacked steps on one screen: **Download template** (button + "Fill one member per row. Rules are on the Instructions sheet."); **Upload file** (owner: Branch select first; file picker, .xlsx, max 2 MB, max 1000 members; selected file name and size shown; **Import members**); **Result**: "{imported} imported, {rejected} rejected", first rejected rows as cards (row number, email, reason) and **Download error file** ("Available for 1 hour"). Note: "Imported members get an email to set their password. Brevo's free plan sends 300 emails a day, so large imports finish their emails the next day."
- Wider: steps side by side as a horizontal stepper; rejected rows as a table.
- States: uploading → progress in the button ("Importing…"); nothing rejected → success state without the error section.
- Errors: `VALIDATION_ERROR` on `file` (size, format, missing columns, too many rows) shown under the picker; on `branchId` (owner); `PLAN_LIMIT_REACHED` (no subscription) modal; error file `NOT_FOUND` → "This error file has expired. Import the file again to get a new one."

**QR poster** · `/branch/qr` (owner: inside branch detail)
- Data: `GET /manage/branches/{branchId}/qr` (PNG), `GET /manage/branches/{branchId}/qr-poster` (PDF). The Branch Admin's `branchId` comes from `GET /auth/me`.
- Phone: `QRPosterPreview` at A4 ratio (full width), **Download poster (PDF)** (primary), **Download QR (PNG)** (secondary), tip "Print on A4 and place it at reception at eye level." and "This QR never changes."
- Errors: `NOT_FOUND` → "This branch's QR isn't available." (should not happen for the own branch).

**QR poster (PDF, A4 portrait):** generated by the backend (`GET /manage/branches/{id}/qr-poster`), so the frontend only previews and downloads it. Current layout: "PulsePort" wordmark; headline "Scan to join" with the Hindi line "जुड़ने के लिए स्कैन करें"; subtitle "{gym name} · {branch name}"; QR code about 10 × 10 cm; the join URL in small text; three bilingual steps ("Open your phone camera / अपने फ़ोन का कैमरा खोलें", "Scan the QR code / QR कोड स्कैन करें", "Fill the form and wait for approval / फ़ॉर्म भरें और मंज़ूरी का इंतज़ार करें"); tagline "Scan. Join. Track. Thrive." Fonts: Noto Sans and Noto Sans Devanagari, embedded (decision D20), every line centred. A Harbour top band and brand fonts (Anek / Mukta) are a possible later visual refresh of the backend template; agree changes with the backend team. The QR (PNG, `GET /manage/branches/{id}/qr`) never changes for the life of the branch.

### 8.5 Member (`MemberLayout`, `/app/*`)

**Home** · `/app`

**Home wireframe (360 px):**

```
┌──────────────────────────────┐
│ PulsePort            🔔 (RS) │
│ Good morning, Rohit          │  h1
│ Fri, 9 Oct                   │  caption
│ ┌ Membership ends in 3 days ┐│  only when membership.alert
│                              │
│        ╭───────────╮         │
│      ╭─│  6,240    │─╮       │  TodayPulse rings
│      │ │ of 8,000  │ │       │
│      ╰─╰───────────╯─╯       │
│ [🌙 7h 20m] [💧 5/8] [🔥 350] │  MetricChips
│                              │
│ Workouts today: 45 min       │  from today.workoutMinutes
│ [ Log today ]                │  Pulse button, goes to Log
├──────────────────────────────┤
│ ⌂    (＋)   💬    📈    👤    │
└──────────────────────────────┘
```

- Data: one call, `GET /me/home` (name, gym and branch, today's values, goals, consent, membership alert, unread count). Skeleton matches this layout exactly.
- Phone: as the wireframe. Not logged yet today: ring empty, centre "0 steps", **Log today** under the ring instead of the chips. Membership alert: `EXPIRING` → warning-soft card "Your membership ends in {daysLeft} days ({paidUntil}). Renew at reception."; `EXPIRED` → muted card "Your membership has ended. Renew at reception to keep tracking with your gym."
- Wider: same column, max 520 px.
- Consent missing (`healthDataConsent: false`): the ring area is replaced by a consent card ("Turn on activity tracking": what is stored, who sees it: "Your gym sees your steps, workouts and averages. Sleep times stay private.") with **Turn on tracking** (`PUT /me/settings` `healthDataConsent: true`) and **Not now**.
- Hidden until F6 builds them: StreakTrace, BuddyCard, announcements. The backend already returns `streak` (M5.1) and `buddyMessage` (M5.2, never null) on `GET /me/home`, and `GET /me/announcements` (M5.4).
- States: error → full-width retry card; everything else in the shell still works.

**Log** · `/app/log?date=YYYY-MM-DD`
- Data: `GET /me/logs/daily?date=`; `PUT /me/logs/daily/{date}`; `GET /me/workout-types`; `POST /me/workouts`, `PUT /me/workouts/{id}`, `DELETE /me/workouts/{id}`; `GET /me/weights` (last value); `POST /me/weights`; goals from `GET /me/home` cache or `GET /me/goals`.
- Phone: one scrolling form, sections in order of frequency: `DatePills` (today and the 6 previous days) → Steps (`QuickStepper`, hint "Copy from your phone's health app") → Sleep (`SleepPicker`, slept at / woke up at, duration live) → Water (`WaterCounter`, goal from goals) → Workouts (`WorkoutRow` list, **Add workout** sheet: type search-select, minutes 1-600, "≈ 350 est. kcal" preview from MET and last weight; edit and delete per row, delete asks "Remove this workout?") → Weight (`WeightInput`, collapsed, shows "Last: 78.4 kg on 9 Oct"). Sticky **Save log** (Pulse fill) above the tab bar saves steps, sleep and water; workouts and weight save on their own buttons immediately. "Est. calories today: {totalCaloriesBurned}" summary at the top, updated after each save.
- Wider: same column.
- States: day loading → section skeletons; `editable: false` (older day opened from Progress) → read-only view with "Only the last 7 days can be changed."; optimistic water and steps updates roll back on error.
- Errors: `CONSENT_REQUIRED` → consent sheet (as on Home), then retry the save; `VALIDATION_ERROR` on `date` (window) or values (ranges); workout type inactive → field error "This workout type is no longer available."; `NOT_FOUND` on a workout → refresh the day. Success: toast "Saved" above the tab bar.

**Progress** · `/app/progress?range=week|month|3months`
- Data: `GET /me/progress?range=`.
- Phone: range segmented (Week / Month / 3 months); averages row ("Avg 6,850 steps a day", "7 h sleep", "6 glasses", "520 est. kcal", "30 min workouts", over `loggedDays` logged days); goal days ("Steps goal met on 3 of 5 logged days"); charts stacked: Steps (bars + dashed goal line), Sleep (bars, hours), Water (bars), Est. calories (bars), Weight (line from `weights`). Tapping a day opens the Log for that date (read-only when older than 7 days).
- States: nothing logged in the range → `EmptyState` "No logs in this period yet." + **Log today**.
- Hidden until F6 builds them: weekly recap, badges, streak cards (endpoints exist: `GET /me/weekly-recap`, `GET /me/badges`, `GET /me/weekly-summary`; 13.2.13, 13.2.17).

**Buddy** · `/app/buddy`
- Phase 5. Shows a calm "coming soon" screen: Buddy mark, "Pulse Buddy is coming soon. You'll be able to log your day by chatting.", **Log today** button. No chat UI is built in the MVP; the chat backend exists since M5.3 (13.2.17) and F6 replaces this screen with the chat in 8.7.

**Profile hub** · `/app/me`
- Data: `GET /me/profile`.
- Phone: header (initials avatar, name, member code copyable, gym and branch). Grouped list rows (56 px, chevrons): **Membership** (state tag + "Paid until 14 Oct") → `/app/me/membership`; **Goals** ("8,000 steps, 7 h 30 m sleep, 8 glasses") → `/app/me/goals`; **Personal details** → `/app/me/edit`; **Notifications** (unread count) → `/app/notifications`; **Settings** → `/app/me/settings`; **Change password** → `/app/me/password`; **Install app** (only when not installed; platform-specific instructions sheet); **Log out**.
- Not shown (no backend, section 14): attendance, download my data, delete account.

**Personal details** · `/app/me/edit`
- Data: `GET /me/profile`; `PUT /me/profile`.
- Phone: full name, phone, email (read-only, "Your sign-in email can't be changed"), gender, date of birth, height cm (50-260, one decimal), fitness goal (Weight loss / Muscle gain / General fitness), emergency contact. Sticky **Save details**.
- Errors: `VALIDATION_ERROR` field errors. Success toast "Details saved".

**Goals** · `/app/me/goals`
- Data: `GET /me/goals`; `PUT /me/goals`.
- Phone: three steppers: daily steps (1,000-1,00,000, step 500), sleep (3-12 h in 15-minute steps, sent as minutes 180-720), water (1-30 glasses). **Reset to defaults** text button (8,000 / 7 h 30 m / 8). Sticky **Save goals**.
- Errors: `VALIDATION_ERROR` per field.

**Membership** · `/app/me/membership`
- Data: `GET /me/membership`.
- Phone: state card (Active / Expiring / Expired, paid until, days left), current membership (plan, start, end), upcoming membership if renewed early, history list (plan, period, status; cancelled rows with reason). Note "Renew at reception. Payment is collected by your gym."
- States: no membership → "You don't have a membership yet. Ask reception to add one."

**Settings** · `/app/me/settings`
- Data: `PUT /me/settings`; current values from `GET /me/profile`.
- Phone: App language (English / हिंदी, saved to the account via `uiLanguage` and applied at once), Theme (System / Light / Dark, stored on the device), Activity tracking consent (switch; turning it off asks "New logs will be blocked. Your existing logs are kept." ), Pulse Buddy group (name, language Hinglish / Hindi / English, AI consent switch) shown with the label "Used when Pulse Buddy launches" because the Buddy itself is Phase 5.
- Errors: `VALIDATION_ERROR` (buddy name 1-30). Each change saves on its own with a small inline "Saved" confirmation.

### 8.6 Shared by every signed-in role

**Notifications** · `/{area}/notifications` (`/platform`, `/owner`, `/branch`, `/app`)
- Data: `GET /notifications` (`unreadOnly`, page); `GET /notifications/unread-count` (badge, polled every 60 s while visible and after navigation; members also get it in `GET /me/home`); `PATCH /notifications/{id}/read`; `PATCH /notifications/read-all`.
- Phone: full-screen page (from the bell): segmented All / Unread; rows with type icon, title, message (2 lines, expands on tap), relative time; unread rows have a Harbour-soft background and bold title; tapping marks read and opens the related screen when one exists (`NEW_REGISTRATION` → Approvals, `MEMBERSHIP_EXPIRY` for staff → Renewals, `GYM_SUBSCRIPTION_EXPIRY` / `GYM_STATUS_CHANGED` → My subscription, member types → Membership). **Mark all as read** in the top bar.
- Wider: right drawer 400 px from the bell (`NotificationDrawer`) with a "See all" link to the page.
- States: empty "You're all caught up."; titles and messages arrive in English from the backend and are shown as given (section 14).
- Platform Admin: no notification types target this role today; the bell still shows the empty state.

**Account** · avatar menu / Account sheet (admin shells), Profile hub (member)
- Data: `GET /auth/me`; `POST /auth/logout`; change password per 8.1.
- Shows name, email, role, gym and branch (read-only), language and theme switches (staff language is stored on the device only, section 14), **Change password**, **Log out** (revokes the refresh token, clears memory, goes to `/login`).

**Pulsy for staff** · `/platform/pulsy`, `/owner/pulsy`, `/branch/pulsy` (M6.5, D38)
- Data: `GET /staff-buddy/usage`, `GET /staff-buddy/messages?size=50`, `POST /staff-buddy/chat`, `PUT /staff-buddy/consent`, `DELETE /staff-buddy/messages` (13.2.18). Reply language follows the UI: Hindi UI → `HINDI`, else `ENGLISH`.
- Phone: `PageHeader` "Pulsy" with "Your assistant for today's work. Pulsy reads your figures; it never changes anything." and **Clear chat** (confirm) once there is history; a row of quick-question chips per role (Platform Admin: What should I do today? · Which gyms need attention? · How is revenue?; owner: What should I do today? · How are my branches doing? · Who needs a call?; Branch Admin: What should I do today? · Who needs a call?); the chat (newest at the bottom; staff right in `--pp-primary`, Pulsy left on surface with the Pulse mark), a role welcome bubble when empty, "Pulsy is thinking…" while waiting. Under Pulsy's latest answer: action buttons (label + count, opening the screen from the fixed per-role list) and a draft card (announcement: title and text with **Use in announcement**, which opens New announcement filled in, and **Copy**; reminder: text and **Copy**).
- Composer: plan without AI → "AI answers are not part of your gym's plan."; no consent → consent card ("Turn on AI answers", what goes to Google, **I agree, turn on**); else text area (max 1000, Enter sends, Shift+Enter new line) + **Send**, meter "{n} of {limit} AI answers left today." + "Only numbers and gym or branch names go to the AI, never member details.", and **Turn off AI answers**. "Quick questions always work: they use your figures, not the AI." whenever AI answers are off.
- Errors: `AI_LIMIT_REACHED`, `AI_DISABLED`, `CONSENT_REQUIRED` show the API message as a toast and refresh the usage; `fallback` answers are shown like any answer.
- Dashboards: **Pulsy's brief** card under the needs-action strip on the Platform, owner and branch dashboards (`GET /staff-buddy/brief`, owner's `branchId` follows the dashboard scope): Pulse mark, title, the brief text, action buttons, **Ask Pulsy**. Hidden on error (the dashboard shows the same figures).
- Nav: "Pulsy" (`CommentOutlined`) in each staff sider: Platform after AI usage, owner and branch after Renewals.

### 8.7 Later-phase screens (not built in the MVP)

These appeared in earlier drafts. They stay out of the MVP until their endpoints exist (section 14 lists the gap for each): Pulse Buddy chat and proposal card, Buddy templates (platform), AI usage (platform), streaks, badges and weekly recap, announcements, attendance desk and attendance history, inactive members list, member transfers and transfer history, reports, gym data export and deletion, member data download and account deletion, gym branding slot. When one of them is scheduled, its design is added here at the same level of detail as 8.1-8.6.

Backend status: endpoints now exist for streaks, badges and the weekly summary (M5.1), Buddy templates (M5.2), Pulse Buddy chat, proposals, usage and the weekly recap (M5.3), announcements, attendance and the inactive members list (M5.4), and member transfers with history (M5.5); see 13.2.13 to 13.2.17 and section 14. Their screens are designed and built in F6. Owner reports and platform AI usage (M6.1), gym data export and deletion and member data rights (M6.2), and gym branding (M6.3) now have endpoints too; the Phase 6 screens are designed in 8.8.

**Phase 5 reference: Pulse Buddy chat** (kept from the design baseline; the Buddy endpoints exist since M5.3, see 13.2.17, and the design is re-checked against them in F6; note the history is page-based, not cursor-based):

**Buddy** · Full-height chat. Header: buddy avatar, buddy name, "Your workout buddy" caption, More menu (Clear chat, Settings). Messages list (cursor-load older on scroll up, retained 30 days — caption at top "Chats are kept for 30 days"). Suggestion chips above input on empty chat: "Log today's workout", "Motivate me", "How was my week?". Input: multiline, send button (Harbour), UsageMeter above. States: AI disabled for gym (`AI_DISABLED`) → info card "Pulse Buddy isn't included in your gym's plan." and tab still visible with that card; AI consent not given → consent card explaining anonymised data processing with **Turn on Pulse Buddy** / **Not now**; limit reached; provider failure (template + **Open quick log**).

**Buddy chat wireframe:**

```
┌──────────────────────────────┐
│ (💬) Buddy                ⋯  │
│      Your workout buddy      │
├──────────────────────────────┤
│        aaj 45 min cardio kiya│ ← member (Harbour)
│        aur 7 ghante soya     │
│ (💬) Save kar doon?          │ ← buddy
│   ┌ Save this? ────────────┐ │
│   │ 🏋 Cardio · 45 min      │ │  ProposalCard (values editable)
│   │ 🌙 Sleep · 7 h          │ │
│   │ [Save log]  Edit in form│ │
│   └────────────────────────┘ │
├──────────────────────────────┤
│ 14 of 20 messages left today │
│ [ Type a message…      ] (➤) │
├──────────────────────────────┤
│ ⌂    (＋)   💬    📈    👤    │
└──────────────────────────────┘
```

---

### 8.8 Phase 6: data rights, gym deletion and branding (F7)

Designed at the user's mini gate (2026-10-14: "design in the existing style"; logo in the member app only). Endpoints in 13.2.19 and 13.2.20.

**Member › Profile › Your data** (`/app/me/data`; hub row "Your data", `SafetyOutlined`, detail "Deletion requested" while a request is pending). Two sections:
- **Download your data**: one line of copy ("A copy of everything PulsePort stores about you: profile, memberships, logs with sleep times, workouts, weights, badges, visits and Pulsy chats."), a `SegmentedField` Excel / JSON (default Excel, easier to open on a phone) and a full-width `DownloadButton` "Download my data".
- **Delete your account**: shows the latest request. None or REJECTED: copy that explains what happens ("Your gym reviews the request. When it is approved your logs, chats and personal details are deleted and you are signed out. Your gym keeps only its membership payment records, without your name or contact details."), the rejection reason in a warning `StatusBanner` when REJECTED, an optional reason (`TextArea`, 500) and a danger button **Request account deletion** that opens `ConfirmDangerModal` (consequences as above; confirm text "Send request"). PENDING: an info `StatusBanner` "Deletion requested on {date}. Your gym will review it." and no form. `409 DUPLICATE` refreshes the section.

**Staff › Deletion requests** (`/owner/delete-requests`, `/branch/delete-requests`; nav item after Announcements, `DeleteOutlined`; `UserDeleteOutlined` already marks Inactive members). `PageHeader` + `BranchScope` (owner) + status `Segmented` Pending / Processed / All in `?status=` (default Pending). Cards like approvals (`pp-staff-card`): member name and code, branch (owner), requested relative time, the member's reason in quotes or "No reason given", status tag for processed ones (and the rejection reason). Actions on pending cards: **Reject** (text, danger → `ReasonModal`, min 2) and **Approve** (primary danger → `ConfirmDangerModal` "Delete {name}'s account?" with the consequences list: logs, chats, badges, visits and personal details deleted; memberships kept without name; the member is signed out and emailed; cannot be undone; confirm "Delete account"). After a decision the card leaves the Pending list (same motion as approvals). Empty Pending: "No deletion requests". `INVALID_STATUS_TRANSITION`/`NOT_FOUND` on a decision: message, card removed, list refreshed. Notification types `ACCOUNT_DELETION_REQUESTED` (staff, opens this page) and `ACCOUNT_DELETION_REJECTED` (member, opens Your data).

**Platform › Gym detail › Data and deletion** (inside the Danger zone, below Hold/Block/Activate, Design.md 7.3 row pattern). Rows shown by status:
- **Export data** (every status except DELETED): `DownloadButton` "Download ZIP"; description "One spreadsheet per table. Keep it before scheduling a deletion."
- **Schedule deletion** (BLOCKED): `ConfirmDangerModal` with consequences "Users keep seeing 'scheduled for deletion' and cannot sign in", "All data is deleted after {n} days (Settings › retention)", "You can cancel until then"; confirm "Schedule deletion".
- **Cancel deletion** (DELETION_SCHEDULED): `ReasonModal` with an optional note (minLength 0, not danger); the gym returns to BLOCKED.
- **Delete permanently** (DELETION_SCHEDULED): `ConfirmDangerModal` with `requireTyping` = the gym's exact name; consequences "Every member, log, plan and payment record of this gym is deleted now", "The audit log is kept", "This cannot be undone"; confirm "Delete permanently".
- Banners above the tabs: DELETION_SCHEDULED → warning "Data will be deleted on {deletionDueAt}." DELETED → warning "Data deleted on {deletedAt}. Only this record and the audit log remain."; tabs and Record renewal stay hidden for DELETED.

**Owner › Gym profile › Logo** (first section of `/owner/gym`). A 64 px square preview (logo `object-fit: contain` on the surface colour, or the gym's initials), copy "Shown at the top of your members' app. PNG, JPEG or WebP, up to 1 MB; square works best." and buttons **Upload logo** / **Replace** (hidden file input, `accept="image/png,image/jpeg,image/webp"`) and **Remove** (text, danger, with a small confirm). Client checks size and type before upload (same rules as the server, which re-checks the content). Errors: `VALIDATION_ERROR` shows the field message under the control; `STORAGE_UNAVAILABLE` "Logo uploads are not available right now. Please try again later."

**Member header `GymBrandSlot`** (2.3): when `/auth/me` returns `gymLogoUrl`, the header shows the logo (max 32 px tall, max 120 px wide, `alt` = gym name) and the gym name (truncated) instead of the PulsePort lockup; with a name but no logo, the PulsePort mark plus the gym name; if the image fails to load, the PulsePort lockup. Staff and Platform shells keep the PulsePort brand.


### 8.9 Gym welcome page and its editor (add-on W1, D41)

**Branch QR → welcome page** (`/join/:branchQrToken`; the form moves to `?step=form`, so Back returns to the page). One column, max 560 px, sticky Pulse **Join {gym}** button. From top: hero (the first photo full-bleed under a dark gradient, or the Harbour-to-Pulse brand gradient; the logo in a white 60 px tile; gym name in Anek 26 px; branch and city), tagline, open-now pill (success "Open now · until 22:00" / muted "Closed now · opens at 06:00" / "Closed today", from the phone clock, G19), offer card (Pulse soft, gift icon, title, details, "Until {date}"), contact tiles (Call, WhatsApp with a prefilled message, Directions to Google Maps, Instagram, Website; external links `noopener noreferrer nofollow`), "A note from {gym}" quote, About, facility chips with icons, plan rows (name, days, price or "Ask at the desk"), the week's hours with today highlighted, address, a swipeable gallery of the other photos with captions, and a dashed "Powered by PulsePort" card linking to `/?ref=GYMCODE`. Sections without data are left out. A paused gym or inactive branch shows only the existing message, never the page.

**Directions (D52).** Directions (contact tile, and a "Get directions" pill under the address) navigate to the branch coordinates, else open the owner Google Maps link, else search the gym name with the address; with none of these they are hidden. The editor has a **Location and directions** section: one row per branch (name, address, a state tag: Exact location set / Google Maps link set in success, Address search only in warning, Not set in error; "Test directions"; Set location or Change). Set location opens a sheet: "At the gym now?" with **Use my current location** (GPS; shows the coordinates, the accuracy and "Check on Google Maps"; a warning above 100 m; clear messages when permission is off or the browser cannot locate), "or", a **Google Maps link** field (Share › Copy link hint; only Google Maps links), Save location, and Remove location with a confirmation. It saves at once, like the photos. Members also get a **Directions to {branch}** row in the Profile hub.

**Owner › Gym page** (`/owner/gym-page`, nav after Gym profile, `PictureOutlined`). Header action **Preview** (a sheet with the same `GymWelcome` component, unsaved changes included). Sections: Photos (count of 6; tiles with the first marked Cover, caption on blur, move earlier/later, remove with a confirm, add with the logo's client checks; changes apply at once), Introduction (tagline 120, welcome message 500, about 2000), Facilities (checkbox grid of the 14), Opening hours (switch to show them; seven rows: Open checkbox, two time inputs, closing must be after opening; "Copy Monday to Tuesday–Saturday"), WhatsApp and links (WhatsApp number, Instagram username, https website), Offer (title, details, end date), Plans (switch "Show plan prices"). Sticky **Save gym page**; the unsaved-changes guard applies.

### 8.10 PulsePort welcome page on the platform QR (add-on W2, D43)

`/register-gym/:token` first shows PulsePort's own page (`?step=form` opens the form): PulseTrace hero "Run your gym on PulsePort" with a one-paragraph lead and, when a referral code is known, a success pill "Recommended by gym GYM0007"; "What your gym gets" (eight icon cards: QR joining, own welcome page, renewals that remind themselves, member app, Pulsy, branches and staff, reports, English and Hindi); "How joining works" (three numbered steps); the landing page's live plans; an FAQ accordion (what happens after registering, members don't pay, phones, health data privacy, languages); sticky **Register your gym**. The form gains an optional group "Referred by a gym?" with **Gym code** (prefilled from `?ref=` or the code the landing page remembered; `GYM0007` format). The Platform Admin's Add gym sheet has the same field. Every statement on the page describes a feature that exists.

### 8.11 Plan descriptions and benefits (R2, D47)

Both plan kinds can say what they include. **Subscription plans** (Platform Admin, `/platform/plans`) and **membership plans** (Gym Owner, `/owner/plans`) gain an optional short description (at most 200 characters) and up to 12 benefit lines (at most 80 characters each), e.g. "Locker", "Steam and sauna", "Priority support". The limits (branches, members, Pulse Buddy) stay structured fields; benefits are free text in the admin's language.

- **Editor** (`BenefitsField`, both plan sheets): one input per benefit with a 44 px remove button, **Add benefit** (disabled at 12, the label then says so), and **Quick add** chips with common items per kind (membership: locker, steam and sauna, personal trainer sessions, diet plan, group classes, towel service, parking, body composition check, free guest pass; subscription: priority support, gym welcome page, PDF welcome kits, renewal reminders, reports, bulk import, onboarding call, data export). A chip disappears once its text is in the list. On save, text is trimmed, blank lines are dropped and repeats are removed ignoring case (the backend does the same). The plan lists show "N benefits".
- **Shown**: landing pricing cards (and registration, which reuses them) and the owner's My subscription ("Includes") for subscription plans; under each plan on the gym welcome page and on the member's Membership page ("Includes", current plan only) for membership plans. Nothing renders for a plan without benefits.

### 8.12 Mobile pass (R2, 20 October 2026)

Every route of every role was checked at 360 px in Chromium and at 375 px in WebKit (iPhone) with a script that fails on any element wider than the screen. Fixed: the gym welcome page gallery (a flex row without its scroll container pushed the page to about 1,400 px with six photos; it is now a 2-column grid, first photo full width, 3 columns from sm); `.pp-scroll-x` moved from the platform stylesheet to the global one (it was missing outside the platform area); the shells clip horizontal overflow (`overflow-x: clip`, so sticky bars still work); member badge tiles no longer share the nav count-badge class (they collapsed into tiny bubbles over the title); opening-hours times get their own full-width line on phones; switches keep their size in stretched fields; long button labels wrap inside the button; counted textareas keep room for the count; the Platform top bar hides "PulsePort admin" below 576 px so the page title is readable; Inter loads as fixed weights (iOS Safari drew the variable range very thin).

### 8.13 Phase 7: growth features (M7.1–M7.12, D48–D55)

Every Phase 7 screen follows the R1/R2 style (cards on phones, sheets for forms, sticky action bar, 360 px, English and Hindi, light and dark) and sits behind a plan feature (D48, `FeatureGate`, section 9). Staff screens are shared by the Owner and Branch shells; Branch Admins see their own branch.

- **Plan features (M7.1)**: the Platform plan sheet has a feature picker; pricing cards and My subscription list the included features.
- **Enquiries (M7.2)** `/…/enquiries`: pipeline tabs (Due, Open, Trial, Joined, Lost, All), follow-up date, notes, trial, one-tap call and WhatsApp; **Convert** opens Add member prefilled. Dashboard tile "Follow-ups today".
- **Self check-in (M7.3)**: member scans the branch check-in QR (`/app/check-in/:token`); staff download the QR poster per branch; Attendance shows "At risk" members.
- **Freeze (M7.4)** on member detail: freeze sheet (7–90 days, reason), banner while frozen, history; the member sees "Frozen until".
- **Personal training (M7.5)** `/…/training`: trainers and PT packages (owner prices); on member detail sell a package and log sessions with a progress bar; the member sees sessions left.
- **Classes (M7.6)** `/…/classes`: this week (counts, waitlist) and the weekly schedule; roster sheet marks attended or no-show. Member `/app/classes`: book, waitlist, cancel until 2 hours before.
- **Workout and diet plans (M7.7)** `/…/fit-plans`: Workouts and Diets tabs; template editor with days of exercises (sets, reps, rest, note) or meals (time, one item per line). Member detail › Workout and diet plans: **Give plan** (template, start date, preview) and **End plan**. Member `/app/plan`: today's workout day opens first and is marked Today (days rotate from the start date); Workout and Diet switch when both exist.
- **Referrals (M7.8)** `/…/referrals`: totals (referred, approved, waiting, free days given), the owner's reward (0–60 free days per approved friend, 0 = off, the default) and the latest referrals with status tags. Member `/app/me/invite`: big invite code, **Send on WhatsApp**, Share, Copy link, friends shown as first name and initial with status; the join page keeps `?ref=` through the form.
- **Staff attendance and payroll (M7.9, D53)** `/…/staff-attendance`: staff list, check-in/out, leave days; owner payroll month with export.
- **Money (M7.10, D54)** `/owner/money`: collected per day and month, per branch, best-selling plans, dues coming up, comparison with last month, export.
- **WhatsApp reminders (M7.11, D50)**: one-tap `wa.me` messages from gym-editable templates; sends recorded.
- **Sync from phone (M7.12, D49, D55)** in member Settings: inside the Android app a switch; turning it on first explains what is read (steps, sleep, resting heart rate, active calories, exercise, weight) and that typed values are never replaced, then Android's Health Connect permission screen; shows the phone and "Last synced …", **Sync now**. In the browser it explains the Android app and offers **Stop syncing** for a registered phone. The day log marks phone values "From your phone" and shows resting heart rate and active calories.

## 9. System states and error mapping

| Backend signal | UI behaviour |
|---|---|
| `/health` > 3 s on app load | `WakingUpScreen`, retry with backoff (1 s, 2 s, 4 s, 8 s), after 30 s show "Still waking up. Check your connection or try again." + **Try again** |
| `TOKEN_EXPIRED` | Silent refresh, retry once; parallel requests queued; refresh calls serialised (also across tabs). If refresh fails → `/login` with toast "Your session ended. Log in again." |
| `TOKEN_INVALID` (401) | No refresh attempt for the failed call. Clear the in-memory token, try one silent refresh on the next navigation; if that fails → `/login`. The backend sends it when the token is malformed or revoked, and also when the account changed since sign-in (moved to another branch, password reset by the gym owner): show the API `message` as a toast, e.g. "Your branch has changed. Please sign in again." |
| `INVALID_CREDENTIALS` (401) | Never a session problem: inline form error only (login, reset code, current password) |
| `PASSWORD_CHANGE_REQUIRED` (403) | Redirect `/change-password`; only change-password, `/auth/me` and logout work until it is done |
| `PHONE_LOGIN_AMBIGUOUS` (400) | Inline on the login form: "This phone number is used by more than one account. Log in with your email." |
| `ACCOUNT_PENDING` | Redirect `/pending` |
| `ACCOUNT_REJECTED` / `GYM_REJECTED` | Redirect `/rejected`: "Your registration wasn't approved" + the API `message` as the reason + next step by role |
| `ACCOUNT_INACTIVE` | Redirect `/inactive?reason=account`: "Your account is inactive. Contact your gym." Can arrive in the middle of a session: disabling an account takes effect on the user's next request |
| `BRANCH_INACTIVE` | Redirect `/inactive?reason=branch`: "This branch is inactive. Contact your gym owner." Returned at login, at refresh and on any request (Branch Admins and Members of a deactivated branch, effective immediately) |
| `GYM_BLOCKED` / `GYM_ON_HOLD` / `GYM_PENDING_DELETION` | Redirect `/unavailable` with `reason` = `blocked`, `on-hold` or `pending-deletion` (8.1). `GYM_ON_HOLD` arrives on the first call after a successful login |
| `X-Gym-Status: GRACE` | Non-dismissible warning `StatusBanner` in the Owner and Branch shells with the role copy of 6.4. Members and the Platform Admin see nothing |
| `INVALID_STATUS_TRANSITION` (422) | Toast with the API `message` (e.g. "Branch is already INACTIVE", "Coverage has ended. Record a renewal first."); refresh the record |
| `FORBIDDEN` | In-shell `ErrorResult` 403 "You don't have access to this page." + **Go to your home** |
| `NOT_FOUND` | In-shell `ErrorResult` 404 for a page, or the inline message the screen defines (e.g. "This member doesn't exist or isn't in your branch."). Out-of-scope records are always 404, never 403 |
| `VALIDATION_ERROR` | Field errors from `fieldErrors[]` mapped to form fields (nested paths such as `owner.email`); focus and scroll to the first error; messages translated by field and constraint in Hindi mode. Without `fieldErrors`: toast with the API message |
| `DUPLICATE` (409) | Field-level error on the duplicated field |
| `PLAN_LIMIT_REACHED` (422) | Modal (bottom sheet on phone) with the API `message` (e.g. "Your plan allows 3 active branches. Upgrade your plan to add more.") + "Contact PulsePort to upgrade." (Branch Admin: "Contact the gym owner."). When it carries `fieldErrors` on a form field (platform plan and renewal forms), show it under that field instead |
| `FEATURE_NOT_IN_PLAN` (403) | Phase 7 feature not in the gym's subscription plan (D48). Staff screens are wrapped in `FeatureGate`, which shows the `UpgradeCard` ("Included in higher plans", Owner: "Contact PulsePort to upgrade", Branch Admin: "Ask the gym owner") instead of the screen; menu items stay visible. Member entries (Classes, My plan, Invite friends, Sync from phone) are hidden when `/auth/me` `planFeatures` lacks the feature |
| `CONSENT_REQUIRED` (422) | Member: open the consent sheet, retry the save after consent. Join page: highlight the consent checkbox |
| `AI_DISABLED` / `AI_LIMIT_REACHED` | Returned by `POST /me/buddy/chat` since M5.3 (13.2.17); handled by the Buddy chat states built in F6 (plan info card; limit state with quick log). `AI_LIMIT_REACHED` is a 429 without `Retry-After`: never treat it as `RATE_LIMITED` |
| `STORAGE_UNAVAILABLE` | 503 from the owner logo upload (13.2.20) when image storage is not configured or not answering: message under the logo control "Logo uploads are not available right now. Please try again later."; the old logo stays. Not a global error page |
| `RATE_LIMITED` (429) | Read the `Retry-After` header (seconds). Login: inline "Too many attempts. Try again in {n} minutes." Elsewhere: toast with the API `message`, either "Too many requests…" (a rate limit) or "The server is busy. Please try again in a few seconds." (overload guard). For GET requests, retry once automatically after `Retry-After` when it is 5 s or less; never auto-retry POST/PUT/PATCH/DELETE |
| `INTERNAL_ERROR` | Toast or `ErrorResult` "Something failed on our side. Try again. Ref: {requestId}" |
| Offline (`navigator.onLine` false) | Thin top bar "You're offline. Changes will need a connection to save." Disable Save buttons |

**Toasts:** AntD `message` in a polite live region (`role="status"`). Desktop: top-centre. Phone (all shells): bottom, 8 px above the bottom navigation or sticky action bar. Success 2.5 s, error stays 5 s and can be dismissed. Toasts pause while the tab is hidden. **Notifications (in-app)** use the notification page or drawer, never toasts.

---

## 10. Accessibility and quality floor

- WCAG 2.1 AA contrast (see 3.1 contrast rule) in light and dark mode, including placeholders, helper text, disabled-looking but enabled controls and focus rings. Never convey status by colour alone: `StatusTag` always has text; ring values always have numbers.
- Touch targets ≥ 44 × 44 px on touch devices for every role (3.3); ≥ 36 px only for dense admin tables with a fine pointer.
- Visible focus ring: 2 px `--pp-primary` outline, 2 px offset, via `:focus-visible` on every interactive element (do not remove AntD focus styles). Sticky top bars, bottom navigation and sticky action bars must never cover the focused element (`scroll-padding-top: 72px; scroll-padding-bottom: 152px` on phone).
- Semantics: buttons for actions, links for navigation (list cards are links, so they open in a new tab with modifier-click on desktop); no clickable `div`s. One `h1` per page (the page title), headings in order. A "Skip to content" link is the first focusable element in every shell.
- Icon-only buttons (bell, avatar, back, ⋯, close, show password) have an `aria-label` in the UI language; decorative icons are `aria-hidden`.
- Bottom sheets and modals: focus moves into the sheet on open, is trapped while open, returns to the trigger on close; Esc closes; the page behind is `inert`; `overscroll-behavior: contain`.
- Bottom navigation is a `nav` landmark with `aria-current="page"` on the active item; count badges have text alternatives ("4 pending approvals").
- All charts have a text summary (averages row) and an accessible table fallback via `aria-describedby`.
- Forms: labels always visible above the field (no placeholder-only fields), errors below the field and linked via `aria-describedby`, `aria-invalid` on errored fields; on submit, focus the first error. Required fields marked with text "(required)" or all-required forms say so once at the top.
- Async results (toasts, saved confirmations, import result) are announced through a polite live region.
- `prefers-reduced-motion` respected (section 5); `prefers-color-scheme` followed when the theme is System; `<meta name="theme-color">` matches `--pp-bg` per theme.
- Zoom is never disabled (no `maximum-scale` or `user-scalable=no`); layouts work at 200% text zoom.
- Hindi: test every screen with `hi.json`; no fixed-width buttons; allow labels to wrap to two lines in tables and cards; Devanagari line height +2 px (3.2).
- Performance: member route bundle < 250 KB gzipped (lazy-load admin areas and Recharts); fonts via `display=swap`, preconnect to Google Fonts; LCP < 2.5 s, INP < 200 ms and CLS < 0.1 on a Moto G-class device on 4G; lists over 50 visible rows are paginated (never render hundreds of cards).
- PWA: install prompt shown on Profile → Install app and once on Home after the 3rd visit (dismissible, not repeated for 30 days).

---

## 11. Visual QA checklist (per screen, part of Definition of Done)

- [ ] Designed and checked at 360 px first, then 768 px and 1440 px; no horizontal scroll at 360 px
- [ ] Correct shell and navigation for the role (6.4); nothing from "must never see" is visible
- [ ] Light and dark mode both checked; no hard-coded colours
- [ ] English and Hindi both checked; no clipped or overflowing text; long-name worst case checked (1.5)
- [ ] Loading skeleton, empty state, error state, permission/status state implemented
- [ ] Touch targets ≥ 44 px; sticky action bar and sheets clear of the safe area and the keyboard
- [ ] Copy follows section 4 and 1.5 (sentence case, action-named buttons, no "Submit", no em dash, "…" for loading)
- [ ] Status shown with `StatusTag`, display names from 4.4
- [ ] Pulse colour used only for member effort; Turmeric only for streaks/badges
- [ ] Destructive actions use `ConfirmDangerModal` or `ReasonModal`
- [ ] Keyboard navigation, visible focus, focus trapped and restored in sheets
- [ ] Motion uses the section 5 tokens and is removed under reduced motion
- [ ] Error codes handled per section 9 and the screen's own list in section 8
- [ ] Every endpoint the screen uses appears in Appendix A against this route

---

## 12. Design deliverables and priority (aligns with spec roadmap)

Every screen is delivered as a 360 px frame first, then 768 px and 1440 px.

| Priority | Phase | Screens to design first |
|---|---|---|
| P0 | 0 | Tokens, theme, logo, shells (Public, Platform, Owner, Branch, Member) at 360 / 768 / 1440, BottomNav, NavRail, MoreSheet, FilterSheet, StickyActionBar, ResponsiveSheet, ListCard, StatusTag, StatCard, DataTable, EmptyState, WakingUpScreen |
| P1 | MVP (F2-F4) | Public: login, change password, forgot/reset, set password, gym registration, member join, pending, rejected, inactive, unavailable, landing. Platform: dashboard, gym requests, gyms, gym detail, record renewal, renewals, subscription plans, workout types, audit log, settings. Owner: dashboard, branches and branch detail, branch admins, membership plans, gym profile, my subscription. Shared staff: approvals, members, member detail (overview, membership, activity), renew, renewals, bulk import, QR poster. Member: Home, Log, Progress, Buddy (coming soon), Profile hub, personal details, goals, membership, settings. All roles: notifications, account |
| P2 | Phase 5 (F6) | Buddy chat + proposal card + consent, streaks and badges, weekly recap, retention features, transfers (only after their endpoints exist) |
| P3 | Phase 6 (F7) | Reports, data export / deletion, gym branding slot (only after their endpoints exist) |

### Figma / file structure suggestion
`00 Foundations` (colour, type, spacing, motion, icons) → `01 Components` (shared, mobile navigation, member, admin) → `02 Public` → `03 Platform` → `04 Owner` → `05 Branch` → `06 Member` → `07 States` (errors, empty, loading, Hindi, dark). Each page holds the 360 px frame on the left and the wider frames to its right.

---

## 13. Backend API reference

This section describes the backend as implemented on `master` (up to milestone M5.5: backend MVP complete in M4.4, Phase 5 backend M5.1 to M5.5 complete; the Phase 5 screens are built in F6). It is written for frontend developers. Field names are the exact Java record/class field names (Jackson default camelCase). Where the code is ambiguous this is stated explicitly.

### 13.1 Conventions

#### 13.1.1 Base path, format and envelope

- Every endpoint is under `/api/v1`. The frontend calls the relative path `/api/v1/...` (Vercel rewrites to Render).
- Request and response bodies are JSON (`Content-Type: application/json`), except the file downloads listed in 13.2.
- Maximum request body: 1 MB (see 13.1.5).
- Timestamps (`Instant`) are ISO-8601 UTC strings, e.g. `"2026-10-11T04:30:00Z"` (fractional seconds may appear, e.g. `"2026-10-11T04:30:00.123456Z"`). Calendar dates (`LocalDate`) are `"yyyy-MM-dd"`, e.g. `"2026-10-11"`. Money (`BigDecimal`) is a JSON number, e.g. `999.00`. Enums are their upper-case names.
- Every JSON response, success or error, uses the envelope `ApiResponse`. **Exception:** `GET /api/v1/health` returns a bare object (see 13.2.1).

| Field | Type | Present |
|---|---|---|
| `success` | boolean | always |
| `data` | object / array / null | only when not null |
| `message` | string | only when set (most GET endpoints send none on success) |
| `errorCode` | string (see 13.1.6) | errors only |
| `fieldErrors` | array of `{ "field": string, "message": string }` | errors with field details only |
| `requestId` | string | always (same value as the `X-Request-Id` header) |

`NON_NULL` applies to the envelope only. Inside `data`, DTO fields that are null **are** serialised as `null` (no global Jackson inclusion setting is configured).

Success example (`POST /api/v1/owner/branches`, HTTP 201):

```json
{
  "success": true,
  "data": {
    "id": 12,
    "gymId": 7,
    "branchCode": "GYM0007-B02",
    "name": "Indiranagar",
    "address": "100 Feet Road, HAL 2nd Stage",
    "city": "Bengaluru",
    "phone": "9845012345",
    "status": "ACTIVE",
    "attendanceEnabled": false,
    "createdAt": "2026-10-11T04:30:00Z"
  },
  "message": "Branch created",
  "requestId": "3f9c1a7b2d4e"
}
```

Error example (Bean Validation failure, HTTP 400):

```json
{
  "success": false,
  "message": "Validation failed",
  "errorCode": "VALIDATION_ERROR",
  "fieldErrors": [
    { "field": "city", "message": "City is required" },
    { "field": "phone", "message": "Must be a 10-digit Indian mobile number" }
  ],
  "requestId": "3f9c1a7b2d4e"
}
```

Validation details:

- `fieldErrors[].field` is the property path. Nested objects use dot notation, e.g. `owner.email`, `firstBranch.city`.
- When a constraint has no custom message, the Hibernate Validator default English text is returned, e.g. `"size must be between 0 and 120"`, `"must not be null"`, `"must be greater than or equal to 1"`. The frontend should translate by field and constraint, not display these strings verbatim in Hindi mode.
- Malformed JSON or a wrong value type in the body (e.g. `"startDate": "11-10-2026"`, unknown enum value) returns `400 VALIDATION_ERROR`, message `"Request body is malformed or has an invalid value"`, **without** `fieldErrors`.
- A path or query parameter of the wrong type (e.g. `/gyms/abc`, `?status=FOO`) returns `400 VALIDATION_ERROR`, message `"Invalid value for parameter '<name>'"`, `fieldErrors: [{ "field": "<name>", "message": "Invalid value" }]`.
- An unsupported HTTP method returns HTTP **405** with `errorCode: "VALIDATION_ERROR"` (the HTTP status differs from the code's usual 400).
- An unknown path returns `404 NOT_FOUND` for an authenticated caller; an anonymous caller gets `401 TOKEN_INVALID` first (all unknown paths require authentication).
- Any unhandled server error returns `500 INTERNAL_ERROR`, message `"An unexpected internal error occurred"`. Quote the `requestId` when reporting it.

#### 13.1.2 Pagination

Paginated list endpoints accept Spring Data query parameters:

| Param | Meaning |
|---|---|
| `page` | zero-based page index, default `0` |
| `size` | page size, default `20` (per endpoint default noted below), maximum `100`. A larger value is **silently capped at 100**, not rejected. |
| `sort` | `field,asc` or `field,desc`; repeatable (`sort=name,asc&sort=id,desc`). |

`sort` names an **entity property**, not necessarily a response field. Unknown properties return `400 VALIDATION_ERROR`, message `"Cannot sort by '<field>'"`, `fieldErrors: [{ "field": "sort", "message": "Unknown property" }]`. Each list endpoint below lists the sortable fields.

`data` of a paginated endpoint is a `PageResponse`:

```json
{
  "items": [ ... ],
  "page": 0,
  "size": 20,
  "totalItems": 57,
  "totalPages": 3
}
```

`page` and `size` echo the effective (possibly capped) values.

#### 13.1.3 Authentication

**Access token**

- A signed JWT (HS256), valid for `JWT_ACCESS_TTL_MIN` minutes (default **15**).
- Returned in `data.accessToken` by login, refresh and change-password. Keep it **in memory only** (never localStorage/sessionStorage).
- Send it as `Authorization: Bearer <token>`.
- Claims (informational; prefer the `user` object from login or `/auth/me`): `sub` (user id), `role`, `gymId` (if any), `branchId` (if any), `mcp` (must-change-password flag), `iss = "pulseport"`, `iat`, `exp`. 30 seconds of clock skew is tolerated.
- Expired token: `401 TOKEN_EXPIRED` ("Access token expired"). Any other problem (bad signature, malformed, wrong issuer): `401 TOKEN_INVALID` ("Invalid access token"). No token on a protected endpoint: `401 TOKEN_INVALID` ("Authentication required").
- The Authorization header is **ignored completely** on `/api/v1/health`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `/auth/forgot-password`, `/auth/reset-password`, `/api/v1/public/**` and `/api/v1/internal/**`, so a stale token sent by a default Axios header cannot turn these calls into `TOKEN_EXPIRED`. It **is** checked on `/auth/me` and `/auth/change-password`.

**Refresh token cookie**

| Attribute | Value |
|---|---|
| Name | `refreshToken` (the backend also reads a cookie named `refresh_token` as a fallback; it only ever sets `refreshToken`) |
| Value | opaque random string (not a JWT); only its SHA-256 hash is stored |
| `HttpOnly` | yes |
| `Secure` | yes (always, also in development) |
| `SameSite` | `Lax` |
| `Path` | `/api/v1/auth` (the browser sends it only to `/api/v1/auth/*`) |
| `Max-Age` | `JWT_REFRESH_TTL_DAYS` × 86400 s (default 30 days = 2592000) |

Axios must use `withCredentials: true` if the API is ever called cross-origin; through the Vercel rewrite the call is same-origin.

**Flow**

1. `POST /auth/login` → `data.accessToken`, `data.user`, `data.mustChangePassword`; `Set-Cookie: refreshToken=...`.
2. On `401 TOKEN_EXPIRED` from any call: call `POST /auth/refresh` **once** (no body, cookie only), queue parallel requests, then retry them with the new token. Refresh **rotates** the cookie.
3. Refresh is single-use: presenting an already-rotated refresh token is treated as theft and **revokes every session of the user** (`401 TOKEN_INVALID`, "Refresh token was already revoked – all sessions terminated"). Two tabs or two parallel refresh calls with the same cookie therefore log the user out everywhere. Serialise refresh calls (also across tabs if possible).
4. On app start (page reload) the access token is gone: call `POST /auth/refresh`, then `GET /auth/me` to load the user (refresh returns only the token).
5. `POST /auth/logout` revokes the current refresh token and clears the cookie. The access token is stateless and stays technically valid until it expires; discard it client-side.
6. Any `TOKEN_INVALID` (from refresh or any other call) means: clear state and go to the login page.

**Must-change-password**

- `data.mustChangePassword = true` on login (Branch Admins created by an owner, or after an owner reset their password) puts the claim `mcp=true` into the access token.
- While `mcp=true`, only these endpoints are allowed: `POST /auth/change-password`, `GET /auth/me`, `POST /auth/logout` (plus all endpoints that ignore the bearer token: refresh, public, health). **Every other endpoint returns `403 PASSWORD_CHANGE_REQUIRED`.**
- A successful change-password returns a new access token with `mcp=false` and sets a new refresh cookie. A refresh while the flag is still set on the account returns a token that again has `mcp=true`.

**Account state is re-checked on every request** for gym users (Gym Owner, Branch Admin, Member), using a cache of at most 5 minutes that the backend evicts immediately on changes:

| Situation | Result on the next request |
|---|---|
| Account no longer `ACTIVE` (e.g. Branch Admin disabled) | `403 ACCOUNT_INACTIVE` |
| Account deleted | `401 TOKEN_INVALID` ("Account no longer exists") |
| User moved to another branch | `401 TOKEN_INVALID` ("Your branch has changed. Please sign in again.") |
| Password reset by owner (`mustChangePassword` now true but token has `mcp=false`) | `401 TOKEN_INVALID` ("Your password was reset. Please sign in again.") |
| Branch Admin or Member whose branch is `INACTIVE` | `403 BRANCH_INACTIVE` |

#### 13.1.4 Response headers the frontend must read

CORS exposes exactly these headers: `X-Request-Id`, `X-Gym-Status`, `Retry-After`. CORS allows the origins in `FRONTEND_ORIGIN` (comma-separated), methods GET/POST/PUT/PATCH/DELETE/OPTIONS, request headers `Authorization`, `Content-Type`, `X-Cron-Key`, `X-Request-Id`, `Accept`, credentials allowed, preflight cached 3600 s.

| Header | Meaning |
|---|---|
| `X-Request-Id` | Correlation id on every response (also in the body as `requestId`). The client may send its own `X-Request-Id` (max 64 characters); otherwise the server generates a 12-character hex id. Show it in error dialogs. |
| `X-Gym-Status: GRACE` | Added to every successful authenticated response of a gym user (owner, branch admin, member) whose gym is in `GRACE`. Show the renewal warning banner. Not sent for `ACTIVE`. |
| `Retry-After` | Seconds to wait, sent with every `429 RATE_LIMITED`. |

Gym status handling on every authenticated request of a gym user (in addition to the account checks above):

| Gym status | Result |
|---|---|
| `ACTIVE` | normal |
| `GRACE` | normal + `X-Gym-Status: GRACE` |
| `ON_HOLD` | `403 GYM_ON_HOLD` (login itself still succeeds) |
| `BLOCKED` | `403 GYM_BLOCKED` (login also refused) |
| `DELETION_SCHEDULED`, `DELETED`, gym missing | `403 GYM_PENDING_DELETION` (login also refused) |
| `PENDING` | `403 ACCOUNT_PENDING` (stale tokens only) |
| `REJECTED` | `403 GYM_REJECTED` (stale tokens only) |

This applies to **all** authenticated endpoints of gym users, including `GET /auth/me` and `POST /auth/change-password`. An owner of an `ON_HOLD` gym can log in, but the following `/auth/me` returns `403 GYM_ON_HOLD`; route to the public hold page directly from that error. `POST /auth/logout` and `POST /auth/refresh` ignore the bearer token and are not affected. Platform Admins are never subject to gym checks.

#### 13.1.5 Rate limits and overload answers

All of these return HTTP 429 with `errorCode: "RATE_LIMITED"` and a `Retry-After` header (seconds, minimum 1). Limits are in memory on the single instance and reset on restart.

| Limit | Scope | Value | Refill |
|---|---|---|---|
| Login per account | `POST /auth/login`, keyed on the lower-cased `identifier` (or `email`, then `phone`) from the body | **5 failed attempts per 15 min** | all 5 return together 15 min after the window started |
| Login per IP | `POST /auth/login` | **30 failed attempts per 15 min** | same |
| Forgot password | `POST /auth/forgot-password`, keyed on the lower-cased `email` | **3 per hour** | intervally |
| Public registration | `POST /api/v1/public/gym-registration/**` (and `/public/join/**`), per client IP | **5 per hour** | intervally |
| General API, signed in | every `/api/v1/**` call except health, per user | **120 per minute** (`API_RATE_LIMIT_PER_USER`) | gradual (greedy) |
| General API, anonymous | every `/api/v1/**` call except health, per client IP | **60 per minute** (`API_RATE_LIMIT_PER_IP`) | gradual (greedy) |

Notes:
- Login limits count **failed** attempts only: a successful login gives its slot back, so members on a gym's shared Wi-Fi are not locked out.
- The login, OTP and registration limits are checked before the general limit; a request consumes from both.
- Message for the limits above: `"Too many requests. Please try again later"`.

Overload protection (D24):

| Condition | Answer |
|---|---|
| More than **10** requests in progress (`MAX_CONCURRENT_REQUESTS`) and no slot frees up within **2 s** | `429 RATE_LIMITED`, `Retry-After: 5`, message `"The server is busy. Please try again in a few seconds."` |
| No free database connection within 5 s, or a query/transaction timeout (10 s query, 30 s transaction) | `429 RATE_LIMITED`, `Retry-After: 5`, same message |
| Request body larger than **1 MB** (1048576 bytes) by `Content-Length` | `400 VALIDATION_ERROR`, message `"Request body is too large (maximum 1024 KB)"` |
| Chunked body (no `Content-Length`) exceeding 1 MB | read fails; expected to surface as `400 VALIDATION_ERROR` "Request body is malformed or has an invalid value" (not explicitly handled) |

`GET /api/v1/health` is exempt from both the rate limits and the overload guard.

#### 13.1.6 Error codes

| `errorCode` | HTTP | Currently returned when |
|---|---|---|
| `INVALID_CREDENTIALS` | 401 | Login: missing identifier, unknown account or wrong password. Reset-password: no/expired/used OTP, wrong OTP, too many attempts. Change-password: wrong current password. Internal job: missing/wrong `X-Cron-Key`. **Not** a session problem: do not trigger refresh or logout on it. |
| `TOKEN_EXPIRED` | 401 | Access token past its expiry. Trigger the refresh flow. |
| `TOKEN_INVALID` | 401 | No/invalid access token on a protected endpoint; refresh cookie missing, unknown, expired or reused; account deleted, branch changed or password reset since the token was issued. Go to login. |
| `ACCOUNT_PENDING` | 403 | Login of a `PENDING` account (gym registration awaiting approval); request with a token of a `PENDING` gym. |
| `ACCOUNT_REJECTED` | 403 | Login of a `REJECTED` account. `message` is the rejection reason entered by the Platform Admin. |
| `ACCOUNT_INACTIVE` | 403 | Login or refresh of an `INACTIVE` account; any request after the account was disabled. |
| `GYM_BLOCKED` | 403 | Login or any request of a user whose gym is `BLOCKED`. |
| `GYM_ON_HOLD` | 403 | Any request of a user whose gym is `ON_HOLD` (login itself is allowed). |
| `GYM_PENDING_DELETION` | 403 | Login or any request when the gym is `DELETION_SCHEDULED`, `DELETED` or missing. |
| `BRANCH_INACTIVE` | 403 | Login, refresh or any request of a Branch Admin (or Member) whose branch is `INACTIVE`. |
| `FORBIDDEN` | 403 | Authenticated caller without the role for the URL area (e.g. Gym Owner calling `/platform/**`). |
| `NOT_FOUND` | 404 | Unknown id, or a resource outside the caller's tenant scope; invalid registration token; unknown path. |
| `VALIDATION_ERROR` | 400 (405 for wrong method) | Bean Validation, malformed body, bad parameter type, unknown sort field, body too large, business validation (unknown/inactive plan, inactive branch, overlapping start date, `from` after `to`, bad `format`, `days` out of range). |
| `DUPLICATE` | 409 | Email already registered (gym registration, Branch Admin); plan name already used. |
| `PLAN_LIMIT_REACHED` | 422 | Branch create/reactivate beyond the plan's `maxBranches` or without a current plan; recording a plan with fewer branches than the gym uses; lowering a plan's `maxBranches` below a gym's usage. |
| `CONSENT_REQUIRED` | 422 | Member join without consent; every member health write (`PUT /me/logs/daily/{date}`, workouts, weights) while `healthDataConsent` is false; `POST /me/buddy/chat` without the AI consent (`fieldErrors` on `aiConsent`, 13.2.17). |
| `AI_DISABLED` | 403 | `POST /me/buddy/chat` when the gym's plan does not include Pulse Buddy (M5.3, 13.2.17). |
| `AI_LIMIT_REACHED` | 429 | `POST /me/buddy/chat` when the member's daily message limit is used up (M5.3, 13.2.17). No `Retry-After`; not retried. |
| `RATE_LIMITED` | 429 | Rate limits and overload, see 13.1.5. Always with `Retry-After`. |
| `PASSWORD_CHANGE_REQUIRED` | 403 | Any endpoint other than change-password, me, logout while the token has `mcp=true`. Route to the change-password screen. |
| `PHONE_LOGIN_AMBIGUOUS` | 400 | Login by phone number when more than one account has that phone. Ask for the email instead. |
| `INVALID_STATUS_TRANSITION` | 422 | Gym status action not allowed from the current status; branch or Branch Admin already in the requested status; resetting the password of a disabled Branch Admin; recording a subscription for a gym that is not `ACTIVE`/`GRACE`/`ON_HOLD`/`BLOCKED`; activating a gym without coverage. |
| `GYM_REJECTED` | 403 | Login, or a request with a stale token, when the gym is `REJECTED`. (A rejected owner normally gets `ACCOUNT_REJECTED` first.) |
| `FEATURE_NOT_IN_PLAN` | 403 | Phase 7 endpoints when the gym's current subscription plan does not include the feature (`ENQUIRIES`, `SELF_CHECK_IN`, `FREEZE`, `PERSONAL_TRAINING`, `CLASSES`, `WORKOUT_PLANS`, `REFERRALS`, `STAFF_ATTENDANCE`, `MONEY_DASHBOARD`, `WHATSAPP_TOOLS`, `HEALTH_SYNC`; D48). |
| `INTERNAL_ERROR` | 500 | Unexpected server error. |

The frontend redirects `ACCOUNT_PENDING`, `GYM_BLOCKED`, `GYM_ON_HOLD`, `GYM_PENDING_DELETION` to public pages (project rules). `ACCOUNT_REJECTED`, `GYM_REJECTED`, `ACCOUNT_INACTIVE` and `BRANCH_INACTIVE` go to `/rejected` and `/inactive` (sections 8.1 and 9).

#### 13.1.7 Roles and URL areas

| Area | Allowed roles | Wrong role | No token |
|---|---|---|---|
| `/api/v1/health` | anyone | – | – |
| `/api/v1/auth/**` | anyone for login, refresh, logout, forgot-password, reset-password; any signed-in role for `me` and `change-password` | – | `401 TOKEN_INVALID` on `me` / `change-password` |
| `/api/v1/public/**` | anyone | – | – |
| `/api/v1/platform/**` | `PLATFORM_ADMIN` | `403 FORBIDDEN` | `401 TOKEN_INVALID` |
| `/api/v1/owner/**` | `GYM_OWNER` | `403 FORBIDDEN` | `401 TOKEN_INVALID` |
| `/api/v1/manage/**` | `GYM_OWNER`, `BRANCH_ADMIN` | `403 FORBIDDEN` | `401 TOKEN_INVALID` |
| `/api/v1/me/**` | `MEMBER` | `403 FORBIDDEN` | `401 TOKEN_INVALID` |
| `/api/v1/notifications/**` | any signed-in role (own notifications only) | – | `401 TOKEN_INVALID` |
| `/api/v1/internal/**` | caller with the `X-Cron-Key` secret (not the frontend) | – | `401 INVALID_CREDENTIALS` without a valid key |

The role check runs before request validation, so a caller without the role never sees validation errors. `MEMBER` uses `/auth/**`, `/api/v1/me/**` (members only) and `/api/v1/notifications/**` (every signed-in role).

Tenant scoping: the gym (and, for Branch Admins, the branch) always comes from the access token, never from the request. Lists are filtered centrally. A single resource of another gym (or, for a Branch Admin, another branch of the same gym) returns **`404 NOT_FOUND`, never 403**, exactly like a non-existent id. Filter parameters that point outside the caller's scope (e.g. `?branchId=` of another gym) simply return an empty list.

---

### 13.2 Endpoints

Endpoint count: 118 operations on 95 paths (`docs/openapi.json` additionally lists 4 test-only `/test/tenant-probe` operations that do not exist in a running server). Appendix A maps each MVP, M5.2 and M5.3 operation to a role and a screen.

Common sample data used below: gym "Iron Temple Fitness" (`GYM0007`), Bengaluru, Karnataka; owner Rahul Sharma; branches Koramangala (`GYM0007-B01`) and Indiranagar (`GYM0007-B02`); Branch Admin Priya Nair.

Shared enums:

| Enum | Values |
|---|---|
| `Role` | `PLATFORM_ADMIN`, `GYM_OWNER`, `BRANCH_ADMIN`, `MEMBER` |
| `GymStatus` | `PENDING`, `ACTIVE`, `REJECTED`, `GRACE`, `ON_HOLD`, `BLOCKED`, `DELETION_SCHEDULED`, `DELETED` |
| `BranchStatus` | `ACTIVE`, `INACTIVE` |
| `SubscriptionStatus` | `ACTIVE`, `EXPIRED`, `CANCELLED` |
| `BillingCycle` | `MONTHLY`, `YEARLY` |
| User `status` (string, not an enum type) | `PENDING`, `ACTIVE`, `REJECTED`, `INACTIVE` |
| `uiLanguage` | `en`, `hi` |

Subscription period rule (D11), used wherever a subscription is created: `endDate` = `startDate` + 1 month − 1 day (`MONTHLY`) or + 1 year − 1 day (`YEARLY`); `graceEndDate` = `endDate` + platform `gracePeriodDays` (default 7). Both end dates are inclusive.

Indian mobile pattern used by every `phone` field: `^[6-9]\d{9}$` (10 digits, starting 6–9, no `+91`, no spaces), message `"Must be a 10-digit Indian mobile number"`.

---

#### 13.2.1 Health

##### GET /api/v1/health

- Roles: anyone. No database access, not rate limited, not overload-guarded.
- Response (HTTP 200) — **not wrapped in the envelope**:

```json
{ "status": "UP" }
```

- Errors: none.

---

#### 13.2.2 Auth (`/api/v1/auth`)

Shared response object `UserSummaryDto`:

```json
{
  "id": 41,
  "userCode": null,
  "fullName": "Rahul Sharma",
  "email": "rahul.sharma@irontemple.in",
  "phone": "9876543210",
  "role": "GYM_OWNER",
  "gymId": 7,
  "branchId": null,
  "status": "ACTIVE",
  "uiLanguage": "en"
}
```

- `role`: `PLATFORM_ADMIN` | `GYM_OWNER` | `BRANCH_ADMIN` | `MEMBER`.
- `gymId`: null for `PLATFORM_ADMIN`. `branchId`: set for `BRANCH_ADMIN` (and members), null for owners and the platform admin.
- `userCode`: never set by any current flow (reserved for member codes such as `GYM0007-M0001`); expect null.
- `status`: `PENDING` | `ACTIVE` | `REJECTED` | `INACTIVE`. `uiLanguage`: `en` | `hi` (members change it with `PUT /me/settings`; no endpoint changes it for staff or the Platform Admin, see section 14).

##### POST /api/v1/auth/login

- Roles: anyone. Bearer token ignored.
- Body:

```json
{
  "identifier": "rahul.sharma@irontemple.in",
  "password": "Str0ngPass!"
}
```

| Field | Rules |
|---|---|
| `identifier` | optional string; email or 10-digit phone |
| `email` | optional string; alternative to `identifier` |
| `phone` | optional string; alternative to `identifier` |
| `password` | required, not blank ("Password is required") |

The first non-blank of `identifier`, `email`, `phone` is used (trimmed). There is no Bean Validation on the identifier: a missing identifier returns `401 INVALID_CREDENTIALS`, not a validation error.

- Identifier resolution: contains `@` → email (case-insensitive). Otherwise email first, then exact phone match. If several accounts share the phone: `PHONE_LOGIN_AMBIGUOUS` when the password matches one of them, otherwise `INVALID_CREDENTIALS` (a shared phone is never revealed to someone without a password).
- Response `data` (HTTP 200, message `"Login successful"`), plus `Set-Cookie: refreshToken=...`:

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiI0MSIsInJvbGUiOiJHWU1fT1dORVIiLCJtY3AiOmZhbHNlLCJpc3MiOiJwdWxzZXBvcnQifQ.signature",
  "user": { "...": "UserSummaryDto, see above" },
  "mustChangePassword": false
}
```

- Side effects: `lastLoginAt` updated; a new refresh token is created (other sessions stay valid). Not audited.
- Check order: credentials first, then account status, then gym status, then branch status (status is never revealed before the password is verified).
- Errors:
  - 400 `VALIDATION_ERROR` – `password` blank.
  - 400 `PHONE_LOGIN_AMBIGUOUS` – phone number shared by several accounts and the password matches one of them; ask for the email.
  - 401 `INVALID_CREDENTIALS` – no identifier, unknown account, or wrong password.
  - 403 `ACCOUNT_PENDING` – account `PENDING` (gym registration not yet approved).
  - 403 `ACCOUNT_REJECTED` – account `REJECTED`; `message` is the rejection reason.
  - 403 `ACCOUNT_INACTIVE` – account `INACTIVE` (or any unknown status).
  - 403 `GYM_BLOCKED` – gym `BLOCKED`.
  - 403 `GYM_REJECTED` – gym `REJECTED`.
  - 403 `GYM_PENDING_DELETION` – gym `DELETION_SCHEDULED`, `DELETED` or missing.
  - 403 `BRANCH_INACTIVE` – Branch Admin or Member whose branch is `INACTIVE`.
  - 429 `RATE_LIMITED` – 5 failed attempts / 15 min per identifier or 30 failed / 15 min per IP.
  - `ON_HOLD` and `GRACE` gyms may log in; the following requests are handled per 13.1.4.

##### POST /api/v1/auth/refresh

- Roles: anyone with a valid refresh cookie. No body. Bearer token ignored.
- Response `data` (HTTP 200, message `"Token refreshed successfully"`), plus a rotated `Set-Cookie: refreshToken=...`:

```json
{ "accessToken": "eyJhbGciOiJIUzI1NiJ9...." }
```

- The new access token carries the account's current role, gym, branch and must-change-password flag. The user object is not returned; call `GET /auth/me` if needed.
- Side effects: the presented refresh token is revoked and replaced (rotation). Gym status is **not** checked here; it is checked on the next normal request.
- Errors:
  - 401 `TOKEN_INVALID` – cookie missing ("Refresh token is missing"), unknown ("Refresh token not found"), expired ("Refresh token expired"), or already revoked ("Refresh token was already revoked – all sessions terminated"; this also revokes all other sessions of the user), or user deleted ("User not found").
  - 403 `ACCOUNT_INACTIVE` – account is no longer `ACTIVE` ("User account is not active").
  - 403 `BRANCH_INACTIVE` – Branch Admin or Member of an `INACTIVE` branch.
  - 429 `RATE_LIMITED` – general per-IP limit (60/min) applies, since the call is anonymous.

##### POST /api/v1/auth/logout

- Roles: anyone. No body. Bearer token ignored.
- Response: HTTP 200, no `data`, message `"Logged out successfully"`. The `Set-Cookie` clears `refreshToken` (`Max-Age=0`, same path and attributes).
- Side effects: revokes the presented refresh token if it exists. Always succeeds, even without a cookie or with an unknown cookie. Other sessions are not affected.
- Errors: only the generic ones (429, 500).

##### POST /api/v1/auth/forgot-password

- Roles: anyone. Bearer token ignored.
- Body:

```json
{ "email": "rahul.sharma@irontemple.in" }
```

| Field | Rules |
|---|---|
| `email` | required ("Email is required"), valid email ("Invalid email format") |

- Response: HTTP 200, no `data`, message `"If an account exists with this email, a password reset code has been sent."` – identical whether or not the account exists.
- Side effects (only if an account with this email exists, any status): all previous unused codes for the email are invalidated; a new 6-digit numeric code (100000–999999) is created, valid `OTP_TTL_MIN` minutes (default **10**), with at most `OTP_MAX_ATTEMPTS` wrong attempts (default **5**); it is emailed asynchronously. Not audited.
- Errors:
  - 400 `VALIDATION_ERROR` – missing or malformed email.
  - 429 `RATE_LIMITED` – more than 3 requests per hour for the same email.

##### POST /api/v1/auth/reset-password

- Roles: anyone. Bearer token ignored.
- Body:

```json
{
  "email": "rahul.sharma@irontemple.in",
  "otp": "482913",
  "newPassword": "NewStr0ngPass"
}
```

| Field | Rules |
|---|---|
| `email` | required ("Email is required"), valid email ("Invalid email format") |
| `otp` | required ("OTP is required"), exactly 6 characters ("OTP must be exactly 6 digits"); digits are not enforced by validation |
| `newPassword` | required ("New password is required"), 8 to 72 characters ("Password must be 8 to 72 characters") |

- Response: HTTP 200, no `data`, message `"Password reset successfully"`.
- Side effects: code marked used (single use); password changed; `mustChangePassword` cleared; **all refresh tokens of the user revoked** (every device must log in again). Not audited. A wrong code increments the attempt counter (the increment is committed).
- Errors (all `401 INVALID_CREDENTIALS`, distinguished by `message`):
  - "Invalid or expired reset code" – no unused code for this email.
  - "Too many failed attempts. Please request a new code" – attempt limit reached.
  - "Reset code has expired".
  - "Invalid reset code" – wrong code (counts as an attempt).
  - "User not found".
  - Plus 400 `VALIDATION_ERROR` for the body rules above.
- Not specifically rate limited (only the general 60/min per IP).

##### POST /api/v1/auth/set-password (M2.2)

- Roles: anyone. Bearer token ignored. Used by the page behind a single-use link emailed to accounts created without a password (bulk-imported members from M2.5, staff).
- Body:

```json
{
  "token": "3f9c2a7e5b1d4c6a8e0f2b4d6c8a0e2f4b6d8c0a2e4f6b8d0c2a4e6f8b0d2c4a",
  "password": "Fresh-Start-42"
}
```

| Field | Rules |
|---|---|
| `token` | required ("Token is required"), at most 128 characters; the 64-hex-character value from the link |
| `password` | required ("Password is required"), 8 to 72 characters ("Password must be 8 to 72 characters") |

- Response: HTTP 200, no `data`, message `"Password set. You can now log in."`
- Rules: a link is valid for **72 hours** and works **once**; issuing a new link for the same user retires every older unused link. Only a SHA-256 hash of the token is stored.
- Side effects: password set; `mustChangePassword` cleared; all refresh tokens of the user revoked; the user then logs in normally.
- Errors:
  - 400 `VALIDATION_ERROR` with `fieldErrors[0].field = "token"`, message "This link is invalid or has expired. Ask for a new one." – unknown, already used, retired or expired link. (Deliberately not `TOKEN_INVALID`, so the frontend does not treat it as an ended session.)
  - 400 `VALIDATION_ERROR` – body rules above.

##### POST /api/v1/auth/change-password

- Roles: any signed-in user. Allowed while `mcp=true`. Gym users are still subject to the gym/account checks of 13.1.3–13.1.4.
- Body:

```json
{
  "currentPassword": "Tq7mRk4pWz2a",
  "newPassword": "NewStr0ngPass"
}
```

| Field | Rules |
|---|---|
| `currentPassword` | required ("Current password is required") |
| `newPassword` | required ("New password is required"), 8 to 72 characters ("Password must be 8 to 72 characters"); may equal the current password (not checked) |

- Response `data` (HTTP 200, message `"Password changed successfully"`), plus a new `Set-Cookie: refreshToken=...`:

```json
{ "accessToken": "eyJhbGciOiJIUzI1NiJ9...." }
```

- Side effects: password changed; `mustChangePassword` cleared; **all refresh tokens revoked** (other devices are logged out at their next refresh; their current access tokens keep working until they expire); a new refresh token is issued for this session; the new access token has `mcp=false`. Replace the in-memory token. Not audited.
- Errors:
  - 400 `VALIDATION_ERROR` – body rules.
  - 401 `INVALID_CREDENTIALS` – "Current password is incorrect". Show as a form error; it does not mean the session ended.
  - 401 `TOKEN_EXPIRED` / `TOKEN_INVALID` – access token problems.
  - 403 gym/account codes per 13.1.4.
  - 404 `NOT_FOUND` – user no longer exists (normally preceded by `TOKEN_INVALID`).

##### GET /api/v1/auth/me

- Roles: any signed-in user. Allowed while `mcp=true`.
- Response `data`: `UserSummaryDto` (see top of 13.2.2). No message.
- Errors:
  - 401 `TOKEN_EXPIRED` / `TOKEN_INVALID`.
  - 403 gym/account codes per 13.1.4 (e.g. `GYM_ON_HOLD` for an owner of a held gym).
  - 404 `NOT_FOUND` – user no longer exists.

---

#### 13.2.3 Public (`/api/v1/public`)

No authentication; the bearer token is ignored.

##### GET /api/v1/public/gym-registration/{token}

- Purpose: validate the link from the fixed platform QR (`{PUBLIC_BASE_URL}/register-gym/{token}`) before showing the form.
- Path: `token` – the platform gym registration token.
- Response `data` (HTTP 200):

```json
{ "valid": true }
```

- Errors:
  - 404 `NOT_FOUND` – "Registration link is invalid" (unknown or blank token). `valid: false` is never returned.
  - 429 `RATE_LIMITED` – general per-IP limit (60/min).

##### POST /api/v1/public/gym-registration/{token}

- Purpose: register a gym, its first branch and the owner account.
- Path: `token` – as above.
- Body:

```json
{
  "gym": {
    "name": "Iron Temple Fitness",
    "address": "4th Block, 80 Feet Road",
    "city": "Bengaluru",
    "state": "Karnataka"
  },
  "firstBranch": {
    "name": "Koramangala",
    "address": "4th Block, 80 Feet Road, Koramangala",
    "city": "Bengaluru",
    "phone": "9876543210"
  },
  "owner": {
    "fullName": "Rahul Sharma",
    "email": "rahul.sharma@irontemple.in",
    "phone": "9876543210",
    "password": "Str0ngPass!"
  }
}
```

| Field | Rules |
|---|---|
| `gym` | required ("Gym details are required") |
| `gym.name` | required ("Gym name is required"), max 120 |
| `gym.address` | optional, max 255 |
| `gym.city` | required ("City is required"), max 100 |
| `gym.state` | required ("State is required"), max 100 |
| `firstBranch` | required ("First branch details are required") |
| `firstBranch.name` | required ("Branch name is required"), max 120 |
| `firstBranch.address` | optional, max 255 |
| `firstBranch.city` | required ("City is required"), max 100 |
| `firstBranch.phone` | optional, Indian mobile pattern; defaults to `owner.phone` when omitted |
| `owner` | required ("Owner details are required") |
| `owner.fullName` | required ("Full name is required"), 2–120 characters |
| `owner.email` | required ("Email is required"), valid email ("Invalid email format"), max 160 |
| `owner.phone` | required ("Phone is required"), Indian mobile pattern |
| `owner.password` | required ("Password is required"), 8–72 characters ("Password must be 8 to 72 characters") |

- Response `data` (HTTP **201**, message `"Registration submitted. You will receive an email once it is approved."`):

```json
{
  "gymName": "Iron Temple Fitness",
  "status": "PENDING"
}
```

- Side effects (one transaction): gym created `PENDING` with no gym code (gym `email`/`phone` = owner email/phone, timezone `Asia/Kolkata`); first branch created `INACTIVE` with no branch code and a fixed member QR token; owner account created `PENDING` (email stored lower-case). Codes are issued on approval. No email is sent and nothing is audited at this point. The owner cannot log in until approval (`ACCOUNT_PENDING`).
- Errors:
  - 400 `VALIDATION_ERROR` – body rules (field paths such as `gym.name`, `owner.email`).
  - 404 `NOT_FOUND` – "Registration link is invalid".
  - 409 `DUPLICATE` – "An account with this email already exists", `fieldErrors: [{ "field": "owner.email", "message": "Email is already registered" }]` (email unique across all users, case-insensitive).
  - 429 `RATE_LIMITED` – more than 5 registrations per hour from the same IP.

##### GET /api/v1/public/subscription-plans

- Purpose: plans for the landing page.
- Response `data`: array (not paginated) of **active** plans, sorted by `price` ascending:

```json
[
  {
    "id": 1,
    "name": "Starter Monthly",
    "billingCycle": "MONTHLY",
    "price": 999.00,
    "maxBranches": 1,
    "maxMembers": 200,
    "aiBuddyEnabled": false,
    "aiDailyLimitPerMember": 0
  },
  {
    "id": 3,
    "name": "Growth Yearly",
    "billingCycle": "YEARLY",
    "price": 19999.00,
    "maxBranches": 3,
    "maxMembers": null,
    "aiBuddyEnabled": true,
    "aiDailyLimitPerMember": 20
  }
]
```

- `maxMembers: null` means unlimited.
- Errors: only generic ones (429, 500).

---

##### GET /api/v1/public/join/{branchQrToken} (M2.3)

- Roles: anyone. Header of the member join page opened from a branch QR.
- Response `data`:

```json
{
  "gymName": "Iron Temple",
  "branchName": "Koramangala",
  "branchCity": "Bengaluru",
  "acceptingRegistrations": true,
  "unavailableReason": null
}
```

- `acceptingRegistrations` is false when the branch is `INACTIVE` (`unavailableReason: "BRANCH_INACTIVE"`) or the gym is not `ACTIVE`/`GRACE` (`"GYM_UNAVAILABLE"`); do not show the form then. `branchCity` may be null.
- Errors: 404 `NOT_FOUND` – unknown token ("This join link is not valid. Ask the gym for the current QR poster.").

##### POST /api/v1/public/join/{branchQrToken} (M2.3)

- Roles: anyone. HTTP 201, message `"Registration received. You can log in once the gym approves it."`
- Body:

```json
{
  "fullName": "Rahul Sharma",
  "email": "rahul.sharma@example.com",
  "phone": "9876543210",
  "password": "Str0ngPass!",
  "gender": "MALE",
  "dateOfBirth": "1995-04-12",
  "healthDataConsent": true
}
```

| Field | Rules |
|---|---|
| `fullName` | required, 2 to 120 characters |
| `email` | required, valid email, at most 160 characters; stored lower-case; must not belong to any existing account |
| `phone` | required, 10-digit Indian mobile (`^[6-9]\d{9}$`); may be shared with other accounts (family members) |
| `password` | required, 8 to 72 characters |
| `gender` | optional, `MALE` \| `FEMALE` \| `OTHER` |
| `dateOfBirth` | optional ISO date in the past |
| `healthDataConsent` | required; must be `true` (D17) |

- Response `data`: `{ "memberId": 118, "status": "PENDING", "gymName": "Iron Temple", "branchName": "Koramangala" }`
- Side effects: a `MEMBER` account (`PENDING`, no member code yet, BR-07) and its member profile with `healthDataConsent: true` and `consentAt` set. Logging in before approval returns `ACCOUNT_PENDING`. Not audited (no staff action).
- Errors:
  - 400 `VALIDATION_ERROR` – body rules.
  - 403 `BRANCH_INACTIVE` – the branch is not taking registrations.
  - 403 `GYM_ON_HOLD` / `GYM_BLOCKED` / `GYM_PENDING_DELETION` – the gym is not `ACTIVE`/`GRACE`.
  - 404 `NOT_FOUND` – unknown token.
  - 409 `DUPLICATE` – email already registered (`fieldErrors[0].field = "email"`).
  - 422 `CONSENT_REQUIRED` – `healthDataConsent` is false (`fieldErrors[0].field = "healthDataConsent"`).
  - 429 `RATE_LIMITED` – 5 registrations per hour per client IP (D7).

#### 13.2.4 Platform Admin (`/api/v1/platform`)

All endpoints: role `PLATFORM_ADMIN` only (`403 FORBIDDEN` for other roles, `401 TOKEN_INVALID` without token). No tenant filter applies. While `mcp=true`, `403 PASSWORD_CHANGE_REQUIRED`.

Audit action codes that can currently appear in the audit log (useful for the `action` filter): `GYM_APPROVED`, `GYM_REJECTED`, `GYM_ON_HOLD`, `GYM_BLOCKED`, `GYM_ACTIVATED`, `GYM_RENEWED`, `GYM_GRACE_STARTED`, `GYM_AUTO_BLOCKED`, `SUBSCRIPTION_RECORDED`, `SUBSCRIPTIONS_EXPIRED`, `GYMS_WITHOUT_SUBSCRIPTION`, `PLAN_CREATED`, `PLAN_UPDATED`, `PLAN_STATUS_CHANGED`, `SETTINGS_UPDATED`, `GYM_PROFILE_UPDATED`, `BRANCH_CREATED`, `BRANCH_UPDATED`, `BRANCH_STATUS_CHANGED`, `BRANCH_SETTINGS_UPDATED`, `BRANCH_ADMIN_CREATED`, `BRANCH_ADMIN_UPDATED`, `BRANCH_ADMIN_STATUS_CHANGED`, `BRANCH_ADMIN_PASSWORD_RESET`. (`GYM_DELETION_SCHEDULED`, `GYM_DELETION_CANCELLED`, `GYM_DELETED` are defined but no endpoint triggers them yet.)

##### GET /api/v1/platform/dashboard

- Response `data`:

```json
{
  "gymsByStatus": {
    "PENDING": 3,
    "ACTIVE": 42,
    "REJECTED": 2,
    "GRACE": 4,
    "ON_HOLD": 1,
    "BLOCKED": 2,
    "DELETION_SCHEDULED": 0,
    "DELETED": 0
  },
  "totalGyms": 52,
  "pendingRequests": 3,
  "revenue": {
    "thisMonth": 45980.00,
    "thisYear": 512340.00,
    "currency": "INR"
  },
  "renewalsDueIn15Days": 6,
  "asOf": "2026-10-11"
}
```

- `gymsByStatus` always contains every `GymStatus` key, zero counts included. `totalGyms` excludes `DELETED` and `REJECTED`. `revenue` sums `amountPaid` of non-cancelled subscriptions **recorded** (by `createdAt`) in the current calendar month/year, India time. `renewalsDueIn15Days` uses the same rule as `GET /platform/renewals-due?days=15`. `asOf` is today in Asia/Kolkata.
- From M4.3 the response also has `inactiveGyms` (count of `ACTIVE`/`GRACE` gyms where nobody — owner, staff or member — logged in during the last 14 days) and `inactiveGymList`: up to 10 of them, longest inactive first, e.g. `[ { "id": 12, "gymCode": "GYM0012", "name": "Shakti Fitness", "lastLoginAt": null } ]` (`lastLoginAt` null = never).
- From M6.1 the response also has `activeMembers` (ACTIVE members across all gyms except DELETED and REJECTED), `revenueByMonth` (12 entries, oldest first, the current month last, zero months included: `[ { "month": "2026-10", "amount": 45980.00 } ]`, same recording rule as `revenue`; pricing is per gym, D37) and `aiUsage`: `{ "today": 28, "globalDailyCap": 200, "last30Days": 4310, "membersLast30Days": 87 }` (`today` counts member chat replies, Staff Pulsy answers (M6.5) and weekly recaps, the figure the cap uses; `last30Days` and `membersLast30Days` count chat replies from today back 29 days).
- Errors: generic only.

##### GET /api/v1/platform/ai-usage

- M6.1. Query: `from`, `to` (optional ISO dates; default `to` = today in Asia/Kolkata, `from` = `to` − 29 days), `gymId` (optional).
- Response `data`:

```json
{
  "from": "2026-09-14",
  "to": "2026-10-13",
  "gymId": null,
  "globalDailyCap": 200,
  "totals": { "requests": 188, "tokens": 26320, "members": 9, "gyms": 2 },
  "days": [ { "date": "2026-09-14", "requests": 0, "tokens": 0 } ],
  "gyms": [ { "gymId": 7, "gymCode": "GYM0007", "name": "Iron Temple Fitness", "status": "ACTIVE", "requests": 147, "tokens": 20580, "members": 7, "lastUsedOn": "2026-10-13" } ]
}
```

- `requests` are successful Pulse Buddy chat replies (`ai_usage_daily`); weekly recaps count only toward the daily cap. `days` has one entry per day of the range, zero days included, oldest first; dates are as stored (gym time zone). `gyms` lists gyms with usage in the range, most requests first.
- Errors: 400 `VALIDATION_ERROR` with a field error on `to` (end before start; range over 92 days); 404 `NOT_FOUND` (unknown `gymId`).

##### GET /api/v1/platform/gyms

- Query: `status` (optional `GymStatus`; invalid value → 400), `city` (optional, exact match, case-insensitive), `search` (optional, case-insensitive substring of name, owner name, email or gym code; substring of phone), `page`, `size` (default 20, max 100), `sort` (default `createdAt,desc`).
- Sortable fields (Gym entity): `id`, `gymCode`, `name`, `ownerName`, `email`, `phone`, `address`, `city`, `state`, `timezone`, `status`, `rejectionReason`, `createdAt`, `approvedAt`, `blockedAt`, `deletionScheduledAt`, `deletedAt`. Response-only fields `currentPlanName` and `paidUntil` are **not** sortable.
- Response `data`: `PageResponse` of:

```json
{
  "id": 7,
  "gymCode": "GYM0007",
  "name": "Iron Temple Fitness",
  "ownerName": "Rahul Sharma",
  "email": "rahul.sharma@irontemple.in",
  "phone": "9876543210",
  "city": "Bengaluru",
  "state": "Karnataka",
  "status": "ACTIVE",
  "currentPlanName": "Starter Monthly",
  "paidUntil": "2026-10-31",
  "createdAt": "2026-09-28T06:12:45Z",
  "approvedAt": "2026-10-01T05:00:00Z"
}
```

- `gymCode`, `approvedAt`, `currentPlanName`, `paidUntil` are null for gyms not yet approved (or without a subscription). `paidUntil` is the last covered day across all `ACTIVE` subscriptions (includes an early renewal). `currentPlanName` is the plan of the period covering today, or of the most recently ended one during grace.
- Errors: 400 `VALIDATION_ERROR` (bad `status`, unknown sort field).

##### GET /api/v1/platform/gyms/{gymId}

- Path: `gymId` (number).
- Response `data`:

```json
{
  "id": 7,
  "gymCode": "GYM0007",
  "name": "Iron Temple Fitness",
  "ownerName": "Rahul Sharma",
  "email": "rahul.sharma@irontemple.in",
  "phone": "9876543210",
  "address": "4th Block, 80 Feet Road",
  "city": "Bengaluru",
  "state": "Karnataka",
  "timezone": "Asia/Kolkata",
  "status": "ACTIVE",
  "rejectionReason": null,
  "createdAt": "2026-09-28T06:12:45Z",
  "approvedAt": "2026-10-01T05:00:00Z",
  "blockedAt": null,
  "deletionScheduledAt": null,
  "owner": {
    "id": 41,
    "fullName": "Rahul Sharma",
    "email": "rahul.sharma@irontemple.in",
    "phone": "9876543210",
    "status": "ACTIVE",
    "lastLoginAt": "2026-10-10T14:03:11Z"
  },
  "branches": [
    {
      "id": 11,
      "branchCode": "GYM0007-B01",
      "name": "Koramangala",
      "city": "Bengaluru",
      "phone": "9876543210",
      "status": "ACTIVE",
      "attendanceEnabled": false,
      "createdAt": "2026-09-28T06:12:45Z"
    }
  ],
  "usage": {
    "activeBranches": 1,
    "maxBranches": 1,
    "activeMembers": 0,
    "maxMembers": 200
  },
  "currentSubscription": {
    "id": 15,
    "gymId": 7,
    "planId": 1,
    "planName": "Starter Monthly",
    "billingCycle": "MONTHLY",
    "startDate": "2026-10-01",
    "endDate": "2026-10-31",
    "graceEndDate": "2026-11-07",
    "status": "ACTIVE",
    "amountPaid": 999.00,
    "paymentNote": "UPI ref 4521 8890 1123",
    "createdBy": 1,
    "createdAt": "2026-10-01T05:00:00Z"
  },
  "upcomingSubscription": null,
  "paidUntil": "2026-10-31"
}
```

- `owner` is null if no owner account exists. `branches` sorted by id. `usage.maxBranches`/`maxMembers` come from the current plan; null when there is no plan (`maxMembers` also null for unlimited). `currentSubscription` and `upcomingSubscription` have the `GymSubscriptionDto` shape (see subscription history); `upcomingSubscription` is the earliest `ACTIVE` period starting after today (early renewal).
- Errors: 404 `NOT_FOUND` – "Gym not found".

##### PATCH /api/v1/platform/gyms/{gymId}/approve

- Body:

```json
{
  "planId": 1,
  "startDate": "2026-10-01",
  "amountPaid": 999.00,
  "paymentNote": "UPI ref 4521 8890 1123"
}
```

| Field | Rules |
|---|---|
| `planId` | required ("Plan is required"); must be an existing, active plan |
| `startDate` | required ("Start date is required"), `yyyy-MM-dd`; any date accepted (past or future) |
| `amountPaid` | optional; ≥ 0.00 ("Amount cannot be negative"); at most 8 integer digits and 2 decimals ("Amount must have at most 8 digits and 2 decimals") |
| `paymentNote` | optional, max 500 |

- Response `data` (message `"Gym approved"`):

```json
{
  "id": 7,
  "gymCode": "GYM0007",
  "name": "Iron Temple Fitness",
  "status": "ACTIVE",
  "approvedAt": "2026-10-01T05:00:00Z",
  "rejectionReason": null,
  "firstBranchCode": "GYM0007-B01",
  "subscription": {
    "id": 15,
    "planId": 1,
    "planName": "Starter Monthly",
    "startDate": "2026-10-01",
    "endDate": "2026-10-31",
    "graceEndDate": "2026-11-07",
    "status": "ACTIVE"
  }
}
```

- Side effects (all or nothing): gym code `GYMnnnn` issued; first branch gets code `GYMnnnn-B01` and becomes `ACTIVE`; owner account becomes `ACTIVE`; gym `PENDING → ACTIVE`, `approvedAt` set; first subscription created (`ACTIVE`, D11 dates, grace from current settings); audit `GYM_APPROVED` (details: from, to, gymCode, branchCode, planId, subscriptionId, startDate, endDate); approval email to the owner after commit.
- Errors:
  - 400 `VALIDATION_ERROR` – body rules; `planId` unknown ("Plan not found") or inactive ("Plan is inactive and cannot be assigned") with `fieldErrors[{field:"planId"}]`. The plan is checked before the gym.
  - 404 `NOT_FOUND` – "Gym not found".
  - 422 `INVALID_STATUS_TRANSITION` – gym not `PENDING` ("Cannot approve a gym that is ACTIVE").

##### PATCH /api/v1/platform/gyms/{gymId}/reject

- Body (`ReasonRequest`):

```json
{ "reason": "Gym address could not be verified. Please register again with a valid address." }
```

| Field | Rules |
|---|---|
| `reason` | required ("Reason is required"), max 500; trimmed; shown to the owner |

- Response `data` (message `"Gym rejected"`):

```json
{
  "id": 9,
  "gymCode": null,
  "name": "FitZone Gym",
  "status": "REJECTED",
  "approvedAt": null,
  "rejectionReason": "Gym address could not be verified. Please register again with a valid address.",
  "firstBranchCode": null,
  "subscription": null
}
```

- Side effects: gym `PENDING → REJECTED` with `rejectionReason`; owner account `REJECTED` with the same reason (login then returns `ACCOUNT_REJECTED` with the reason as message); audit `GYM_REJECTED`; rejection email after commit.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`; 422 `INVALID_STATUS_TRANSITION` – gym not `PENDING` ("Cannot reject a gym that is ACTIVE").

##### PATCH /api/v1/platform/gyms/{gymId}/hold

- Body: `ReasonRequest` (`reason` required, max 500).
- Allowed from `ACTIVE` or `GRACE` → `ON_HOLD`.
- Response `data` (`GymStatusResponse`, message `"Gym put on hold"`):

```json
{
  "id": 7,
  "gymCode": "GYM0007",
  "name": "Iron Temple Fitness",
  "status": "ON_HOLD",
  "approvedAt": "2026-10-01T05:00:00Z",
  "blockedAt": null
}
```

- Side effects: audit `GYM_ON_HOLD` (details: from, to, reason). Effective immediately: the gym's users get `403 GYM_ON_HOLD` on their next request; they can still log in. No email. Sessions are not revoked.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`; 422 `INVALID_STATUS_TRANSITION` ("Cannot hold a gym that is BLOCKED").

##### PATCH /api/v1/platform/gyms/{gymId}/block

- Body: `ReasonRequest`.
- Allowed from `ACTIVE`, `GRACE` or `ON_HOLD` → `BLOCKED`; sets `blockedAt`.
- Response `data`: `GymStatusResponse` (as above, `status: "BLOCKED"`, `blockedAt` set), message `"Gym blocked"`.
- Side effects: audit `GYM_BLOCKED`. Users can no longer log in (`GYM_BLOCKED`) and every request returns `403 GYM_BLOCKED`. Data is kept.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`; 422 `INVALID_STATUS_TRANSITION` ("Cannot block a gym that is PENDING").

##### PATCH /api/v1/platform/gyms/{gymId}/activate

- Body: optional (may be omitted entirely):

```json
{ "note": "Owner confirmed the dispute is resolved" }
```

| Field | Rules |
|---|---|
| `note` | optional, max 500; stored in the audit row as `reason` |

- Target status depends on coverage on today's date (gym time zone):
  - an `ACTIVE` subscription still covers today → `ACTIVE` (allowed from `GRACE`, `ON_HOLD`, `BLOCKED`);
  - otherwise, today is within a non-cancelled subscription's grace period → `GRACE` (allowed from `ON_HOLD`, `BLOCKED`);
  - otherwise → 422; a renewal must be recorded instead.
- Response `data`: `GymStatusResponse`, message `"Gym activated"`. `blockedAt` is not cleared.
- Side effects: audit `GYM_ACTIVATED`. Immediate effect for the gym's users.
- Errors:
  - 400 `VALIDATION_ERROR` – `note` too long.
  - 404 `NOT_FOUND` – "Gym not found".
  - 422 `INVALID_STATUS_TRANSITION` – "Cannot activate a gym that is PENDING" (or REJECTED, DELETION_SCHEDULED, DELETED); "Coverage has ended. Record a renewal first."; "Gym is already ACTIVE" / "Gym is already GRACE".

##### GET /api/v1/platform/gyms/{gymId}/subscriptions

- Query: `page`, `size` (default 20, max 100), `sort` (default `startDate,desc` then `id,desc`).
- Sortable fields (GymSubscription entity): `id`, `gymId`, `planId`, `startDate`, `endDate`, `graceEndDate`, `status`, `amountPaid`, `paymentNote`, `createdBy`, `createdAt`.
- Response `data`: `PageResponse` of `GymSubscriptionDto`:

```json
{
  "id": 15,
  "gymId": 7,
  "planId": 1,
  "planName": "Starter Monthly",
  "billingCycle": "MONTHLY",
  "startDate": "2026-10-01",
  "endDate": "2026-10-31",
  "graceEndDate": "2026-11-07",
  "status": "ACTIVE",
  "amountPaid": 999.00,
  "paymentNote": "UPI ref 4521 8890 1123",
  "createdBy": 1,
  "createdAt": "2026-10-01T05:00:00Z"
}
```

- `status`: `ACTIVE` | `EXPIRED` | `CANCELLED`. `amountPaid` and `paymentNote` may be null. `createdBy` is the Platform Admin user id.
- Errors: 404 `NOT_FOUND` – "Gym not found"; 400 unknown sort field.

##### POST /api/v1/platform/gyms/{gymId}/subscriptions

- Purpose: record a renewal or plan change paid offline.
- Body:

```json
{
  "planId": 1,
  "startDate": null,
  "amountPaid": 999.00,
  "paymentNote": "Cash received at office, receipt 0098"
}
```

| Field | Rules |
|---|---|
| `planId` | required ("Plan is required"); existing and active |
| `startDate` | optional `yyyy-MM-dd`; if given and the gym has an `ACTIVE` subscription, must be **after** that subscription's `endDate` |
| `amountPaid` | **required** ("Amount paid is required"), ≥ 0.00, max 8 integer digits + 2 decimals |
| `paymentNote` | optional, max 500 |

- Start date when omitted: the day after the latest `ACTIVE` subscription's `endDate` if today is still on or before its `graceEndDate` (early/on-time renewal), otherwise today.
- Response `data` (HTTP **201**, message `"Subscription recorded"`):

```json
{
  "subscription": {
    "id": 22,
    "gymId": 7,
    "planId": 1,
    "planName": "Starter Monthly",
    "billingCycle": "MONTHLY",
    "startDate": "2026-11-01",
    "endDate": "2026-11-30",
    "graceEndDate": "2026-12-07",
    "status": "ACTIVE",
    "amountPaid": 999.00,
    "paymentNote": "Cash received at office, receipt 0098",
    "createdBy": 1,
    "createdAt": "2026-10-11T04:30:00Z"
  },
  "gymStatus": "ACTIVE"
}
```

- Side effects: new `ACTIVE` subscription; if the gym was `GRACE`, `ON_HOLD` or `BLOCKED` it becomes `ACTIVE` immediately (audit `GYM_RENEWED`) – note this also lifts a manual hold; audit `SUBSCRIPTION_RECORDED` (details: planId, startDate, endDate, amountPaid). No email.
- Check order: gym exists → gym status → plan → branch limit → start date.
- Errors:
  - 400 `VALIDATION_ERROR` – body rules; plan unknown/inactive (`fieldErrors` `planId`); start date overlaps ("Start date must be after the current subscription end date 2026-10-31", `fieldErrors` `startDate`: "Overlaps the current subscription").
  - 404 `NOT_FOUND` – "Gym not found".
  - 422 `INVALID_STATUS_TRANSITION` – gym is `PENDING`, `REJECTED`, `DELETION_SCHEDULED` or `DELETED` ("Cannot record a subscription for a gym that is PENDING").
  - 422 `PLAN_LIMIT_REACHED` – plan's `maxBranches` below the gym's active branches ("The gym has 3 active branches but this plan allows 1. ...", `fieldErrors` `planId`).

##### GET /api/v1/platform/renewals-due

- Query: `days` (integer 1–90, default 15), `page`, `size` (default 20, max 100). **`sort` is ignored**; results are always soonest `endDate` first.
- Lists gyms in `ACTIVE`, `GRACE` or `ON_HOLD` whose latest `ACTIVE` subscription ends on or before today + `days` (gyms that have already renewed are excluded; `BLOCKED` gyms are not listed).
- Response `data`: `PageResponse` of:

```json
{
  "gymId": 7,
  "gymCode": "GYM0007",
  "gymName": "Iron Temple Fitness",
  "ownerName": "Rahul Sharma",
  "email": "rahul.sharma@irontemple.in",
  "phone": "9876543210",
  "gymStatus": "ACTIVE",
  "planId": 1,
  "planName": "Starter Monthly",
  "endDate": "2026-10-31",
  "graceEndDate": "2026-11-07",
  "daysLeft": 20
}
```

- `daysLeft` = days from today (Asia/Kolkata) to `endDate`; negative once the end date has passed (gym in grace).
- Errors: 400 `VALIDATION_ERROR` – `days` outside 1–90 (`fieldErrors` `days`: "Must be between 1 and 90") or not an integer.

##### GET /api/v1/platform/audit-logs

- Query: `gymId` (optional number), `action` (optional; exact match after trim and upper-casing, e.g. `gym_approved` matches `GYM_APPROVED`), `from` and `to` (optional `yyyy-MM-dd`, inclusive, India time), `page`, `size` (default 20, max 100), `sort` (default `createdAt,desc` then `id,desc`).
- Sortable fields (AuditLog entity): `id`, `createdAt`, `action`, `actorUserId`, `actorRole`, `gymId`, `targetType`, `targetId`.
- Response `data`: `PageResponse` of:

```json
{
  "id": 318,
  "createdAt": "2026-10-01T05:00:00Z",
  "action": "GYM_APPROVED",
  "actorUserId": 1,
  "actorRole": "PLATFORM_ADMIN",
  "actorName": "PulsePort Admin",
  "gymId": 7,
  "gymName": "Iron Temple Fitness",
  "targetType": "GYM",
  "targetId": 7,
  "details": {
    "from": "PENDING",
    "to": "ACTIVE",
    "gymCode": "GYM0007",
    "branchCode": "GYM0007-B01",
    "planId": 1,
    "subscriptionId": 15,
    "startDate": "2026-10-01",
    "endDate": "2026-10-31"
  }
}
```

- `actorRole` is a `Role` name or `SYSTEM` (daily job; then `actorUserId` and `actorName` are null). `gymId`/`gymName`, `targetType`, `targetId` and `details` may be null. `targetType` values in use: `GYM`, `GYM_SUBSCRIPTION`, `SUBSCRIPTION_PLAN`, `PLATFORM_SETTINGS`, `BRANCH`, `USER`, `BUDDY_TEMPLATE` (M5.2). `details` is free-form per action.
- Errors: 400 `VALIDATION_ERROR` – `from` after `to` (`fieldErrors` `from`: "Must not be after 'to'"), invalid date format, unknown sort field.

##### GET /api/v1/platform/settings

- Response `data`:

```json
{
  "gracePeriodDays": 7,
  "deletionRetentionDays": 90,
  "chatRetentionDays": 30,
  "registrationUrl": "https://app.pulseport.in/register-gym/9f2c4e...",
  "updatedAt": "2026-10-05T09:15:00Z"
}
```

- `registrationUrl` = `{PUBLIC_BASE_URL}/register-gym/{token}`; it is the URL encoded in the registration QR.
- Errors: generic only.

##### PUT /api/v1/platform/settings

- Body:

```json
{
  "gracePeriodDays": 7,
  "deletionRetentionDays": 90,
  "chatRetentionDays": 30
}
```

| Field | Rules (default messages) |
|---|---|
| `gracePeriodDays` | required, integer 0–30 |
| `deletionRetentionDays` | required, integer 30–365 |
| `chatRetentionDays` | required, integer 1–30 |

- Response `data`: settings object as in GET, message `"Settings updated"`.
- Side effects: audit `SETTINGS_UPDATED`. A new grace period applies only to subscriptions recorded afterwards; existing `graceEndDate`s are not recalculated.
- Errors: 400 `VALIDATION_ERROR`.

##### GET /api/v1/platform/settings/registration-qr

- Query: `format` = `png` (default) or `pdf` (case-insensitive).
- Response: binary file, not JSON.

| `format` | `Content-Type` | `Content-Disposition` |
|---|---|---|
| `png` | `image/png` (512 × 512 px, error correction M) | `attachment; filename="pulseport-gym-registration-qr.png"` |
| `pdf` | `application/pdf` (single A4 page, bilingual heading "Scan to register your gym" / Hindi, instructions in English) | `attachment; filename="pulseport-gym-registration-poster.pdf"` |

- The QR encodes `registrationUrl`.
- Errors (JSON envelope; request with `responseType: 'blob'` and parse on error): 400 `VALIDATION_ERROR` – other `format` ("format must be png or pdf", `fieldErrors` `format`: "Must be png or pdf").

##### GET /api/v1/platform/subscription-plans

- Query: `active` (optional `true`/`false`), `page`, `size` (default 20, max 100), `sort` (default `createdAt,desc`).
- Sortable fields (SubscriptionPlan entity): `id`, `name`, `billingCycle`, `price`, `maxBranches`, `maxMembers`, `aiBuddyEnabled`, `aiDailyLimitPerMember`, `isActive`, `createdAt`. Note: the response field is `active`, but the sort property is `isActive` (`sort=active` returns 400).
- Response `data`: `PageResponse` of `SubscriptionPlanDto`:

```json
{
  "id": 1,
  "name": "Starter Monthly",
  "billingCycle": "MONTHLY",
  "price": 999.00,
  "maxBranches": 1,
  "maxMembers": 200,
  "aiBuddyEnabled": false,
  "aiDailyLimitPerMember": 0,
  "active": true,
  "createdAt": "2026-09-01T06:00:00Z"
}
```

- Errors: 400 `VALIDATION_ERROR` (bad `active`, unknown sort field).

##### POST /api/v1/platform/subscription-plans

- Body (`SubscriptionPlanRequest`, also used by PUT):

```json
{
  "name": "Growth Yearly",
  "billingCycle": "YEARLY",
  "price": 19999.00,
  "maxBranches": 3,
  "maxMembers": null,
  "aiBuddyEnabled": true,
  "aiDailyLimitPerMember": 20
}
```

| Field | Rules |
|---|---|
| `name` | required ("Name is required"), max 80; trimmed; unique case-insensitive |
| `billingCycle` | required ("Billing cycle is required"); `MONTHLY` \| `YEARLY` |
| `price` | required ("Price is required"), ≥ 0.00 ("Price cannot be negative"), max 8 integer digits + 2 decimals |
| `maxBranches` | required ("Maximum branches is required"), integer 1–1000 |
| `maxMembers` | optional, integer 1–1000000; `null` = unlimited |
| `aiBuddyEnabled` | required ("AI Buddy flag is required"), boolean |
| `aiDailyLimitPerMember` | required ("AI daily limit is required"), integer 0–1000 |
| `description` | optional, at most 200 characters ("Description can be at most 200 characters"); blank is stored as null (D47) |
| `benefits` | optional array, at most 12 items ("Add at most 12 benefits"), each at most 80 characters ("Each benefit can be at most 80 characters"); trimmed, blanks dropped, repeats removed ignoring case; absent = empty list (D47) |

- Response `data`: `SubscriptionPlanDto` (HTTP **201**, message `"Plan created"`). New plans are active.
- Side effects: audit `PLAN_CREATED`.
- Errors: 400 `VALIDATION_ERROR`; 409 `DUPLICATE` – "A plan with this name already exists" (`fieldErrors` `name`: "Name is already used").

##### PUT /api/v1/platform/subscription-plans/{id}

- Body: as POST. Replaces every field.
- Changes apply to every gym on the plan (limits are read live). Existing subscription dates are not changed by a new `billingCycle`.
- Response `data`: `SubscriptionPlanDto`, message `"Plan updated"`.
- Side effects: audit `PLAN_UPDATED`.
- Errors:
  - 400 `VALIDATION_ERROR`.
  - 404 `NOT_FOUND` – "Plan not found".
  - 409 `DUPLICATE` – name used by another plan.
  - 422 `PLAN_LIMIT_REACHED` – `maxBranches` lowered below the active branch count of a gym currently on this plan ("A gym on this plan already has 2 active branches; the limit cannot go below that", `fieldErrors` `maxBranches`: "Below current usage"). Lowering `maxMembers` is not checked.

##### PATCH /api/v1/platform/subscription-plans/{id}/status

- Body:

```json
{ "active": false }
```

| Field | Rules |
|---|---|
| `active` | required ("Active flag is required"), boolean |

- Response `data`: `SubscriptionPlanDto`, message `"Plan activated"` or `"Plan deactivated"`.
- Side effects: audit `PLAN_STATUS_CHANGED`. Inactive plans disappear from the public list and cannot be assigned (approve/record → 400 on `planId`); existing subscriptions are unaffected. Setting the current value again is accepted (no error).
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND` – "Plan not found".

---

##### Workout types (M3.1)

The platform master list of workout types and MET values (spec Appendix A), used by members when logging workouts (Phase 3). `WorkoutTypeDto`: `{ "id": 5, "name": "Weight training (general)", "metValue": 5.0, "active": true }`.

##### GET /api/v1/platform/workout-types

- Roles: `PLATFORM_ADMIN`. All types, active and inactive, sorted by name. Response `data`: array of `WorkoutTypeDto` (not paginated).
- Seed: Walking (moderate) 3.5, Brisk walking 4.3, Running (8 km/h) 8.3, Treadmill jogging 7.0, Weight training (general) 5.0, Weight training (vigorous) 6.0, Circuit training / HIIT 8.0, Cardio machines (elliptical) 5.0, Rowing machine (moderate) 7.0, CrossFit style 8.0, Cycling (moderate) 6.8, Stationary bike (moderate) 6.8, Swimming (moderate) 5.8, Yoga 2.5, Pilates 3.0, Zumba / aerobic dance 6.5, Stretching 2.3, Skipping rope 11.8, Sports (badminton) 5.5, Other 4.0.

##### POST /api/v1/platform/workout-types

- Roles: `PLATFORM_ADMIN`. HTTP 201. Body: `{ "name": "Kettlebell", "metValue": 9.8, "active": true }`.

| Field | Rules |
|---|---|
| `name` | required, at most 60 characters, unique (case-insensitive) |
| `metValue` | required, 0.1 to 25, one decimal place |
| `active` | optional, default `true` |

- Audit `WORKOUT_TYPE_CREATED`. Errors: 400 `VALIDATION_ERROR`; 409 `DUPLICATE` (`name`).

##### PUT /api/v1/platform/workout-types/{id}

- Roles: `PLATFORM_ADMIN`. Same body; `active` null keeps the current value. Calories of workouts already saved are **not** recalculated (spec 8.4 stores them at save time).
- Audit `WORKOUT_TYPE_UPDATED`. Errors: 400; 404 `NOT_FOUND`; 409 `DUPLICATE`.

#### 13.2.5 Gym Owner (`/api/v1/owner`)

All endpoints: role `GYM_OWNER` only. The gym always comes from the token. Subject to the gym/account checks of 13.1.3–13.1.4 and `PASSWORD_CHANGE_REQUIRED`.

##### GET /api/v1/owner/gym

- Response `data` (`GymProfileDto`):

```json
{
  "id": 7,
  "gymCode": "GYM0007",
  "name": "Iron Temple Fitness",
  "ownerName": "Rahul Sharma",
  "email": "contact@irontemple.in",
  "phone": "9876543210",
  "address": "4th Block, 80 Feet Road",
  "city": "Bengaluru",
  "state": "Karnataka",
  "timezone": "Asia/Kolkata",
  "status": "ACTIVE",
  "approvedAt": "2026-10-01T05:00:00Z",
  "createdAt": "2026-09-28T06:12:45Z"
}
```

- `email`/`phone` are the gym's contact details, not the owner's sign-in email.
- Errors: 404 `NOT_FOUND` – "Gym not found" (not expected for a valid token).

##### PUT /api/v1/owner/gym

- Body (replaces every editable field):

```json
{
  "name": "Iron Temple Fitness",
  "ownerName": "Rahul Sharma",
  "email": "contact@irontemple.in",
  "phone": "9876543210",
  "address": "4th Block, 80 Feet Road",
  "city": "Bengaluru",
  "state": "Karnataka"
}
```

| Field | Rules |
|---|---|
| `name` | required ("Gym name is required"), max 120 |
| `ownerName` | required ("Owner name is required"), 2–120 |
| `email` | required ("Contact email is required"), valid email ("Invalid email format"), max 160; stored lower-case |
| `phone` | required ("Contact phone is required"), Indian mobile pattern |
| `address` | optional, max 255; blank → null |
| `city` | required ("City is required"), max 100 |
| `state` | required ("State is required"), max 100 |

- Gym code, status and timezone cannot be changed. The owner's sign-in email and user name are not changed.
- Response `data`: `GymProfileDto`, message `"Gym profile updated"`.
- Side effects: audit `GYM_PROFILE_UPDATED`.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`.

##### GET /api/v1/owner/subscription

- Response `data` (`OwnerSubscriptionDto`):

```json
{
  "gymCode": "GYM0007",
  "gymName": "Iron Temple Fitness",
  "gymStatus": "ACTIVE",
  "plan": {
    "name": "Starter Monthly",
    "billingCycle": "MONTHLY",
    "price": 999.00,
    "maxBranches": 1,
    "maxMembers": 200,
    "aiBuddyEnabled": false,
    "aiDailyLimitPerMember": 0
  },
  "current": {
    "id": 15,
    "planName": "Starter Monthly",
    "startDate": "2026-10-01",
    "endDate": "2026-10-31",
    "graceEndDate": "2026-11-07",
    "status": "ACTIVE",
    "daysLeft": 20,
    "amountPaid": 999.00,
    "paidOn": "2026-10-01"
  },
  "upcoming": null,
  "paidUntil": "2026-10-31",
  "usage": {
    "branchesUsed": 1,
    "branchesMax": 1,
    "membersUsed": 0,
    "membersMax": 200
  },
  "subscriptions": [
    {
      "id": 15,
      "planName": "Starter Monthly",
      "startDate": "2026-10-01",
      "endDate": "2026-10-31",
      "graceEndDate": "2026-11-07",
      "status": "ACTIVE",
      "daysLeft": 20,
      "amountPaid": 999.00,
      "paidOn": "2026-10-01"
    }
  ]
}
```

- `plan`: plan of `current`; null without a subscription. `current`: period covering today, or the most recently ended `ACTIVE` one during grace; null if none. `upcoming`: earliest future `ACTIVE` period (early renewal) or null. `daysLeft` is negative after `endDate`. `paidOn` is the date the payment was recorded (gym time zone). `subscriptions`: all periods of every status, newest start first (not paginated). Payment notes are never included. `usage.branchesMax`/`membersMax` are null without a plan; `membersMax` also null for unlimited.
- Errors: 404 `NOT_FOUND` – "Gym not found".

##### GET /api/v1/owner/branches

- Query: `status` (optional `ACTIVE` | `INACTIVE`), `page`, `size` (default 20, max 100), `sort` (default `id,asc`).
- Sortable fields (Branch entity): `id`, `gymId`, `branchCode`, `name`, `address`, `city`, `phone`, `status`, `attendanceEnabled`, `createdAt`.
- Response `data`: `PageResponse` of `BranchDto`:

```json
{
  "id": 11,
  "gymId": 7,
  "branchCode": "GYM0007-B01",
  "name": "Koramangala",
  "address": "4th Block, 80 Feet Road, Koramangala",
  "city": "Bengaluru",
  "phone": "9876543210",
  "status": "ACTIVE",
  "attendanceEnabled": false,
  "createdAt": "2026-09-28T06:12:45Z"
}
```

- Only branches of the caller's gym. The QR token is never returned; use the `/manage/branches/{id}/qr*` endpoints.
- Errors: 400 `VALIDATION_ERROR` (bad `status`, unknown sort field).

##### POST /api/v1/owner/branches

- Body (`BranchRequest`, also used by PUT):

```json
{
  "name": "Indiranagar",
  "address": "100 Feet Road, HAL 2nd Stage",
  "city": "Bengaluru",
  "phone": "9845012345"
}
```

| Field | Rules |
|---|---|
| `name` | required ("Branch name is required"), max 120 |
| `address` | optional, max 255; blank → null |
| `city` | required ("City is required"), max 100 |
| `phone` | optional, Indian mobile pattern; blank → null (not defaulted) |

- Response `data`: `BranchDto` (HTTP **201**, message `"Branch created"`).
- Side effects: branch code `GYMnnnn-Bnn` issued (next per-gym number); fixed member QR token generated; status `ACTIVE`; `attendanceEnabled` false; audit `BRANCH_CREATED`.
- Errors:
  - 400 `VALIDATION_ERROR`.
  - 422 `PLAN_LIMIT_REACHED` – gym already has `maxBranches` active branches ("Your plan allows 1 active branch. Upgrade your plan to add more.", `fieldErrors` `branches`: "Plan limit of 1 active branches reached"), or the gym has no current plan ("Your gym has no active subscription. Contact PulsePort to renew.", no `fieldErrors`).
  - 404 `NOT_FOUND` – "Gym not found" (not expected).

##### GET /api/v1/owner/branches/{id}

- Response `data`: `BranchDto`.
- Errors: 404 `NOT_FOUND` – "Branch not found" (unknown or another gym's branch).

##### PUT /api/v1/owner/branches/{id}

- Body: `BranchRequest` (as POST). Replaces name, address, city, phone. Works for inactive branches too.
- Response `data`: `BranchDto`, message `"Branch updated"`.
- Side effects: audit `BRANCH_UPDATED`.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`.

##### PATCH /api/v1/owner/branches/{id}/status

- Body:

```json
{ "status": "INACTIVE" }
```

| Field | Rules |
|---|---|
| `status` | required ("Status is required"); `ACTIVE` \| `INACTIVE` |

- Response `data`: `BranchDto`, message `"Branch status updated"`.
- Side effects: audit `BRANCH_STATUS_CHANGED`. Deactivating: the branch's Branch Admins and Members get `403 BRANCH_INACTIVE` on their next request and can neither log in nor refresh. Reactivating counts against the plan's branch limit. There is no rule preventing deactivation of the last active branch.
- Errors:
  - 400 `VALIDATION_ERROR`.
  - 404 `NOT_FOUND`.
  - 422 `INVALID_STATUS_TRANSITION` – "Branch is already ACTIVE" / "Branch is already INACTIVE".
  - 422 `PLAN_LIMIT_REACHED` – reactivation beyond the plan limit or without a plan (same messages as create).

##### PATCH /api/v1/owner/branches/{id}/settings

- Body:

```json
{ "attendanceEnabled": true }
```

| Field | Rules |
|---|---|
| `attendanceEnabled` | required ("attendanceEnabled is required"), boolean |

- Response `data`: `BranchDto`, message `"Branch settings updated"`. Setting the same value again is accepted.
- Side effects: audit `BRANCH_SETTINGS_UPDATED`.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`.

##### GET /api/v1/owner/branch-admins

- Query: `branchId` (optional number), `status` (optional `ACTIVE` | `INACTIVE`; any other value → 400), `page`, `size` (default 20, max 100), `sort` (default `id,asc`).
- Sortable fields (allow-list): `id`, `fullName`, `email`, `status`, `branchId`, `createdAt`, `lastLoginAt`. Any other field → 400 `VALIDATION_ERROR` on `sort`.
- Response `data`: `PageResponse` of `BranchAdminDto`:

```json
{
  "id": 52,
  "gymId": 7,
  "fullName": "Priya Nair",
  "email": "priya.nair@irontemple.in",
  "phone": "9123456780",
  "branchId": 11,
  "branchCode": "GYM0007-B01",
  "branchName": "Koramangala",
  "status": "ACTIVE",
  "mustChangePassword": true,
  "lastLoginAt": null,
  "createdAt": "2026-10-11T04:30:00Z"
}
```

- `status`: `ACTIVE` | `INACTIVE`. `mustChangePassword` true until the admin has replaced the temporary password. `phone`, `lastLoginAt` may be null.
- Errors: 400 `VALIDATION_ERROR`.

##### POST /api/v1/owner/branch-admins

- Body:

```json
{
  "fullName": "Priya Nair",
  "email": "priya.nair@irontemple.in",
  "phone": "9123456780",
  "branchId": 11
}
```

| Field | Rules |
|---|---|
| `fullName` | required ("Full name is required"), 2–120 |
| `email` | required ("Email is required"), valid email ("Invalid email format"), max 160; stored lower-case; unique across all users |
| `phone` | optional, Indian mobile pattern; blank → null |
| `branchId` | required ("Branch is required"); an `ACTIVE` branch of the caller's gym |

- No password field: a 12-character temporary password is generated.
- Response `data`: `BranchAdminDto` (HTTP **201**, message `"Branch Admin created. Sign-in details were emailed."`).
- Side effects: account `ACTIVE` with `mustChangePassword` true; email with the temporary password and the login URL (`{PUBLIC_BASE_URL}/login`) after commit; audit `BRANCH_ADMIN_CREATED` (the password is never returned, logged or audited).
- Errors:
  - 400 `VALIDATION_ERROR` – body rules; branch inactive ("Branch is inactive", `fieldErrors` `branchId`: "Choose an active branch").
  - 404 `NOT_FOUND` – "Branch not found" (unknown or another gym).
  - 409 `DUPLICATE` – "An account with this email already exists" (`fieldErrors` `email`: "Email is already registered").

##### GET /api/v1/owner/branch-admins/{id}

- Response `data`: `BranchAdminDto`.
- Errors: 404 `NOT_FOUND` – "Branch Admin not found" (unknown id, a user who is not a Branch Admin, or another gym's admin).

##### PUT /api/v1/owner/branch-admins/{id}

- Body:

```json
{
  "fullName": "Priya Nair",
  "phone": "9123456780",
  "branchId": 12
}
```

| Field | Rules |
|---|---|
| `fullName` | required ("Full name is required"), 2–120 |
| `phone` | optional, Indian mobile pattern; blank → null |
| `branchId` | required ("Branch is required"); if different from the current branch it must be an `ACTIVE` branch of the caller's gym |

- The sign-in email cannot be changed.
- Response `data`: `BranchAdminDto`, message `"Branch Admin updated"`.
- Side effects: audit `BRANCH_ADMIN_UPDATED`. Moving to another branch revokes all the admin's refresh tokens; their current access token gets `401 TOKEN_INVALID` ("Your branch has changed. Please sign in again.") on the next request.
- Errors:
  - 400 `VALIDATION_ERROR` – body rules; target branch inactive (`branchId`).
  - 404 `NOT_FOUND` – admin not found, or branch not found / another gym.

##### PATCH /api/v1/owner/branch-admins/{id}/status

- Body:

```json
{ "status": "INACTIVE" }
```

| Field | Rules |
|---|---|
| `status` | required ("Status is required"); `ACTIVE` \| `INACTIVE` |

- Response `data`: `BranchAdminDto`, message `"Branch Admin status updated"`.
- Side effects: audit `BRANCH_ADMIN_STATUS_CHANGED`. `INACTIVE`: all refresh tokens revoked; the admin's next request returns `403 ACCOUNT_INACTIVE`; login returns `ACCOUNT_INACTIVE`. `ACTIVE`: takes effect immediately (no check that the admin's branch is active).
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`; 422 `INVALID_STATUS_TRANSITION` – "Branch Admin is already ACTIVE" / "... INACTIVE".

##### POST /api/v1/owner/branch-admins/{id}/reset-password

- Body: none.
- Response `data`: `BranchAdminDto` (with `mustChangePassword: true`), message `"Password reset. New sign-in details were emailed."`.
- Side effects: new temporary password emailed after commit; `mustChangePassword` set; all refresh tokens revoked; the admin's current access token gets `401 TOKEN_INVALID` ("Your password was reset. Please sign in again."); audit `BRANCH_ADMIN_PASSWORD_RESET`.
- Errors: 404 `NOT_FOUND`; 422 `INVALID_STATUS_TRANSITION` – "Enable the Branch Admin before resetting the password" (admin is `INACTIVE`).

---

##### Membership plans (M2.2)

A membership plan is what the gym sells to its members (fees are collected offline; `price` is informational). BR-10: a plan is either `SINGLE_BRANCH` (valid at one branch, `branchId` set) or `ALL_BRANCHES` (valid at every branch, `branchId` null). `MembershipPlanDto`:

```json
{
  "id": 31,
  "gymId": 7,
  "accessType": "SINGLE_BRANCH",
  "branchId": 11,
  "branchName": "Koramangala",
  "name": "3 Month Gold",
  "durationDays": 90,
  "price": 4500.00,
  "active": true,
  "createdAt": "2026-10-11T05:10:00Z",
  "updatedAt": null
}
```

- `accessType`: `SINGLE_BRANCH` | `ALL_BRANCHES`. `branchId` and `branchName` are null for `ALL_BRANCHES`. `price` is a decimal with 2 places. `updatedAt` is null until the first update.

##### GET /api/v1/owner/membership-plans

- Roles: `GYM_OWNER`.
- Query: `branchId` (optional: only plans valid at that branch, i.e. its own plans **and** all-branch plans), `accessType` (optional `SINGLE_BRANCH` | `ALL_BRANCHES`), `active` (optional `true` | `false`), `page`, `size` (default 20, max 100), `sort` (default `name,asc`; useful fields: `name`, `durationDays`, `price`, `active`, `createdAt`, `id`).
- Response `data`: `PageResponse` of `MembershipPlanDto`. Only plans of the caller's gym.
- Errors: 400 `VALIDATION_ERROR` (bad enum value or sort field).

##### POST /api/v1/owner/membership-plans

- Roles: `GYM_OWNER`. HTTP 201, message `"Membership plan created"`.
- Body:

```json
{
  "name": "3 Month Gold",
  "accessType": "SINGLE_BRANCH",
  "branchId": 11,
  "durationDays": 90,
  "price": 4500.00
}
```

| Field | Rules |
|---|---|
| `name` | required ("Name is required"), at most 80 characters; unique (case-insensitive) within the same scope: the same branch, or the whole gym for all-branch plans. The same name may exist at another branch |
| `accessType` | required, `SINGLE_BRANCH` or `ALL_BRANCHES` |
| `branchId` | required for `SINGLE_BRANCH` (an **active** branch of the caller's gym); must be null or absent for `ALL_BRANCHES` |
| `durationDays` | required, 1 to 3660 |
| `price` | required, at least 0, at most 8 digits and 2 decimals |
| `description` | optional, at most 200 characters ("Description can be at most 200 characters"); blank is stored as null (D47) |
| `benefits` | optional array, at most 12 items ("Add at most 12 benefits"), each at most 80 characters ("Each benefit can be at most 80 characters"); trimmed, blanks dropped, repeats removed ignoring case; absent = empty list (D47) |

- Side effects: audit `MEMBERSHIP_PLAN_CREATED`. New plans are active.
- Errors:
  - 400 `VALIDATION_ERROR` – body rules; `fieldErrors[0].field = "branchId"` with "A single-branch plan needs a branch", "An all-branches plan must not have a branch" or "Choose an active branch".
  - 404 `NOT_FOUND` – `branchId` is not a branch of the caller's gym.
  - 409 `DUPLICATE` – name already used in the same scope (`fieldErrors[0].field = "name"`).

##### PUT /api/v1/owner/membership-plans/{id}

- Roles: `GYM_OWNER`. Message `"Membership plan updated"`.
- Body: `{ "name": "3 Month Gold Plus", "durationDays": 92, "price": 4800.00, "description": "...", "benefits": ["Locker"] }` (same rules as create; `benefits` replaces the whole list). **Access type and branch cannot be changed**, because existing memberships were sold under them; create a new plan instead. Existing memberships keep their dates.
- Side effects: audit `MEMBERSHIP_PLAN_UPDATED`.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND` (another gym's plan); 409 `DUPLICATE`.

##### PATCH /api/v1/owner/membership-plans/{id}/status

- Roles: `GYM_OWNER`. Body: `{ "active": false }` (required boolean). Message `"Membership plan status updated"`.
- Idempotent (setting the current value succeeds). Inactive plans stay on existing memberships but cannot be assigned again.
- Side effects: audit `MEMBERSHIP_PLAN_STATUS_CHANGED`.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`.

#### 13.2.6 Shared Owner + Branch Admin (`/api/v1/manage`)

Roles: `GYM_OWNER` (any branch of their gym) and `BRANCH_ADMIN` (own branch only; any other id is 404). Subject to 13.1.3–13.1.4 (a Branch Admin of an inactive branch gets `BRANCH_INACTIVE` first).

Both files encode the fixed member registration link of the branch: `{PUBLIC_BASE_URL}/join/{memberQrToken}`. The link never changes for the life of the branch. (The member-join endpoints `/api/v1/public/join/{token}` arrive in M2.3.)

Filename code: the lower-cased branch code (e.g. `gym0007-b01`), or `branch-{id}` if the branch has no code.

##### GET /api/v1/manage/branches/{id}/qr

- Response: binary file.
  - `Content-Type: image/png` (512 × 512 px, error correction M)
  - `Content-Disposition: attachment; filename="pulseport-{code}-qr.png"`, e.g. `pulseport-gym0007-b01-qr.png`
- Errors (JSON envelope): 404 `NOT_FOUND` – "Branch not found" (unknown id, another gym, or not the Branch Admin's branch).

##### GET /api/v1/manage/branches/{id}/qr-poster

- Response: binary file.
  - `Content-Type: application/pdf` (single A4 page: "Scan to join" / "जुड़ने के लिए स्कैन करें", subtitle "{gym name} · {branch name}", QR, three bilingual instruction lines)
  - `Content-Disposition: attachment; filename="pulseport-{code}-poster.pdf"`, e.g. `pulseport-gym0007-b01-poster.pdf`
- Errors: 404 `NOT_FOUND` as above.

Owners can download the files of inactive branches as well.

---

##### GET /api/v1/manage/membership-plans (M2.2)

- Roles: `GYM_OWNER`, `BRANCH_ADMIN`. Read-only list for choosing a plan when approving or renewing a member.
- Query: `branchId` (optional), `active` (optional), `page`, `size` (default 50, max 100), `sort` (default `name,asc`).
- Scope: Gym Owner – every plan of the gym, or with `branchId` only those valid at that branch. Branch Admin – always the `SINGLE_BRANCH` plans of their own branch plus every `ALL_BRANCHES` plan; passing another branch's id never widens this (it can only narrow the list to all-branch plans).
- Response `data`: `PageResponse` of `MembershipPlanDto`.
- Errors: 400 `VALIDATION_ERROR`; 403 `FORBIDDEN` for members and the Platform Admin.

##### GET /api/v1/manage/approvals (M2.3)

- Roles: `GYM_OWNER`, `BRANCH_ADMIN`.
- Query: `branchId` (optional), `page`, `size` (default 20, max 100), `sort` (default `createdAt,asc` = oldest first; allowed: `createdAt`, `fullName`, `branchId`, `id`; others → 400 on `sort`).
- Scope: Gym Owner – pending members of every branch, optionally one `branchId`. Branch Admin – own branch only; another `branchId` returns an empty page.
- Response `data`: `PageResponse` of:

```json
{
  "id": 118,
  "fullName": "Rahul Sharma",
  "email": "rahul.sharma@example.com",
  "phone": "9876543210",
  "branchId": 11,
  "branchName": "Koramangala",
  "gender": "MALE",
  "dateOfBirth": "1995-04-12",
  "registeredAt": "2026-10-11T06:15:00Z"
}
```

##### PATCH /api/v1/manage/approvals/{memberId}/approve (M2.3)

- Roles: `GYM_OWNER`, `BRANCH_ADMIN` (own branch). Message `"Member approved"`.
- Body:

```json
{ "planId": 31, "startDate": "2026-10-11", "amount": 1500.00, "notes": "Cash, receipt 4411" }
```

| Field | Rules |
|---|---|
| `planId` | required; an **active** membership plan of the gym that is `ALL_BRANCHES` or `SINGLE_BRANCH` for the member's branch |
| `startDate` | optional, default today (gym timezone); from 30 days before to 90 days after today |
| `amount` | optional, at least 0, 8 digits and 2 decimals (offline payment record) |
| `notes` | optional, at most 500 characters |

- Rules: the membership runs from `startDate` to `startDate + durationDays − 1` (inclusive). The gym's subscription plan `maxMembers` (null = unlimited) is checked across **all branches** of the gym, with the gym row locked.
- Side effects: member code `GYM0007-M0042` (D16) in `userCode`; status `ACTIVE`; `approvedBy`/`approvedAt` set; first membership (`ACTIVE`) created with `amount`/`notes`; email to the member after commit; audit `MEMBER_APPROVED` (member code, plan, dates).
- Response `data`:

```json
{
  "memberId": 118,
  "gymId": 7,
  "branchId": 11,
  "fullName": "Rahul Sharma",
  "status": "ACTIVE",
  "memberCode": "GYM0007-M0042",
  "rejectionReason": null,
  "membership": {
    "id": 501,
    "planId": 31,
    "planName": "Monthly",
    "startDate": "2026-10-11",
    "endDate": "2026-11-09",
    "status": "ACTIVE",
    "amount": 1500.00
  }
}
```

- Errors:
  - 400 `VALIDATION_ERROR` – `planId` missing, not found, inactive or valid only at another branch (`fieldErrors[0].field = "planId"`); `startDate` outside the window (`"startDate"`); other body rules.
  - 404 `NOT_FOUND` – no such member, not a member, or outside the caller's scope.
  - 422 `INVALID_STATUS_TRANSITION` – registration is not `PENDING` ("Registration is already ACTIVE"), or the member's branch is inactive.
  - 422 `PLAN_LIMIT_REACHED` – the gym is at its plan's member limit, or has no current subscription.

##### PATCH /api/v1/manage/approvals/{memberId}/reject (M2.3)

- Roles: `GYM_OWNER`, `BRANCH_ADMIN` (own branch). Body: `{ "reason": "Registered at the wrong branch" }` (required, at most 500 characters). Message `"Registration rejected"`.
- Side effects: status `REJECTED` with the reason; the member sees it as the `message` of `ACCOUNT_REJECTED` at login; email to the member after commit; audit `MEMBER_REJECTED`. The rejected email cannot register again (409 `DUPLICATE`).
- Response `data`: same shape as approve with `status: "REJECTED"`, `rejectionReason` set, `memberCode` and `membership` null.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`; 422 `INVALID_STATUS_TRANSITION` (not `PENDING`).

##### Members and memberships (M2.4)

Scope for every endpoint below (D5): Gym Owner – every member of the gym (optional `branchId`); Branch Admin – members of their own branch only, whatever `branchId` is passed. A member outside the scope, or an id that is not a member, is 404. Members and the Platform Admin get 403.

**Coverage today** (`membershipState`, never stored), from the member's `ACTIVE` memberships in the gym's timezone:
- `ACTIVE` – a membership covers today and paid-up coverage lasts 7 days or more;
- `EXPIRING` – a membership covers today but paid-up coverage ends within 7 days (not renewed);
- `EXPIRED` – no membership covers today (also members who never had one).

`paidUntil` is the last day of `ACTIVE` coverage that has not ended yet. Cancelled memberships never count.

`MembershipDto`:

```json
{
  "id": 501,
  "gymId": 7,
  "memberId": 118,
  "branchId": 11,
  "planId": 31,
  "planName": "Monthly",
  "startDate": "2026-10-11",
  "endDate": "2026-11-09",
  "status": "ACTIVE",
  "current": true,
  "daysLeft": 29,
  "amount": 1500.00,
  "notes": "Cash",
  "createdBy": 52,
  "createdAt": "2026-10-11T06:20:00Z",
  "cancelledAt": null,
  "cancelReason": null
}
```

- `status`: `ACTIVE` | `EXPIRED` | `CANCELLED` (stored). `current`: covers today. `daysLeft`: today → `endDate` (negative once ended); null when cancelled.

##### GET /api/v1/manage/members

- Query: `status` (`ACTIVE` | `INACTIVE`; default both — pending and rejected registrations are under approvals), `branchId`, `membershipState` (`ACTIVE` | `EXPIRING` | `EXPIRED`), `search` (part of name, member code, email or phone; case-insensitive), `page`, `size` (default 20, max 100), `sort` (default `fullName,asc`; allowed `fullName`, `userCode`, `createdAt`, `approvedAt`, `id`).
- Response `data`: `PageResponse` of:

```json
{
  "id": 118,
  "memberCode": "GYM0007-M0042",
  "fullName": "Rahul Sharma",
  "email": "rahul.sharma@example.com",
  "phone": "9876543210",
  "branchId": 11,
  "branchName": "Koramangala",
  "status": "ACTIVE",
  "membershipState": "EXPIRING",
  "currentPlanName": "Monthly",
  "paidUntil": "2026-10-14",
  "daysLeft": 3,
  "approvedAt": "2026-09-14T06:20:00Z",
  "createdAt": "2026-09-14T05:00:00Z"
}
```

- `currentPlanName` and `daysLeft` are null when nothing covers today.
- Errors: 400 `VALIDATION_ERROR` (bad enum or sort field).

##### GET /api/v1/manage/members/{id}

- Response `data`:

```json
{
  "id": 118,
  "memberCode": "GYM0007-M0042",
  "fullName": "Rahul Sharma",
  "email": "rahul.sharma@example.com",
  "phone": "9876543210",
  "gymId": 7,
  "branchId": 11,
  "branchName": "Koramangala",
  "status": "ACTIVE",
  "approvedAt": "2026-09-14T06:20:00Z",
  "createdAt": "2026-09-14T05:00:00Z",
  "lastLoginAt": "2026-10-10T17:45:00Z",
  "profile": {
    "gender": "MALE",
    "dateOfBirth": "1995-04-12",
    "heightCm": null,
    "fitnessGoal": null,
    "emergencyContact": "+919812345678",
    "stepGoal": 8000,
    "sleepGoalMinutes": 450,
    "waterGoal": 8,
    "currentStreak": 0,
    "longestStreak": 0,
    "healthDataConsent": true,
    "consentAt": "2026-09-14T05:00:00Z",
    "aiBuddyEnabled": false,
    "buddyLanguage": "HINGLISH"
  },
  "membershipState": "EXPIRING",
  "paidUntil": "2026-10-14",
  "currentMembership": { "...": "MembershipDto" }
}
```

- `profile` may be null for accounts created before profiles existed; `currentMembership` is null when nothing covers today. Detailed health data is not part of this view (D14).

##### PUT /api/v1/manage/members/{id}

- Body: `{ "fullName": "Rahul Sharma", "phone": "9876543210", "gender": "MALE", "dateOfBirth": "1995-04-12", "emergencyContact": "+919812345678" }`

| Field | Rules |
|---|---|
| `fullName` | required, 2 to 120 characters |
| `phone` | required, 10-digit Indian mobile |
| `gender` | optional `MALE` \| `FEMALE` \| `OTHER` (null clears it) |
| `dateOfBirth` | optional, in the past (null clears it) |
| `emergencyContact` | optional, 7 to 14 digits with an optional leading `+` (null or blank clears it) |

- The sign-in email cannot change. Goals, consents and Buddy settings belong to the member (Phase 3).
- Response: the updated member detail; message `"Member updated"`. Audit `MEMBER_UPDATED`.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`.

##### PATCH /api/v1/manage/members/{id}/status

- Body: `{ "status": "INACTIVE" }` (`ACTIVE` | `INACTIVE`). Message `"Member status updated"`.
- Deactivating revokes the member's sessions; their next request returns `ACCOUNT_INACTIVE`. Reactivating counts against the gym's member limit (checked across all branches, gym row locked). Audit `MEMBER_STATUS_CHANGED`.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`; 422 `INVALID_STATUS_TRANSITION` (already in that status, or a `PENDING`/`REJECTED` registration — use approvals); 422 `PLAN_LIMIT_REACHED`.

##### GET /api/v1/manage/members/{id}/memberships

- Response `data`: array of `MembershipDto`, newest start first, including cancelled ones. Not paginated.

##### POST /api/v1/manage/members/{id}/memberships

- Assign or renew. HTTP 201, message `"Membership saved"`.
- Body: `{ "planId": 31, "startDate": null, "amount": 1500.00, "notes": "UPI ref 9921" }`

| Field | Rules |
|---|---|
| `planId` | required; active plan of the gym valid at the member's branch (`ALL_BRANCHES`, or `SINGLE_BRANCH` for that branch) |
| `startDate` | optional. Default: the day after `paidUntil` (renewal), or today when nothing is paid up. Allowed from 30 days before to 400 days after today, and must not overlap an `ACTIVE` membership |
| `amount` | optional, at least 0, 8 digits and 2 decimals |
| `notes` | optional, at most 500 characters |

- The member must be `ACTIVE`. End date = start + `durationDays` − 1. Audit `MEMBERSHIP_ASSIGNED`.
- Response `data`: the new `MembershipDto`.
- Errors: 400 `VALIDATION_ERROR` (`planId` not assignable; `startDate` outside the window or overlapping, with the message naming the first free date); 404 `NOT_FOUND`; 422 `INVALID_STATUS_TRANSITION` (member not `ACTIVE`).

##### PATCH /api/v1/manage/memberships/{id}/cancel

- Body: `{ "reason": "Paid by mistake" }` (required, at most 500 characters). Message `"Membership cancelled"`.
- Only `ACTIVE` memberships. Scope follows the member. Sets `status: CANCELLED`, `cancelledAt`, `cancelReason`; the membership stops counting towards coverage. Audit `MEMBERSHIP_CANCELLED`.
- Errors: 400 `VALIDATION_ERROR`; 404 `NOT_FOUND`; 422 `INVALID_STATUS_TRANSITION` (already cancelled or expired).

##### GET /api/v1/manage/renewals-due

- Query: `days` (1 to 90, default 7), `branchId` (owner only), `page`, `size` (default 20). Always sorted by end date, soonest first.
- Rows: `ACTIVE` members whose `ACTIVE` membership ends between today and today + `days` and who have no later `ACTIVE` membership (not renewed).
- Response `data`: `PageResponse` of:

```json
{
  "memberId": 118,
  "memberCode": "GYM0007-M0042",
  "fullName": "Rahul Sharma",
  "phone": "9876543210",
  "branchId": 11,
  "branchName": "Koramangala",
  "membershipId": 501,
  "planName": "Monthly",
  "endDate": "2026-10-14",
  "daysLeft": 3
}
```

- Errors: 400 `VALIDATION_ERROR` (`days` outside 1–90).

##### Bulk member import (M2.5)

Roles: `GYM_OWNER`, `BRANCH_ADMIN`. Members and the Platform Admin get 403.

##### GET /api/v1/manage/members/import/template

- Returns the template: `Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`, `Content-Disposition: attachment; filename="pulseport-member-import-template.xlsx"`. Sheet **Members** has the header row; sheet **Instructions** lists the rule of each column.

| Column | Required | Rule |
|---|---|---|
| `full_name` | yes | 2 to 120 characters |
| `phone` | yes | 10-digit Indian mobile (spaces, dashes and a leading +91 are accepted); unique within the gym, including among rows of the file |
| `email` | yes | valid email; unique across PulsePort, including among rows of the file |
| `gender` | no | `MALE` / `FEMALE` / `OTHER` (any case) |
| `date_of_birth` | no | `YYYY-MM-DD` text or an Excel date; in the past |
| `membership_plan` | yes | name of an **active** membership plan valid at the branch (case-insensitive; a branch plan wins over a gym-wide plan with the same name) |
| `membership_start` | yes | `YYYY-MM-DD` or Excel date; within the last 5 years and at most 400 days ahead |
| `membership_end` | no | `YYYY-MM-DD` or Excel date, not before the start; empty → start + plan duration − 1 |
| `amount_paid` | no | number ≥ 0, at most 8 digits and 2 decimals |
| `notes` | no | at most 500 characters |

The header row decides the column positions (order does not matter; unknown columns are ignored). Empty rows are skipped.

##### POST /api/v1/manage/members/import

- `multipart/form-data` with part `file` (the .xlsx). Query `branchId`: required for the Gym Owner (a branch of their gym, active); ignored for a Branch Admin, who always imports into their own branch. Message `"{imported} imported, {rejected} rejected"`.
- Limits: file at most 2 MB; at most 1000 member rows; at most 20 MB once unpacked (protects against zip bombs).
- Valid rows become `ACTIVE` members of the branch: member code (D16), member profile (`healthDataConsent: false` until the member accepts it), an `ACTIVE` membership with `amount_paid`/`notes`. They have no usable password: after the import commits, each gets an email with a single-use set-password link (`/set-password?token=…`, 72 hours). The gym's member limit applies; valid rows beyond it are rejected. Audit `MEMBERS_IMPORTED` (counts). All valid rows are saved in one transaction.
- Response `data`:

```json
{
  "gymId": 7,
  "branchId": 11,
  "totalRows": 8,
  "imported": 2,
  "rejected": 6,
  "errorFileId": "3f9c2a7e5b1d4c6a8e0f2b4d6c8a0e2f",
  "errors": [
    { "row": 4, "email": "bad.phone@example.com", "reason": "Phone must be a 10-digit Indian mobile number" },
    { "row": 5, "email": "x@example.com", "reason": "Membership plan 'Platinum Forever' not found among the active plans of this branch" }
  ]
}
```

- `row` is the spreadsheet row number (header = row 1). `errors` lists at most the first 100 rejected rows; `errorFileId` is null when nothing was rejected.
- Row reasons include: required field missing; invalid phone/email/gender/date; "Duplicate email in the file"; "Duplicate phone in the file"; "Email is already registered"; "Phone already belongs to a member of this gym"; plan not found; dates out of range; "Member limit of your plan reached".
- Errors (whole file):
  - 400 `VALIDATION_ERROR` on `file` – no file, larger than 2 MB, not a readable .xlsx, too large once unpacked, missing required columns ("Missing columns: …"), more than 1000 rows.
  - 400 `VALIDATION_ERROR` on `branchId` – owner without `branchId`, or an inactive branch.
  - 404 `NOT_FOUND` – `branchId` of another gym.
  - 422 `PLAN_LIMIT_REACHED` – the gym has no current subscription.

##### GET /api/v1/manage/members/import/errors/{id}

- The error file of an import (`pulseport-import-errors.xlsx`): the original columns, `row` and `error`. Cells starting with `=`, `+`, `-` or `@` are prefixed with an apostrophe so spreadsheet apps show them as text (formula injection). Kept in memory for **one hour**, only for the gym that ran the import.
- Errors: 404 `NOT_FOUND` – unknown, expired, or another gym's file.

#### 13.2.7 Internal jobs (`/api/v1/internal/jobs`)

Not called by the frontend; documented for completeness. Called once a day by an external scheduler.

##### POST /api/v1/internal/jobs/daily

- Auth: header `X-Cron-Key` must equal `CRON_SECRET` (constant-time comparison). No JWT. Subject to the anonymous 60/min per-IP limit.
- Body: none.
- Runs, in order, for today's date in Asia/Kolkata: `GYMS_TO_GRACE` (ACTIVE gyms without coverage today → GRACE, audit `GYM_GRACE_STARTED`; ACTIVE gyms with no subscription are reported as warnings and audited once as `GYMS_WITHOUT_SUBSCRIPTION`), `GYMS_TO_BLOCKED` (GRACE gyms past their grace end → BLOCKED, audit `GYM_AUTO_BLOCKED`), `SUBSCRIPTIONS_EXPIRED` (ACTIVE subscriptions past their grace end → EXPIRED, one audit row with the count), and from M4.2: `SUBSCRIPTION_EXPIRY_REMINDERS` (owners of ACTIVE gyms whose paid-up coverage ends in 15, 7 or 1 day(s): email + in-app), `MEMBERSHIPS_EXPIRED` (ACTIVE memberships whose end date has passed → EXPIRED; the member gets an in-app notice unless a renewal still covers them), `MEMBERSHIP_EXPIRY_REMINDERS` (ACTIVE members whose membership ends in 7, 3 or 1 day(s) or today and who have not renewed: email + in-app to the member, in-app to the Branch Admins of the member's current branch); from Phase 5: `STREAKS_RESET` (13.2.13), `INACTIVITY_NUDGES` (13.2.14; text from a `COMEBACK` Buddy template since M5.2), `OLD_BUDDY_MESSAGES_DELETED` (M5.3: Pulse Buddy chat messages older than 30 days are deleted), `EXPIRED_ANNOUNCEMENTS_DELETED` (13.2.14); and last `EXPIRED_TOKENS_DELETED` (refresh tokens, reset codes and set-password links expired more than a week ago). Audits use actor `SYSTEM`. Status changes made by the job notify the owner as described in 13.2.10.
- Reminders are deduplicated per threshold: a day the job did not run is caught up by the next threshold (e.g. 6 days left → the 7-day reminder), and no reminder is ever sent twice. Subscription reminders include the paid-until date in their key, so a renewal starts a new series.
- Idempotent per date: a date that ended in `SUCCESS` (or is currently `RUNNING`, less than 30 minutes old) is not run again; a `PARTIAL_FAILURE` date may be retried.
- Response `data` (HTTP 200; message `"Daily job completed"`, `"Daily job completed with failures"` or `"Daily job already ran for 2026-10-11"`):

```json
{
  "id": 88,
  "runDate": "2026-10-11",
  "status": "SUCCESS",
  "alreadyRan": false,
  "steps": [
    { "step": "GYMS_TO_GRACE", "candidates": 2, "changed": 2, "skipped": 0, "failed": 0, "errors": [], "warnings": 0, "warningGymIds": [] },
    { "step": "GYMS_TO_BLOCKED", "candidates": 1, "changed": 1, "skipped": 0, "failed": 0, "errors": [], "warnings": 0, "warningGymIds": [] },
    { "step": "SUBSCRIPTIONS_EXPIRED", "candidates": 3, "changed": 3, "skipped": 0, "failed": 0, "errors": [], "warnings": 0, "warningGymIds": [] }
  ]
}
```

- `status`: `RUNNING` | `SUCCESS` | `PARTIAL_FAILURE`. When `alreadyRan` is true, `steps` are those of the earlier run (empty if it is still running).
- Errors: 401 `INVALID_CREDENTIALS` – "Invalid cron key" (header missing or wrong).

#### 13.2.8 Member (`/api/v1/me`) (M3.2)

Roles: `MEMBER` only (owners, Branch Admins and the Platform Admin get 403). Every endpoint works on the caller's own data (D4): there is never a member id in the path, and someone else's workout id is 404. "Today" is the date in the gym's timezone.

**Logging rules**
- Health-data consent (D17): every write (`PUT /logs/daily`, workouts, weights) returns 422 `CONSENT_REQUIRED` until `healthDataConsent` is true (`PUT /me/settings`).
- Edit window (D18): today and the 6 days before it. Older or future dates → 400 `VALIDATION_ERROR` on `date` ("Only the last 7 days can be changed" / "That day has not happened yet"). Reading older days is allowed.
- Calories (spec 8.4, D13 — never entered): workout = MET × weight × minutes / 60, calculated and **stored** when the workout is saved; steps = steps × 0.04 × weight / 70; day total = stored workout calories + step calories, recalculated on every change of steps, workouts or weight. Weight = latest weight logged on or before that day, else 70 kg. Whole kcal, rounded half up.

##### GET /api/v1/me/home

- One call for the Home screen. Response `data`:

```json
{
  "memberId": 118,
  "fullName": "Rahul Sharma",
  "memberCode": "GYM0007-M0042",
  "gymName": "Iron Temple",
  "branchName": "Koramangala",
  "date": "2026-10-11",
  "today": { "logged": true, "steps": 6200, "sleepMinutes": 410, "waterGlasses": 5, "caloriesBurned": 598, "workoutMinutes": 45 },
  "goals": { "stepGoal": 8000, "sleepGoalMinutes": 450, "waterGoal": 8 },
  "healthDataConsent": true,
  "membership": { "state": "EXPIRING", "paidUntil": "2026-10-14", "daysLeft": 3, "planName": "Monthly", "alert": true },
  "unreadNotifications": 0,
  "streak": 4,
  "buddyMessage": "Badhiya! Log ho gaya, aise hi chalte raho."
}
```

- `membership.alert` is true when the state is `EXPIRING` or `EXPIRED`. `streak` is an integer since M5.1 (13.2.13) and `buddyMessage` a template message since M5.2 (13.2.16); `unreadNotifications` is the real unread count since M4.1.

##### GET /api/v1/me/profile · PUT /api/v1/me/profile

- `MeProfileDto`:

```json
{
  "id": 118, "memberCode": "GYM0007-M0042", "fullName": "Rahul Sharma", "email": "rahul.sharma@example.com",
  "phone": "9876543210", "uiLanguage": "en", "gymId": 7, "gymName": "Iron Temple", "branchId": 11, "branchName": "Koramangala",
  "gender": "MALE", "dateOfBirth": "1995-04-12", "heightCm": 175.5, "fitnessGoal": "MUSCLE_GAIN", "emergencyContact": null,
  "goals": { "stepGoal": 8000, "sleepGoalMinutes": 450, "waterGoal": 8 },
  "currentStreak": 0, "longestStreak": 0,
  "healthDataConsent": true, "consentAt": "2026-10-11T05:00:00Z", "aiBuddyEnabled": false, "aiConsentAt": null,
  "buddyName": "Pulsy", "buddyLanguage": "HINGLISH"
}
```

- PUT body: `{ "fullName", "phone", "gender", "dateOfBirth", "heightCm", "fitnessGoal", "emergencyContact" }` — name required (2–120), phone required (10-digit Indian mobile), `gender` `MALE|FEMALE|OTHER`, `dateOfBirth` in the past, `heightCm` 50.0–260.0, `fitnessGoal` `WEIGHT_LOSS|MUSCLE_GAIN|FITNESS`, `emergencyContact` 7–14 digits with optional `+`. Null optional fields clear the value. The email cannot change. Message `"Profile updated"`.

##### PUT /api/v1/me/settings

- Body (every field optional; only fields sent change): `{ "uiLanguage": "hi", "buddyLanguage": "HINGLISH", "buddyName": "Sakha", "healthDataConsent": true, "aiConsent": false }`.
- `uiLanguage` `en|hi`; `buddyLanguage` `HINGLISH|HINDI|ENGLISH`; `buddyName` 1–30 characters (default `"Pulsy"`, M5.2). Giving a consent sets `consentAt` / `aiConsentAt`; withdrawing keeps existing data but blocks new logging (health) or Pulse Buddy (AI). Response: `MeProfileDto`; message `"Settings updated"`.

##### GET /api/v1/me/goals · PUT /api/v1/me/goals

- `{ "stepGoal": 8000, "sleepGoalMinutes": 450, "waterGoal": 8 }` — defaults 8000 / 450 / 8. PUT: all required; steps 1000–100000, sleep 180–720 minutes, water 1–30 glasses.

##### GET /api/v1/me/membership

- `{ "state": "ACTIVE", "paidUntil": "2026-11-09", "daysLeft": 29, "current": MembershipDto, "upcoming": MembershipDto, "history": [MembershipDto, …] }` (`MembershipDto` as in 13.2.6). `current`/`upcoming`/`daysLeft` may be null.

##### GET /api/v1/me/workout-types

- Active workout types by name: `[ { "id": 5, "name": "Weight training (general)", "metValue": 5.0, "active": true }, … ]`.

##### GET /api/v1/me/logs/daily?date=YYYY-MM-DD

- `date` optional (default today); future dates → 400. Response `DayLogDto`:

```json
{
  "date": "2026-10-11",
  "steps": 10000,
  "sleepStart": "2026-10-10T17:30:00Z",
  "sleepEnd": "2026-10-11T01:00:00Z",
  "sleepMinutes": 450,
  "waterGlasses": 6,
  "stepCalories": 400,
  "workoutCalories": 350,
  "totalCaloriesBurned": 750,
  "weightKgUsed": 70,
  "workouts": [ { "id": 901, "date": "2026-10-11", "workoutTypeId": 5, "workoutTypeName": "Weight training (general)",
                  "durationMinutes": 60, "caloriesBurned": 350, "source": "MANUAL", "createdAt": "2026-10-11T12:00:00Z" } ],
  "editable": true
}
```

- Values are null when nothing was logged. `sleepStart`/`sleepEnd` are only returned to the member (D14).

##### PUT /api/v1/me/logs/daily/{date}

- Upsert of the day; the body replaces steps, sleep and water (null clears a value):

```json
{ "steps": 10000, "sleepStart": "2026-10-10T23:00:00+05:30", "sleepEnd": "2026-10-11T06:30:00+05:30", "waterGlasses": 6 }
```

| Field | Rules |
|---|---|
| `steps` | 0–100000 |
| `sleepStart`, `sleepEnd` | ISO date-times with offset; both or neither; end after start and at most 24 h later; minutes are calculated |
| `sleepMinutes` | 0–1440; used only when start/end are not sent |
| `waterGlasses` | 0–30 |

- Response: the updated `DayLogDto`; message `"Saved"`. Errors: 400 (rules, window), 422 `CONSENT_REQUIRED`.

##### POST /api/v1/me/workouts · PUT /api/v1/me/workouts/{id} · DELETE /api/v1/me/workouts/{id}

- POST body: `{ "date": "2026-10-11", "workoutTypeId": 5, "durationMinutes": 60 }` (HTTP 201); PUT body: `{ "workoutTypeId": 5, "durationMinutes": 30 }` (the date stays). Duration 1–600 minutes; the type must be active (else 400 on `workoutTypeId`). Response: `WorkoutDto` with the calculated `caloriesBurned`. DELETE returns no data. Each call recalculates the day's total.
- Errors: 400 (rules, window, inactive type); 404 (another member's workout); 422 `CONSENT_REQUIRED`.

##### GET /api/v1/me/weights · POST /api/v1/me/weights

- GET `?from=&to=` (default the last 90 days, at most one year): `[ { "date": "2026-10-09", "weightKg": 78.4 } ]`, oldest first.
- POST body: `{ "date": "2026-10-11", "weightKg": 78.4 }` — 20.0–300.0 kg, one decimal; one weight per day (a second entry replaces it); window D18. Recalculates step calories of the editable days from that date (saved workout calories stay).

##### GET /api/v1/me/progress?range=week|month|3months

- Range of 7, 30 or 90 days ending today (other values → 400). Response `ProgressDto`:

```json
{
  "range": "week", "from": "2026-10-05", "to": "2026-10-11",
  "days": [ { "date": "2026-10-05", "logged": false, "steps": null, "sleepMinutes": null, "waterGlasses": null, "caloriesBurned": 0, "workoutMinutes": 0 } ],
  "averages": { "loggedDays": 2, "steps": 7000, "sleepMinutes": 420, "waterGlasses": 6, "caloriesBurned": 520, "workoutMinutes": 30 },
  "goalDays": { "steps": 1, "sleep": 1, "water": 1 },
  "weights": [ { "date": "2026-10-08", "weightKg": 72.5 } ]
}
```

- One `days` point per calendar day. A day is `logged` when it has a daily log or a workout. Averages are over logged days (a value missing on a logged day does not count); null when nothing was logged. `goalDays` counts logged days that met each goal.

#### 13.2.9 Staff health view (M3.3)

##### GET /api/v1/manage/members/{id}/health?from=&to=

- Roles: `GYM_OWNER`, `BRANCH_ADMIN`. Scope is the member's **current** branch (D5): after a transfer the new branch sees the whole history; the old branch gets 404.
- Range: default the last 30 days ending today; at most 92 days; `from` must not be after `to` (else 400 on `from`).
- Response `data`:

```json
{
  "memberId": 118, "from": "2026-09-12", "to": "2026-10-11", "fitnessGoal": "MUSCLE_GAIN",
  "days": [ { "date": "2026-09-12", "logged": true, "steps": 8000, "waterGlasses": 8, "caloriesBurned": 600, "workoutMinutes": 45 } ],
  "averages": { "loggedDays": 18, "steps": 6000, "sleepMinutes": 390, "waterGlasses": 6, "caloriesBurned": 450, "workoutMinutes": 32 },
  "recentWorkouts": [ { "id": 901, "date": "2026-10-10", "workoutTypeId": 5, "workoutTypeName": "Weight training (general)", "durationMinutes": 45, "caloriesBurned": 200, "source": "MANUAL", "createdAt": "2026-10-10T12:00:00Z" } ],
  "weights": [ { "date": "2026-10-08", "weightKg": 78.4 } ]
}
```

- D14: sleep appears **only** as `averages.sleepMinutes`; `days` have no sleep values and sleep times are never returned to staff. `recentWorkouts` = the 10 most recent in the range.

#### 13.2.10 Notifications (M4.1)

Roles: every signed-in user (each sees only their own notifications; another user's id is 404).

`NotificationDto`: `{ "id": 7001, "type": "MEMBERSHIP_EXPIRY", "title": "Membership ends in 3 days", "message": "Your membership at Iron Temple ends on 2026-10-14. Renew at the reception to keep going.", "read": false, "createdAt": "2026-10-11T00:30:00Z", "readAt": null }`

Titles and messages are written by the backend in English (Phase 1–4); show them as given.

| `type` | Recipient | When | Email too |
|---|---|---|---|
| `GYM_APPROVED` / `GYM_REJECTED` | Gym Owner | Platform decision | yes (separate approval/rejection email) |
| `GYM_STATUS_CHANGED` | Gym Owner | Grace, hold, block, deletion scheduled, service restored | yes |
| `GYM_SUBSCRIPTION_EXPIRY` | Gym Owner | 15, 7, 1 day(s) before coverage ends (daily job) | yes |
| `NEW_REGISTRATION` | Branch Admins of the branch + Gym Owner | A member registered from the branch QR | no |
| `MEMBER_APPROVED` / `MEMBER_REJECTED` | Member | Staff decision | yes (separate email) |
| `MEMBERSHIP_EXPIRY` | Member (email + in-app) and Branch Admins of the member's branch (in-app) | 7, 3, 1 day(s) before the end (daily job) | member only |
| `MEMBERSHIP_EXPIRED` | Member | End date passed and no renewal covers today (daily job) | no |
| `INACTIVITY_NUDGE`, `LOG_REMINDER`, `ANNOUNCEMENT`, `BADGE_EARNED`, `WEEKLY_RECAP_READY` | — | Reserved for later phases | — |

Every notification is created at most once per user and event (deduplicated on a key such as `MEMBERSHIP_EXPIRY:551:7`), so job reruns never repeat them.

##### GET /api/v1/notifications

- Query: `unreadOnly` (default false), `page`, `size` (default 20, max 100). Always newest first. Response `data`: `PageResponse` of `NotificationDto`.

##### GET /api/v1/notifications/unread-count

- Response `data`: `{ "count": 3 }`. Also returned as `unreadNotifications` in `GET /me/home`.

##### PATCH /api/v1/notifications/{id}/read

- Marks one as read (idempotent). Response: the `NotificationDto`. Errors: 404 `NOT_FOUND` (unknown or another user's).

##### PATCH /api/v1/notifications/read-all

- Response `data`: `{ "updated": 4 }` (how many were unread).

#### 13.2.11 Dashboards (M4.3)

##### GET /api/v1/manage/dashboard?branchId=

- Roles: `GYM_OWNER`, `BRANCH_ADMIN`. A Branch Admin always gets their own branch (`branchId` ignored). An owner gets the whole gym (with per-branch `branches` rows) or, with `branchId`, one branch of the gym (another gym's branch → 404). Member figures follow the member's **current** branch (D5); dates are in the gym's timezone.
- Response `data`:

```json
{
  "date": "2026-10-11",
  "branchId": null,
  "branchName": null,
  "activeMembers": 248,
  "pendingApprovals": 4,
  "renewalsDueToday": 2,
  "renewalsDueThisWeek": 7,
  "expiredThisMonth": 9,
  "newMembersThisMonth": 18,
  "loggedToday": 96,
  "activityTrend": [ { "date": "2026-09-28", "membersLogged": 81 }, { "date": "2026-10-11", "membersLogged": 96 } ],
  "branches": [
    { "branchId": 11, "branchName": "Koramangala", "status": "ACTIVE", "activeMembers": 150, "pendingApprovals": 3, "renewalsDueThisWeek": 4, "loggedToday": 60 }
  ]
}
```

| Field | Meaning |
|---|---|
| `activeMembers` / `pendingApprovals` | members with status `ACTIVE` / `PENDING` |
| `renewalsDueToday` / `renewalsDueThisWeek` | as `GET /manage/renewals-due` with `days` covering today / the next 7 days (today included), counted per member |
| `expiredThisMonth` | `ACTIVE` members whose membership ended between the 1st of the month and yesterday and who are not covered from today on |
| `newMembersThisMonth` | members approved (or imported) since the 1st of the month |
| `loggedToday` | members with a daily log today (any workout also creates the day's log) |
| `activityTrend` | 14 points, oldest first, ending today: members who logged that day |
| `branches` | owner whole-gym view only: one row per branch (active and inactive branches); empty otherwise |

#### 13.2.12 Demo data and OpenAPI file (M4.4)

- **Demo data** for frontend work: start the database (`docker compose up -d db`), then run `scripts/seed-demo.sh` or `scripts\seed-demo.ps1`. It creates 2 gyms (Iron Temple with branches Kothrud and Baner, Shakti Fitness with Arera Colony), plans, 30 members (one `PENDING`) with memberships that are expired, ending today, ending this week and later, and 30 days of activity. Accounts (password `Demo@Pulse2026`): owner `owner@irontemple.demo`, branch admins `kothrud@irontemple.demo`, `baner@irontemple.demo`, owner `owner@shakti.demo`, admin `arera@shakti.demo`, members `*@member.demo` (see the members list). Running it again changes nothing. It refuses to run with the prod profile.
- **OpenAPI file:** `docs/openapi.json` is the exported OpenAPI 3 document of every endpoint (95 paths, 118 operations, plus 4 test-only `/test/tenant-probe` operations to ignore); generate typed clients or mocks from it. Swagger UI is at `/swagger-ui.html` in the dev profile only.

#### 13.2.13 Streaks, badges and weekly summary (M5.1)

All `MEMBER` only, always the caller's own data.

- `GET /me/home`: `streak` is now an integer (0 when none). It is 0 when the last log is older than yesterday, even before the daily job runs.
- `GET /me/badges` → `{ currentStreak, longestStreak, earned: [{code, title, howToEarn, earnedAt}], locked: [{code, title, howToEarn}] }`. Earned oldest first, locked in Appendix B order. Codes: `FIRST_LOG`, `STREAK_3`, `STREAK_7`, `STREAK_30`, `STEPS_10K`, `SLEEP_CHAMP_7`, `WORKOUT_20`, `COMEBACK`. `title`/`howToEarn` are English: the UI translates by `code`.
- `GET /me/weekly-summary?week=current|last` (default `current`) → `{ week, from, to, loggedDays, totalSteps, workouts, workoutMinutes, caloriesBurned, averages: {loggedDays, steps, sleepMinutes, waterGlasses, caloriesBurned, workoutMinutes}, goalDays: {steps, sleep, water}, currentStreak, longestStreak }`. Weeks run Monday to Sunday in the gym time zone; averages are over logged days. Unknown `week` → 400 `VALIDATION_ERROR` on `week`.
- Rules: a streak is consecutive logged days (a day with a daily log; a workout creates one; a weight alone does not). Today not logged yet keeps yesterday's streak. Filling a missed day inside the 7-day edit window rejoins the streak. The longest streak never decreases. Badges are awarded on save, once per member and code, never removed, each with one in-app `BADGE_EARNED` notification. `SLEEP_CHAMP_7` uses the member's current sleep goal. Daily job step `STREAKS_RESET` (order 700) zeroes broken streaks.

#### 13.2.14 Retention: inactive members, announcements, attendance (M5.4)

- `GET /manage/inactive-members?days=7&branchId=&page&size&sort` (owner, branch admin) → page of `{id, memberCode, fullName, phone, email, branchId, branchName, lastActiveDate, daysInactive}`. `days` 1-90. A branch admin always gets their own branch. Inactive = ACTIVE member with no log and no check-in in the last `days` full days and today, who joined before that window.
- `GET /manage/dashboard`: new field `inactiveMembers` (7-day rule, dashboard scope).
- Announcements: `GET /manage/announcements?branchId=` (owner, branch admin; newest first, expired included with `active: false`), `POST /manage/announcements` `{title 1-120, message 1-2000, branchId?, expiresAt?}` → 201 (owner: no `branchId` = gym-wide; branch admin: always own branch; `expiresAt` defaults to 30 days, at most 90; each addressed active member gets one in-app `ANNOUNCEMENT` notification), `DELETE /manage/announcements/{id}` (out of scope 404; a branch admin deleting a gym-wide announcement 403). `GET /me/announcements` (member): active ones for their gym and current branch. Expired announcements are purged 30 days after expiry (step `EXPIRED_ANNOUNCEMENTS_DELETED`, order 880).
- Attendance (only when the branch flag is on; otherwise 403 `FORBIDDEN`): `POST /manage/attendance/check-in` `{memberCode, branchId?}` → 201 `{id, memberId, memberCode, memberName, branchId, branchName, checkInAt, checkOutAt}` (owner must pass `branchId`; branch admin: own branch and own members only; unknown code 404, member not ACTIVE 422 `INVALID_STATUS_TRANSITION`, already checked in and not out 409 `DUPLICATE`), `PATCH /manage/attendance/{id}/check-out` (already out 422), `GET /manage/attendance?date=&branchId=` (visits of that day in the gym time zone). `GET /me/attendance` → `{attendanceEnabled, visits: page}` (never an error; hide the tab when `attendanceEnabled` is false). Visits belong to the branch where the member checked in.
- Daily job step `INACTIVITY_NUDGES` (order 750): one in-app comeback nudge per inactive stretch (7 days) for members of ACTIVE or GRACE gyms; since M5.2 the text is a `COMEBACK` Buddy template in the member's Buddy language (13.2.16). Step `OLD_BUDDY_MESSAGES_DELETED` (order 870, M5.3) deletes Pulse Buddy chat messages older than 30 days.

#### 13.2.15 Branch transfers (M5.5)

Both `GYM_OWNER` only (others 403).

- `POST /owner/members/{id}/transfer` `{toBranchId, reason (1-500)}` → `{ transfer: {id, gymId, memberId, memberCode, memberName, fromBranchId, fromBranchName, toBranchId, toBranchName, reason, transferredBy, transferredByName, transferredAt}, currentPlanName, currentPlanAccessType, newPlanRequired }`. Same branch or inactive target → 400 `VALIDATION_ERROR` on `toBranchId`; another gym's member or branch → 404. Audited `MEMBER_TRANSFERRED`.
- `GET /owner/transfers?memberId=&branchId=&page&size&sort` → page of the `transfer` shape; `branchId` matches either side; sort `transferredAt` or `id`.
- Rules (D5, spec 4.7): memberships are never changed. `newPlanRequired` is true when a current or upcoming SINGLE_BRANCH membership belongs to another branch; ALL_BRANCHES plans keep covering. Past records keep their branch; the member code does not change. The member's sessions end: their next request gets 401 `TOKEN_INVALID` ("Your branch has changed. Please sign in again."). Simultaneous transfers of one member are serialised.

#### 13.2.16 Buddy templates and template messages (M5.2)

Pre-written messages Pulsy (D36, the default buddy name; `buddyName` now defaults to `"Pulsy"` and existing `"Buddy"` values were renamed) shows without any AI call. They work for every member, whatever the gym's plan or the AI consent.

- `GET /me/home`: `buddyMessage` is now always a string (never null). Before today's first log: a `COMEBACK` message when the last log is more than 7 days ago, else a `MORNING` greeting chosen with yesterday's data. After a log today: `STREAK` on a milestone streak (day 3, then every 7th and every 30th day), `GOAL_HIT` when a daily goal (steps, sleep or water) is met, else a `LOG_REACTION` to today's data. The message stays the same for the whole day (it is picked by member and date).
- `buddyReaction` (string) on save responses, null everywhere else: `PUT /me/logs/daily/{date}` (`DayLogDto`) and `POST /me/workouts` (`WorkoutDto`) return `STREAK` when this save raised the streak to a milestone, `GOAL_HIT` when it newly met a daily goal, else a `LOG_REACTION` to that day's data; `POST /me/weights` (`WeightDto`, now `{date, weightKg, buddyReaction}`) returns a neutral `LOG_REACTION` (Pulsy never comments on weight). `GET /me/logs/daily`, `PUT /me/workouts/{id}` and `GET /me/weights` return `buddyReaction: null`. Show it as a short Buddy bubble or toast after the save (section 4.2).
- Picking: among the active templates of the category in the member's `buddyLanguage` (null = `HINGLISH`), templates whose condition the data meets win over `ANY` ones; a template whose placeholders cannot be filled is skipped. No template in that language → `ENGLISH`; none at all → a fixed English line. The daily job's comeback nudge (`INACTIVITY_NUDGES`) also takes its notification text from a `COMEBACK` template.
- Seed (V12): 75 templates, every category in `HINGLISH`, `HINDI` and `ENGLISH`.

##### Platform Admin: `/api/v1/platform/buddy-templates`

`PLATFORM_ADMIN` only (others 403). Templates are platform-wide master data (not tenant-owned); a change applies to the next message picked.

- `BuddyTemplateDto`: `{ id, category, language, conditionKey, messageText, active, createdAt, updatedAt }` (`updatedAt` null until the first update).
- `category`: `LOG_REACTION`, `MORNING`, `COMEBACK`, `STREAK`, `GOAL_HIT`, `LIMIT_REACHED`. `language`: `HINGLISH`, `HINDI`, `ENGLISH`. `conditionKey`: `ANY`, `STEPS_GTE_10000`, `STEPS_LT_3000`, `SLEEP_LT_360`, `SLEEP_GTE_420`, `WATER_GTE_8`, `WORKOUT_DONE` (for `MORNING` the condition looks at yesterday).
- `GET /platform/buddy-templates?category=&language=&active=&page&size&sort` → page of `BuddyTemplateDto`; default sort `id,asc`; sortable `id`, `category`, `language`, `conditionKey`, `active`, `createdAt`, `updatedAt`.
- `GET /platform/buddy-templates/{id}` → `BuddyTemplateDto`; unknown id 404 `NOT_FOUND` ("Template not found").
- `POST /platform/buddy-templates` → 201, message `"Template created"`; `PUT /platform/buddy-templates/{id}` → 200, message `"Template updated"`. Body `BuddyTemplateRequest`:

| Field | Rules |
|---|---|
| `category` | required ("Category is required") |
| `language` | required ("Language is required") |
| `conditionKey` | optional; null or missing = `ANY` (also on PUT: send the current value to keep it) |
| `messageText` | required, at most 500 characters, trimmed. Allowed placeholders only: `{buddy_name}`, `{streak}`, `{days}`, `{steps}`; any other `{name}` → 400 `VALIDATION_ERROR` on `messageText` ("Unknown placeholder {x}. Allowed: {buddy_name}, {streak}, {days}, {steps}") |
| `active` | optional; create: default true; update: omitted keeps the current value, false stops the template from being picked |

- `DELETE /platform/buddy-templates/{id}` → no data, message `"Template deleted"` (permanent; nothing references templates). Unknown id 404.
- Audited: `BUDDY_TEMPLATE_CREATED`, `BUDDY_TEMPLATE_UPDATED`, `BUDDY_TEMPLATE_DELETED` (target type `BUDDY_TEMPLATE`).

#### 13.2.17 Pulse Buddy AI chat and weekly recap (M5.3)

All `MEMBER` only (others 403), always the caller's own data (D4). Two switches control the chat: the gym plan's `aiBuddyEnabled` with `aiDailyLimitPerMember` (Platform Admin, 13.2.4) and the member's AI consent (`aiConsent` in `PUT /me/settings`, shown as `aiBuddyEnabled` / `aiConsentAt` in `MeProfileDto`). "Today" is the date in the gym time zone.

##### POST /api/v1/me/buddy/chat

- Body `{ "message": "Aaj 45 min gym kiya aur 8000 steps" }`: required, not blank ("Message is required"), at most 1000 characters ("Message must be at most 1000 characters") → 400 `VALIDATION_ERROR` on `message`.
- Checks, in this order:
  1. Plan without Pulse Buddy (or no current plan) → 403 `AI_DISABLED` ("Pulse Buddy is not part of your gym's plan.").
  2. No AI consent → 422 `CONSENT_REQUIRED` ("Turn on the Pulse Buddy consent in Settings to chat.", `fieldErrors` on `aiConsent`). This is the AI consent, not `healthDataConsent`.
  3. Daily limit used up → 429 `AI_LIMIT_REACHED` ("You have used all 20 Pulse Buddy messages for today. Use the quick log, and chat again tomorrow."). Not a rate limit: no `Retry-After`, never auto-retry; show the limit state with the quick log button. The limit is the lower of the plan's `aiDailyLimitPerMember` and the platform ceiling (default 20); a plan limit of 0 answers every chat with 429.
  4. Platform daily AI cap reached (default 200 successful AI calls a day across all gyms) → **not an error**: 200 with a fallback reply (below).
- Response `data` (HTTP 200):

```json
{
  "type": "LOG_PROPOSAL",
  "reply": "Badhiya! 45 min weight training aur 8000 steps. Save kar doon?",
  "proposal": {
    "date": "2026-10-11",
    "steps": 8000,
    "sleepMinutes": null,
    "waterGlasses": null,
    "workouts": [ { "workoutTypeId": 5, "name": "Weight training (general)", "minutes": 45 } ]
  },
  "fallback": false,
  "remainingToday": 17
}
```

| Field | Meaning |
|---|---|
| `type` | `TEXT` (only a reply) or `LOG_PROPOSAL` (a reply plus `proposal`) |
| `reply` | Buddy text in the member's `buddyLanguage`, at most 1000 characters |
| `proposal` | null unless `type` is `LOG_PROPOSAL`. `date`: today or one of the 6 days before (D18; today when the member named no day). `steps` 0–100000, `sleepMinutes` 0–1440, `waterGlasses` 0–30, `workouts` at most 5 of `{workoutTypeId, name, minutes}` with an active workout type and `minutes` 1–600 (`workouts` is an empty list when none). Null fields are not part of the proposal; at least one value is present |
| `fallback` | true when the AI did not answer (provider not configured, timeout, error, unusable reply, or the platform cap): `reply` is a fixed line in the Buddy language, `type` is `TEXT` and no message of the daily limit is used. Show the reply with an **Open quick log** button |
| `remainingToday` | messages left today after this call |

- **Proposals are never saved by the server.** The app shows the `ProposalCard`; when the member confirms (after any inline edits) it saves through the normal endpoints: `PUT /me/logs/daily/{date}` for steps, sleep and water, and one `POST /me/workouts` per workout. Those calls apply their own rules (window, ranges, health consent → `CONSENT_REQUIRED`) and return `buddyReaction` (13.2.16). `PUT /me/logs/daily/{date}` replaces steps, sleep and water: merge the proposal with the day's current values (`GET /me/logs/daily?date=`) so values the proposal leaves null are not cleared.
- Proposal validation: the server checks every proposed value against the ranges above. When the model proposes an invalid value, the whole proposal is dropped: `type` `TEXT`, `fallback` false, and `reply` asks the member to check the values in the quick log form.
- Usage: one message of the daily limit is taken only for an AI reply (atomically, so parallel requests never go over the limit); a fallback gives it back. Both the member's message and the Buddy reply (also a fallback) are stored in the chat history.
- AI context: the model gets the buddy name, language, the member's recent anonymised activity and the last 6 chat messages; never the member's name, phone or email.

##### GET /api/v1/me/buddy/messages · DELETE /api/v1/me/buddy/messages

- GET `?page&size` (default size 20, at most 100; `sort` is ignored) → page of `{ id, sender, content, createdAt }`, **newest first**; `sender` `MEMBER` | `BUDDY`. Page-based, not a cursor: load the next page when the member scrolls up and reverse for display. Messages older than 30 days are deleted by the daily job (`OLD_BUDDY_MESSAGES_DELETED`). Works without plan flag or consent (the history may be empty).
- DELETE → `data` is the number of messages deleted (integer), message `"Chat history cleared"`. Used messages are not given back.

##### GET /api/v1/me/buddy/usage

- `{ "date": "2026-10-11", "used": 3, "limit": 20, "remaining": 17, "planEnabled": true, "consentGiven": true }`. Never an error. `limit` is 0 when `planEnabled` is false. Chat works only when `planEnabled` and `consentGiven` are both true and `remaining` > 0: call this when the Buddy tab opens to choose between the plan info card, the consent card, the limit state and the chat (`UsageMeter`).

##### GET /api/v1/me/weekly-recap

- `{ "weekStart": "2026-10-05", "weekEnd": "2026-10-11", "content": "…", "aiGenerated": true, "generatedAt": "2026-10-12T03:10:00Z" }`: a short recap of **last** week (Monday to Sunday, gym time zone; the numbers are those of `GET /me/weekly-summary?week=last`). Never an error.
- With plan flag, AI consent and AI access, the AI writes it on the member's first request of the week and it is cached for that week (`aiGenerated: true`). Otherwise the recap is a numbers-only template in the Buddy language (`aiGenerated: false`, `generatedAt` = now), built again on every request and not cached, so the AI can still write it later in the week. The recap does not use the member's daily chat limit (it counts towards the platform cap).

##### Configuration (server, environment variables)

`GEMINI_API_KEY` (without it the app starts and every chat is a fallback), `GEMINI_MODEL` (default `gemini-2.5-flash`), `AI_TIMEOUT` (10 s), `AI_MAX_OUTPUT_TOKENS` (300), `AI_MEMBER_DAILY_LIMIT` (20, ceiling over the plan limit), `AI_GLOBAL_DAILY_CAP` (200), `AI_HISTORY_MESSAGES` (6), `AI_CHAT_RETENTION_DAYS` (30).

#### 13.2.18 Staff Pulsy (M6.5, D38)

All endpoints: roles `PLATFORM_ADMIN`, `GYM_OWNER`, `BRANCH_ADMIN` (members 403). Scope comes from the JWT: the platform, the owner's gym (or one branch with `branchId`), the Branch Admin's own branch (`branchId` ignored). Pulsy only reads; it never changes data.

- `GET /api/v1/staff-buddy/brief?branchId=&language=` → `{ "date", "scope", "text", "actions": [ { "action": "APPROVALS", "count": 2 } ] }`. Template text (same as the TODAY quick question): no AI, consent or quota.
- `POST /api/v1/staff-buddy/chat` body `{ "message"?: string (max 1000), "intent"?: TODAY|BRANCHES|CALL_LIST|GYMS_ATTENTION|REVENUE, "branchId"?, "language"?: ENGLISH|HINDI|HINGLISH }` (message or intent required) → `{ "reply", "actions": [ { "action", "count" } ], "draft": null | { "kind": "ANNOUNCEMENT"|"REMINDER", "title"?, "text" }, "fallback", "remaining" }`.
  - Intent: answered from templates over the figures; no AI call, no quota; an intent outside the role's set (TODAY all; BRANCHES owner; CALL_LIST owner and Branch Admin; GYMS_ATTENTION and REVENUE Platform Admin) → 400 `VALIDATION_ERROR` on `intent`.
  - Message: the AI gets only the caller's figures (numbers, gym and branch names, never member names, phones or emails). Checks: gym staff need the gym plan's `ai_buddy_enabled` (403 `AI_DISABLED`), everyone the staff AI consent (422 `CONSENT_REQUIRED`), then the per-user daily limit (429 `AI_LIMIT_REACHED`); a reached staff cap or platform cap, a provider failure or an invalid model reply gives `fallback: true` and gives the reply back.
  - `actions`: at most 3, always from the caller's list (Platform Admin: GYM_REQUESTS, PLATFORM_RENEWALS, GRACE_GYMS, BLOCKED_GYMS, INACTIVE_GYMS, AI_USAGE; owner and Branch Admin: APPROVALS, RENEWALS, INACTIVE_MEMBERS, MEMBERS, NEW_ANNOUNCEMENT, ATTENDANCE; owner also REPORTS, BRANCHES, TRANSFERS). `draft` only for gym staff: announcement title ≤ 120 and text ≤ 1000; reminder text ≤ 500.
- `GET /api/v1/staff-buddy/messages?page=&size=` (newest first, 30-day retention), `DELETE /api/v1/staff-buddy/messages` → `{ "deleted": n }` (audited `STAFF_AI_HISTORY_CLEARED`).
- `GET /api/v1/staff-buddy/usage` → `{ "date", "used", "limit", "remaining", "planEnabled", "consentGiven" }` (never errors). `PUT /api/v1/staff-buddy/consent` body `{ "consent": true|false }` → the usage (audited `STAFF_AI_CONSENT_CHANGED`).
- Limits: `AI_STAFF_DAILY_LIMIT` per user per day (default 30), `AI_STAFF_DAILY_CAP` for all staff (default 60); staff answers also count toward `AI_GLOBAL_DAILY_CAP` and in the platform dashboard's `aiUsage.today`.

### 13.3 Backend changelog (newest first)

| Milestone | What the frontend gets |
|---|---|
| Phase 7 | Plan features and `FEATURE_NOT_IN_PLAN`; enquiries, self check-in, freezes, personal training, classes, workout and diet plans (`/manage/plan-templates`, `/manage/members/{memberId}/plans`, `/me/plans`), referrals (`/me/referrals`, `/manage/referrals`, `/owner/referral-settings`; join takes `ref`), staff attendance and payroll, money dashboard, WhatsApp reminders, health sync (`/me/health-sync`, `/me/health-sync/device`, `/device/health-sync`; day log `stepsFromPhone`, `sleepFromPhone`, `restingHeartRate`, `activeCalories`). Full contract in docs/openapi.json |
| M5.3 | Pulse Buddy AI chat (`/me/buddy/chat`) with checked log proposals that the app saves through the log endpoints, chat history (30 days) and clearing, daily usage, lazy weekly recap (`/me/weekly-recap`); plan flag, AI consent, per-member limit and platform cap with template fallback; `AI_DISABLED` and `AI_LIMIT_REACHED` now returned; daily job step `OLD_BUDDY_MESSAGES_DELETED` |
| M5.2 | Buddy template messages: `buddyMessage` on Home, `buddyReaction` on daily log, workout and weight saves; Platform Admin template CRUD (`/platform/buddy-templates`); default buddy name Pulsy; comeback nudges use `COMEBACK` templates |
| M5.5 | Owner branch transfers with history; `newPlanRequired` flag for single-branch plans |
| M5.4 | Inactive members list and dashboard count, announcements (staff and member), attendance check-in/out behind the branch flag, comeback nudges |
| M5.1 | Streaks on Home, badges (`/me/badges`), weekly summary numbers (`/me/weekly-summary`) |
| M4.4 | Demo data scripts (`scripts/seed-demo.*`) and `docs/openapi.json`; backend MVP complete |
| M4.3 | Owner/branch dashboard (`/manage/dashboard`) with per-branch rows and 14-day trend; inactive gyms on the platform dashboard |
| M4.2 | Daily job: subscription reminders (15/7/1 days), membership expiry (EXPIRED + notice), membership reminders (7/3/1 days, member + branch admins); every reminder exactly once |
| M4.1 | In-app notifications for every role (`/notifications`), emitted for gym decisions and status changes, new registrations and member decisions; Home shows the real unread count |
| M3.3 | Staff activity view of a member (`/manage/members/{id}/health`), sleep only as an average |
| M3.2 | Member API under `/me`: Home, profile, settings and consents, goals, membership, workout types, daily log (7-day window, consent), workouts, weights, progress; calorie engine (spec 8.4) |
| M3.1 | Health data model (daily logs, workouts, weights) and Platform Admin workout types with the Appendix A seed. Memberships are now scoped by the member's current branch (D5) |
| M2.5 | Bulk member import: template, upload with per-row validation, error file (1 hour), set-password emails for imported members; `/set-password` page |
| M2.4 | Member list (coverage state, search), member detail and basic edits, activate/deactivate (immediate sign-out, member limit), membership history, assign/renew (renewal starts after paid-up coverage), cancel, renewals due |
| M2.3 | Member join page and registration (`/public/join/{token}`, consent required); pending approvals with approve (member code, first membership, gym member limit) and reject (reason shown at login) under `/manage/approvals`; emails to the member on both decisions |
| M2.2 | Membership plans (`/owner/membership-plans`, `/manage/membership-plans`); `POST /auth/set-password` for single-use set-password links. Login now counts only failed attempts towards its limit; a phone shared by several accounts is only reported (`PHONE_LOGIN_AMBIGUOUS`) when the password matches one of them; new passwords are 8 to 72 characters; the branch admin list only sorts by safe fields |
| M2.1 | Gym profile, branches (plan limit, QR token), Branch Admins (emailed temporary password), branch QR PNG and poster; account and branch changes take effect on the next request (`ACCOUNT_INACTIVE`, `BRANCH_INACTIVE`, `TOKEN_INVALID`) |
| M2.0 | General rate limits (120/min per user, 60/min per anonymous IP), overload answers (`RATE_LIMITED` + `Retry-After`), 1 MB body limit |
| Phase 1 | Auth (login, refresh cookie, logout, forgot/reset/change password, me), public gym registration, Platform Admin (dashboard, gyms, approvals, status actions, subscription plans, subscriptions and renewals, renewals due, settings and registration QR, audit log), owner subscription, daily job |

---

#### 13.2.19 Data rights and gym deletion (M6.2, D39)

- `GET /me/data-export?format=xlsx|json` (member; default `json`) → file download (`Content-Disposition` names it). Every own row of every table, sleep times included, never the password hash; timestamps UTC. Unknown format → 400 `VALIDATION_ERROR` on `format`. Audited `MEMBER_DATA_EXPORTED`.
- `GET /me/delete-request` (member) → the latest `{id, status: PENDING|DONE|REJECTED, reason, requestedAt, processedAt, rejectionReason}` or `data: null`. `POST /me/delete-request` `{reason? (≤500)}` → 201 the same shape; one pending request at a time (409 `DUPLICATE`). Staff of the member's current branch and the owner get an in-app `ACCOUNT_DELETION_REQUESTED`.
- `GET /manage/delete-requests?status=&branchId=&page&size` (owner, branch admin; newest first; scope follows the member's current branch, D5) → page of `{id, memberId, memberCode, fullName, branchId, branchName, status, reason, requestedAt, processedAt, rejectionReason}`. Processed requests show `fullName` "Deleted member".
- `PATCH /manage/delete-requests/{id}/approve` → `{id, gymId, memberId, memberCode, status: DONE}`: anonymises the member (logs, chats, badges, visits, notifications, sessions deleted; profile reset; name, email and phone replaced; INACTIVE; memberships kept). The member's next request gets 403 `ACCOUNT_INACTIVE`; staff get 404 for that member afterwards. `PATCH .../reject` `{reason (1-500)}` → `status: REJECTED`; the member gets `ACCOUNT_DELETION_REJECTED` in-app and by email. Already decided → 422 `INVALID_STATUS_TRANSITION`; out of scope → 404.
- `GET /platform/gyms/{id}/export` → ZIP (`00-gym.xlsx`, one XLSX per table, `README.txt`); 422 once the gym is DELETED.
- `PATCH /platform/gyms/{id}/schedule-deletion` (from BLOCKED) and `PATCH .../cancel-deletion` (from DELETION_SCHEDULED, back to BLOCKED), optional body `{note}` → `{id, gymCode, name, status, deletionScheduledAt, deletionDueAt}`. `DELETE /platform/gyms/{id}` `{confirmName}` (from DELETION_SCHEDULED; exact name, else 400 `VALIDATION_ERROR` on `confirmName`) → `{id, gymCode, name, status: DELETED, deletedAt, purgedAt, rowsDeleted}`. Gym detail gains `deletionDueAt`, `deletedAt` and `logoUrl`. Daily job step `GYMS_HARD_DELETED` (order 890) deletes gyms after `deletionRetentionDays`.

#### 13.2.20 Gym branding (M6.3, D40)

- `PUT /owner/gym/logo` (owner; `multipart/form-data`, field `file`) → the gym profile with `logoUrl`. PNG, JPEG or WebP by content, at most 1 MB, else 400 `VALIDATION_ERROR` on `file`; 503 `STORAGE_UNAVAILABLE` when image storage is not configured or not answering (the old logo stays). `DELETE /owner/gym/logo` → the profile with `logoUrl: null` (idempotent).
- `GET /auth/me` adds `gymName` and `gymLogoUrl` (null for the Platform Admin and for gyms without a logo). `POST /auth/login` leaves both null: the member header reads them from `/auth/me`.


#### 13.2.21 Gym welcome page (add-on W1, D41)

- `GET /public/join/{token}` adds `page` (null while the gym or branch is not accepting registrations): `{gymCode, logoUrl, tagline, about, welcomeMessage, facilities[], openingHours[{day, closed, opens, closes}], branchAddress, branchPhone, whatsapp, instagram, website, offer{title, details, endsOn}|null, photos[{url, caption}], plans[{name, durationDays, price|null, accessType}]}`.
- `GET /owner/gym-page` → `{tagline, about, welcomeMessage, facilities, openingHours, whatsapp, instagram, website, offerTitle, offerDetails, offerEndsOn, showPrices, photos[{id, url, caption, position}], maxPhotos, updatedAt}` (empty until first saved). `PUT /owner/gym-page` with the same text fields (blank clears; facilities from the 14 codes; hours empty or MON–SUN once each; `whatsapp` 10-digit mobile; `instagram` handle; `website` https) → the page; audited `GYM_PAGE_UPDATED`.
- Photos: `POST /owner/gym-page/photos` (multipart `file`, optional `caption`; 400 at six photos; 503 `STORAGE_UNAVAILABLE`), `PATCH /owner/gym-page/photos/{id}` `{caption}`, `PUT /owner/gym-page/photos/order` `{photoIds}` (all of them, once each), `DELETE /owner/gym-page/photos/{id}`; each returns the page; another gym's photo is 404.

#### 13.2.22 Referrals (add-on W2, D43)

- `POST /public/gym-registration/{token}` and `POST /platform/gyms` accept optional `referralCode` (e.g. `GYM0007`, any case); an unknown or deleted gym's code → 400 `VALIDATION_ERROR` on `referralCode`.
- `GET /platform/gyms/{id}` adds `referredBy {id, gymCode, name}|null` and `referralsMade`.

#### 13.2.23 Welcome emails and kits (add-on W3, D44)

No new endpoints. Emails: member "registration received" (on join), member "welcome to {gym}" with `welcome-kit-{membercode}.pdf` (on approval), owner "we received your registration" (on self-registration), owner "Welcome to PulsePort" with `pulseport-onboarding-kit-{gymcode}.pdf` (on approval), Branch Admin account email with `pulseport-branch-admin-quick-start.pdf` (new accounts, not resets). All have an HTML version and the PulsePort footer.

## 14. Open questions and backend gaps

Screens and details the MVP design does **not** draw because the backend does not support them yet. Each needs either a backend change or a product decision before it is designed. Numbered for reference in reviews.

**Backend gaps (a screen would need an endpoint or field that does not exist):**

| # | Gap | Effect on the design today |
|---|---|---|
| G1 | No way for staff or the Platform Admin to save their UI language (`uiLanguage` is changed only by `PUT /me/settings` for members) | Staff language is stored on the device only and does not follow them to another phone |
| G2 | No profile endpoint for staff: owners, Branch Admins and the Platform Admin cannot edit their own name or phone | Account sheet is read-only apart from language, theme, password and log out |
| G3 | No way to resend a set-password link to an imported member (links expire after 72 hours) | Expired link page tells the member to ask the gym, but staff have no button for it; staff can only re-import (which fails as a duplicate) |
| G4 | Branch Admins have no endpoint for their own branch details (name, code); only `GET /manage/dashboard` returns `branchName`, and `GET /auth/me` returns only `branchId` | Branch shell header loads the name from the dashboard call; suggest adding branch name to `/auth/me` |
| G5 | Platform gym list has no branch or member counts | Columns removed from the Gyms list; counts appear only in gym detail (`usage`) |
| G6 | Members list has no last-active or last-log date | Partly resolved by the backend in M5.4: `GET /manage/inactive-members` returns `lastActiveDate` and `daysInactive` for inactive members (13.2.14); F6 builds that list. The members list itself still has no last-active field, so its "Last active" column stays undesigned |
| G7 | Platform dashboard has no members-across-gyms total, revenue series or AI usage | **Resolved by M6.1**: `activeMembers`, `revenueByMonth`, `aiUsage` on `GET /platform/dashboard` and `GET /platform/ai-usage` (8.2) |
| G8 | Gym deletion lifecycle (schedule deletion, cancel, delete permanently) and gym data export | **Resolved by M6.2** (13.2.19); F7 adds the Data and deletion rows to the Danger zone (8.8) |
| G9 | Member branch transfers | **Resolved by the backend in M5.5** (13.2.15); F6 builds the Transfer action, transfer modal and transfer history |
| G10 | Announcements, attendance (check-in desk and history), inactive members, reports | **Resolved by the backend in M5.4** for announcements, attendance and inactive members (13.2.14); F6 builds those screens. Reports still have no backend (8.7) |
| G11 | Pulse Buddy (chat, proposals, usage limits, templates, AI usage), streaks, badges, weekly recap | **Resolved by the backend** in M5.1 (streaks, badges, weekly summary, 13.2.13), M5.2 (templates, Home `buddyMessage`, `buddyReaction`, 13.2.16) and M5.3 (chat, proposals, usage limits, history, weekly recap, 13.2.17); F6 builds the Buddy tab, Home streak and Buddy card, Progress recap and badges, and the Platform Admin Buddy templates screen. Platform AI usage still has no endpoint (G7). Until F6 the MVP screens stay as described (Buddy "coming soon", settings label "Used when Pulse Buddy launches") |
| G12 | Member "download my data" and "delete my account" (Phase 6 data rights) | **Resolved by M6.2** (13.2.19); F7 adds Profile › Your data and the staff Deletion requests screen (8.8) |
| G13 | Rejected member registrations cannot be listed by staff (approvals lists only pending) | No "Rejected" tab on Approvals |
| G14 | Owners have no audit trail of their own staff's actions (audit log is Platform Admin only) | Not designed |
| G15 | Gym branding (logo, name in the member header, spec 11.7) | **Resolved by M6.3** (13.2.20); F7 fills `GymBrandSlot` and adds the logo control to the owner Gym profile (8.8) |
| G16 | No contact email and no privacy policy or terms pages (found while building F2/F4) | Landing contact reads `VITE_CONTACT_EMAIL`; the join consent links `VITE_PRIVACY_URL`; both hidden while unset |
| G17 | No `GET /platform/subscription-plans/{id}`, `GET /platform/workout-types/{id}` or `GET /owner/membership-plans/{id}` | Edit sheets find the record in the list (one page of 100) |
| G18 | A Branch Admin has no endpoint that returns the gym name | Branch QR preview shows the branch name only |
| G19 | `/me/home` has no gym time zone | Sleep times are sent with the phone's UTC offset (phone and gym assumed in the same zone) |
| G20 | Server field-error messages are English only | Shown as given in Hindi mode (13.1.1 asks for translation by field and constraint) |

**Open questions (product decisions needed):**

| # | Question | Default used in this design until answered |
|---|---|---|
| Q1 | Should the branch **Attendance** switch (`PATCH /owner/branches/{id}/settings`) be visible in the MVP, given that no attendance feature exists yet? | **Resolved by the backend in M5.4:** attendance exists (check-in desk, history, `GET /me/attendance`, 13.2.14) and the switch turns it on per branch, so the switch is shown; F6 replaces the helper with the attendance screens |
| Q2 | Notification titles and messages are written by the backend in English. Should Hindi users see English text, or should the frontend render text from the notification `type` and data? | Shown as given (English) |
| Q3 | Should the member Buddy tab be visible as "coming soon" (F4 plan) or hidden until Phase 5? | **Resolved by the backend in M5.3:** the Buddy endpoints are live (13.2.17), so the tab stays visible and F6 replaces "coming soon" with the chat |
| Q4 | Owner GRACE banner: should it link to My subscription, and should a Branch Admin see it at all? | Owner banner links to My subscription; Branch Admin sees a short notice to tell the owner |
| Q5 | Landing page pricing: show both monthly and yearly plans from `/public/subscription-plans`, or only monthly? | Both, grouped by billing cycle with a toggle |
| Q6 | The OwnerShell scope selector: should the chosen branch persist across sessions (device storage) or reset to All branches at each sign-in? | Kept in the URL only; resets to All branches at sign-in |

---

## Appendix A. Coverage matrix: every endpoint → role → screen

One row per backend operation of the MVP (1-95) and of M5.2 and M5.3 (96-105), from `docs/openapi.json` and the controllers. The M5.1, M5.4 and M5.5 operations (13.2.13 to 13.2.15) get their rows when F6 designs their screens. "Shell-wide" means the call is made by the shell or the API client rather than one screen. Owner and Branch Admin routes for the shared `/manage` endpoints are both listed.

| # | Method and path | Role(s) | Screen route(s) (section) |
|---|---|---|---|
| 1 | GET /health | public | App boot, `WakingUpScreen` (8.1) |
| 2 | POST /auth/login | public | `/login` (8.1) |
| 3 | POST /auth/refresh | all signed-in (cookie) | Shell-wide: app boot and `TOKEN_EXPIRED` retry (8.1, 9) |
| 4 | POST /auth/logout | all signed-in | Account sheet (admin shells), `/app/me` Log out, forced `/change-password` (8.6) |
| 5 | POST /auth/forgot-password | public | `/forgot-password` step 1 (8.1) |
| 6 | POST /auth/reset-password | public | `/forgot-password` step 2 (8.1) |
| 7 | POST /auth/set-password | public (imported member) | `/set-password` (8.1) |
| 8 | POST /auth/change-password | all signed-in | `/change-password` (forced), `/{platform,owner,branch}/account/password`, `/app/me/password` (8.1) |
| 9 | GET /auth/me | all signed-in | Shell-wide: app boot, `RoleGuard`, Account sheet, Branch Admin QR (8.1, 8.4, 8.6) |
| 10 | GET /public/gym-registration/{token} | public | `/register-gym/:token` load (8.1) |
| 11 | POST /public/gym-registration/{token} | public | `/register-gym/:token` submit (8.1) |
| 12 | GET /public/subscription-plans | public | `/` Landing pricing (8.1) |
| 13 | GET /public/join/{branchQrToken} | public | `/join/:branchQrToken` load (8.1) |
| 14 | POST /public/join/{branchQrToken} | public | `/join/:branchQrToken` submit (8.1) |
| 15 | GET /platform/dashboard | PLATFORM_ADMIN | `/platform` (8.2) |
| 16 | GET /platform/gyms | PLATFORM_ADMIN | `/platform/gyms`, `/platform/gym-requests` (status PENDING), audit-log gym picker (8.2) |
| 17 | GET /platform/gyms/{gymId} | PLATFORM_ADMIN | `/platform/gyms/:gymId`, `/platform/gym-requests/:gymId` (8.2) |
| 18 | PATCH /platform/gyms/{gymId}/approve | PLATFORM_ADMIN | `/platform/gym-requests/:gymId` Approve gym (8.2) |
| 19 | PATCH /platform/gyms/{gymId}/reject | PLATFORM_ADMIN | `/platform/gym-requests/:gymId` Reject (8.2) |
| 20 | PATCH /platform/gyms/{gymId}/hold | PLATFORM_ADMIN | `/platform/gyms/:gymId` Danger zone, Put on hold (8.2) |
| 21 | PATCH /platform/gyms/{gymId}/block | PLATFORM_ADMIN | `/platform/gyms/:gymId` Danger zone, Block gym (8.2) |
| 22 | PATCH /platform/gyms/{gymId}/activate | PLATFORM_ADMIN | `/platform/gyms/:gymId` Danger zone, Activate gym (8.2) |
| 23 | GET /platform/gyms/{gymId}/subscriptions | PLATFORM_ADMIN | `/platform/gyms/:gymId?tab=subscriptions` (8.2) |
| 24 | POST /platform/gyms/{gymId}/subscriptions | PLATFORM_ADMIN | `/platform/gyms/:gymId/renew` Record renewal (8.2) |
| 25 | GET /platform/renewals-due | PLATFORM_ADMIN | `/platform/renewals`, `/platform` top 5 (8.2) |
| 26 | GET /platform/audit-logs | PLATFORM_ADMIN | `/platform/audit-log` (8.2) |
| 27 | GET /platform/settings | PLATFORM_ADMIN | `/platform/settings` (8.2) |
| 28 | PUT /platform/settings | PLATFORM_ADMIN | `/platform/settings` Save settings (8.2) |
| 29 | GET /platform/settings/registration-qr | PLATFORM_ADMIN | `/platform/settings` Download QR / poster (8.2) |
| 30 | GET /platform/subscription-plans | PLATFORM_ADMIN | `/platform/plans`; plan pickers in Approve gym and Record renewal (8.2) |
| 31 | POST /platform/subscription-plans | PLATFORM_ADMIN | `/platform/plans/new` (8.2) |
| 32 | PUT /platform/subscription-plans/{id} | PLATFORM_ADMIN | `/platform/plans/:id` (8.2) |
| 33 | PATCH /platform/subscription-plans/{id}/status | PLATFORM_ADMIN | `/platform/plans/:id` status switch (8.2) |
| 34 | GET /platform/workout-types | PLATFORM_ADMIN | `/platform/workout-types` (8.2) |
| 35 | POST /platform/workout-types | PLATFORM_ADMIN | `/platform/workout-types/new` (8.2) |
| 36 | PUT /platform/workout-types/{id} | PLATFORM_ADMIN | `/platform/workout-types/:id` (8.2) |
| 37 | GET /owner/gym | GYM_OWNER | `/owner/gym` (8.3) |
| 38 | PUT /owner/gym | GYM_OWNER | `/owner/gym` Save profile (8.3) |
| 39 | GET /owner/subscription | GYM_OWNER | `/owner/subscription`; limit meter on `/owner/branches`; GRACE banner dates (6.4, 8.3) |
| 40 | GET /owner/branches | GYM_OWNER | `/owner/branches`; scope selector; branch pickers (branch admins, plans, import) (8.3) |
| 41 | POST /owner/branches | GYM_OWNER | `/owner/branches/new` (8.3) |
| 42 | GET /owner/branches/{id} | GYM_OWNER | `/owner/branches/:id` (8.3) |
| 43 | PUT /owner/branches/{id} | GYM_OWNER | `/owner/branches/:id` Edit (8.3) |
| 44 | PATCH /owner/branches/{id}/status | GYM_OWNER | `/owner/branches/:id` Deactivate / Activate branch (8.3) |
| 45 | PATCH /owner/branches/{id}/settings | GYM_OWNER | `/owner/branches/:id` Attendance switch (8.3, Q1) |
| 46 | GET /owner/branch-admins | GYM_OWNER | `/owner/branch-admins` (8.3) |
| 47 | POST /owner/branch-admins | GYM_OWNER | `/owner/branch-admins/new` (8.3) |
| 48 | GET /owner/branch-admins/{id} | GYM_OWNER | `/owner/branch-admins/:id` (8.3) |
| 49 | PUT /owner/branch-admins/{id} | GYM_OWNER | `/owner/branch-admins/:id` Edit (8.3) |
| 50 | PATCH /owner/branch-admins/{id}/status | GYM_OWNER | `/owner/branch-admins/:id` Disable / Enable (8.3) |
| 51 | POST /owner/branch-admins/{id}/reset-password | GYM_OWNER | `/owner/branch-admins/:id` Reset password (8.3) |
| 52 | GET /owner/membership-plans | GYM_OWNER | `/owner/plans` (8.3) |
| 53 | POST /owner/membership-plans | GYM_OWNER | `/owner/plans/new` (8.3) |
| 54 | PUT /owner/membership-plans/{id} | GYM_OWNER | `/owner/plans/:id` (8.3) |
| 55 | PATCH /owner/membership-plans/{id}/status | GYM_OWNER | `/owner/plans/:id` status switch (8.3) |
| 56 | GET /manage/dashboard | GYM_OWNER, BRANCH_ADMIN | `/owner`, `/branch`; Branch shell header branch name (6.4, 8.3, 8.4) |
| 57 | GET /manage/branches/{id}/qr | GYM_OWNER, BRANCH_ADMIN | `/owner/branches/:id` QR group, `/branch/qr` (8.3, 8.4) |
| 58 | GET /manage/branches/{id}/qr-poster | GYM_OWNER, BRANCH_ADMIN | `/owner/branches/:id` QR group, `/branch/qr` (8.3, 8.4) |
| 59 | GET /manage/membership-plans | GYM_OWNER, BRANCH_ADMIN | Plan picker in `.../approvals/:memberId/approve` and `.../members/:id/renew` (8.4) |
| 60 | GET /manage/approvals | GYM_OWNER, BRANCH_ADMIN | `/owner/approvals`, `/branch/approvals` (8.4) |
| 61 | PATCH /manage/approvals/{memberId}/approve | GYM_OWNER, BRANCH_ADMIN | `.../approvals/:memberId/approve` (8.4) |
| 62 | PATCH /manage/approvals/{memberId}/reject | GYM_OWNER, BRANCH_ADMIN | `/owner/approvals`, `/branch/approvals` Reject (8.4) |
| 63 | GET /manage/members | GYM_OWNER, BRANCH_ADMIN | `/owner/members`, `/branch/members` (8.4) |
| 64 | GET /manage/members/{id} | GYM_OWNER, BRANCH_ADMIN | `/owner/members/:id`, `/branch/members/:id` (8.4) |
| 65 | PUT /manage/members/{id} | GYM_OWNER, BRANCH_ADMIN | `.../members/:id/edit` (8.4) |
| 66 | PATCH /manage/members/{id}/status | GYM_OWNER, BRANCH_ADMIN | `.../members/:id` Deactivate / Activate member (8.4) |
| 67 | GET /manage/members/{id}/memberships | GYM_OWNER, BRANCH_ADMIN | `.../members/:id?tab=membership` (8.4) |
| 68 | POST /manage/members/{id}/memberships | GYM_OWNER, BRANCH_ADMIN | `.../members/:id/renew`; Renew from `.../renewals` and dashboard (8.4) |
| 69 | PATCH /manage/memberships/{id}/cancel | GYM_OWNER, BRANCH_ADMIN | `.../members/:id?tab=membership` Cancel membership (8.4) |
| 70 | GET /manage/renewals-due | GYM_OWNER, BRANCH_ADMIN | `/owner/renewals`, `/branch/renewals`; "Ending today" on `/branch` (8.4) |
| 71 | GET /manage/members/{id}/health | GYM_OWNER, BRANCH_ADMIN | `.../members/:id?tab=activity` (8.4) |
| 72 | GET /manage/members/import/template | GYM_OWNER, BRANCH_ADMIN | `/owner/import`, `/branch/import` step 1 (8.4) |
| 73 | POST /manage/members/import | GYM_OWNER, BRANCH_ADMIN | `/owner/import`, `/branch/import` step 2 (8.4) |
| 74 | GET /manage/members/import/errors/{id} | GYM_OWNER, BRANCH_ADMIN | `/owner/import`, `/branch/import` result, Download error file (8.4) |
| 75 | GET /me/home | MEMBER | `/app` (8.5) |
| 76 | GET /me/profile | MEMBER | `/app/me`, `/app/me/edit`, `/app/me/settings` (8.5) |
| 77 | PUT /me/profile | MEMBER | `/app/me/edit` (8.5) |
| 78 | PUT /me/settings | MEMBER | `/app/me/settings`; consent card on `/app` and consent sheet on `/app/log` (8.5) |
| 79 | GET /me/goals | MEMBER | `/app/me/goals`; goal lines on `/app/log` (8.5) |
| 80 | PUT /me/goals | MEMBER | `/app/me/goals` (8.5) |
| 81 | GET /me/membership | MEMBER | `/app/me/membership` (8.5) |
| 82 | GET /me/workout-types | MEMBER | `/app/log` Add workout (8.5) |
| 83 | GET /me/logs/daily | MEMBER | `/app/log` (8.5) |
| 84 | PUT /me/logs/daily/{date} | MEMBER | `/app/log` Save log (8.5) |
| 85 | POST /me/workouts | MEMBER | `/app/log` Add workout (8.5) |
| 86 | PUT /me/workouts/{id} | MEMBER | `/app/log` edit workout (8.5) |
| 87 | DELETE /me/workouts/{id} | MEMBER | `/app/log` remove workout (8.5) |
| 88 | GET /me/weights | MEMBER | `/app/log` Weight section (last value) (8.5) |
| 89 | POST /me/weights | MEMBER | `/app/log` Save weight (8.5) |
| 90 | GET /me/progress | MEMBER | `/app/progress` (8.5) |
| 91 | GET /notifications | all signed-in | `/{platform,owner,branch,app}/notifications`, `NotificationDrawer` (8.6) |
| 92 | GET /notifications/unread-count | all signed-in | Shell-wide: `NotificationBell` badge (8.6) |
| 93 | PATCH /notifications/{id}/read | all signed-in | Notifications row tap (8.6) |
| 94 | PATCH /notifications/read-all | all signed-in | Notifications Mark all as read (8.6) |
| 95 | POST /internal/jobs/daily | none in the frontend (external scheduler with `X-Cron-Key`) | No screen by design; its effects reach users as notifications, GRACE banner and status pages |
| 96 | POST /me/buddy/chat | MEMBER | `/app/buddy` send message, `ProposalCard` (F6, 8.7); confirmed proposals are saved via #84 and #85 |
| 97 | GET /me/buddy/messages | MEMBER | `/app/buddy` message list, load older on scroll up (F6, 8.7) |
| 98 | DELETE /me/buddy/messages | MEMBER | `/app/buddy` More menu, Clear chat (F6, 8.7) |
| 99 | GET /me/buddy/usage | MEMBER | `/app/buddy` on open: plan info card, consent card, `UsageMeter` (F6, 8.7) |
| 100 | GET /me/weekly-recap | MEMBER | `/app/progress` weekly recap card; Buddy chip "How was my week?" (F6, 8.5) |
| 101 | GET /platform/buddy-templates | PLATFORM_ADMIN | `/platform/buddy-templates` list with category, language and active filters (F6) |
| 102 | GET /platform/buddy-templates/{id} | PLATFORM_ADMIN | `/platform/buddy-templates/:id` edit sheet (F6) |
| 103 | POST /platform/buddy-templates | PLATFORM_ADMIN | `/platform/buddy-templates/new` (F6) |
| 104 | PUT /platform/buddy-templates/{id} | PLATFORM_ADMIN | `/platform/buddy-templates/:id` save, active switch (F6) |
| 105 | DELETE /platform/buddy-templates/{id} | PLATFORM_ADMIN | `/platform/buddy-templates/:id` Delete template (F6) |

Every operation except #95 maps to at least one screen; #95 is server-to-server only. `buddyMessage` (#75, BuddyCard on `/app`) and `buddyReaction` (#84, #85, #89 on `/app/log`) come with existing calls (13.2.16).

---

*End of DESIGN.md. Propose changes as pull requests against this file so it stays the single source of truth for the frontend.*
