# PulsePort — Frontend Design Specification (DESIGN.md)

> **Scan. Join. Track. Thrive.**
> Design system and screen specification for the PulsePort web app (React + Vite + TypeScript + Ant Design, PWA).
> Source of truth for product rules: *PulsePort Product & Technical Specification v1.0 (9 Oct 2026)*. Where this file and the spec disagree on behaviour, the spec wins; where they disagree on look and feel, this file wins.

| | |
|---|---|
| Version | 1.1 (design baseline + backend API reference) |
| Date | 11 October 2026 |
| Audience | Frontend developers, UI/UX designers, QA |
| Backend status | Kept current by the backend team after every milestone. Implemented so far: Phase 1 (auth, gym onboarding, subscriptions, platform admin) and M2.0–M2.3 (rate limits, gym profile, branches, branch admins, branch QR, membership plans, set-password links, member registration and approvals, member management and memberships, bulk import) , Phase 3 (workout types, member health tracking, staff activity view) and Phase 4 (notifications, reminders, dashboards, demo data). Backend MVP complete. See section 13 and `docs/PROGRESS.md` |
| Scope | Web app Phase 1 (all four roles), installable PWA |
| Stack constraints | Ant Design 5 (theme tokens), React Router, Recharts, react-i18next (en / hi), light + dark mode |

---

## 0. How to use this file

**Designers / AI design tools:** read sections 1 to 6 for the visual language, then generate screens from section 8 (screen inventory). Each screen lists its purpose, layout, content, and states. Use the copy given here, not lorem ipsum.

**Frontend developers:** section 3 contains the Ant Design `ThemeConfig` and CSS variables ready to paste. Section 7 lists every shared component with props and states. Section 9 maps backend error codes to UI behaviour. Section 13 is the backend API reference: every endpoint the backend supports today, with request and response shapes, roles, rules and errors. Screens in section 8 that need an endpoint not yet listed in section 13 belong to a later milestone; build them only when it appears there.

**QA:** section 10 is the visual acceptance checklist.

**Prompt for an AI design generator (copy as-is):**

```
Design the PulsePort web app using DESIGN.md. Two personalities share one system:
(1) Member area: mobile-first (360px), app-like, bottom tab bar, warm and motivating,
built around a "today pulse" ring and a chat buddy that speaks Hinglish.
(2) Admin area (Platform Admin, Gym Owner, Branch Admin): desktop-first, sidebar,
dense and calm, Ant Design tables and forms.
Use the Harbour / Pulse / Turmeric palette, Anek (display + numbers) and Mukta (body),
English and Hindi text, light and dark mode. Start with: Member Home, Member Log,
Buddy chat, Branch Admin Dashboard, Pending Approvals.
```

---

## 1. Design direction

### 1.1 What the product is, in one line
A gym management system for Indian gyms and gym chains, plus a pocket wellness tracker for their members, with an AI workout buddy that talks like a friend.

### 1.2 Two audiences, one family

| | Member area (`/app/*`) | Admin areas (`/platform/*`, `/owner/*`, `/branch/*`) |
|---|---|---|
| Who | Gym members, mostly on mid-range Android phones, often on mobile data | Gym owners, front-desk managers, the PulsePort team |
| Device | Phone first (360 to 430 px), installed as PWA | Desktop / laptop first, fully responsive to phone |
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
| `--pp-text-tertiary` | `#7A8B92` | `#7D8F96` |
| `--pp-primary` | `#0D4A5E` | `#5FB3CC` |
| `--pp-primary-hover` | `#13657F` | `#7CC4D9` |
| `--pp-primary-soft` | `#E6F0F3` | `#173B47` |
| `--pp-pulse` | `#E8445A` | `#FF6B7E` |
| `--pp-pulse-soft` | `#FDECEE` | `#3D1F26` |
| `--pp-turmeric` | `#E9A23B` | `#F2B85C` |
| `--pp-turmeric-soft` | `#FDF3E2` | `#3A2E19` |

**Semantic / status colours** (used only for status, alerts and validation):

| Token | Light | Dark | Used for |
|---|---|---|---|
| `--pp-success` | `#1E8A5F` | `#4CC28F` | ACTIVE, approved, saved |
| `--pp-warning` | `#B86E00` | `#E6A23C` | GRACE, expiring soon, PENDING |
| `--pp-danger` | `#C2362F` | `#F0716A` | BLOCKED, rejected, destructive actions, form errors |
| `--pp-info` | `#2F6FB0` | `#6EA8E0` | ON_HOLD, informational banners |
| `--pp-muted` | `#7A8B92` | `#7D8F96` | INACTIVE, EXPIRED, CANCELLED, DELETED |

Each semantic colour has a `-soft` background at ~10% (light) / ~18% (dark) for tags and banners.

**Chart series (Recharts):** Steps `--pp-pulse`, Sleep `#5B6CD9` (indigo, light) / `#8C99F0` (dark), Water `#2A9BB8`, Calories `--pp-turmeric`, Weight `--pp-primary`. Goal lines are dashed `--pp-border-strong`.

**Contrast rule:** all text on its background ≥ 4.5:1; large numbers (≥ 24 px) ≥ 3:1. Pulse `#E8445A` on white is 3.9:1, so it is **never used for small text**; use it for fills, rings and icons, with white text on Pulse fills only at ≥ 16 px semibold.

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

- **Spacing scale (4 px base):** 4, 8, 12, 16, 20, 24, 32, 40, 48, 64. Page padding: 16 px phone, 24 px tablet, 32 px desktop.
- **Radius hierarchy** (deliberately not one radius for everything):
  - `--pp-radius-sm: 6px` inputs, tags, table chips
  - `--pp-radius-md: 10px` buttons, admin cards, modals
  - `--pp-radius-lg: 18px` member cards, bottom sheets
  - `--pp-radius-pill: 999px` log quick-buttons, water counter, segmented filters
- **Elevation:** admin surfaces use borders, not shadows. Member area uses one shadow only, for floating elements (bottom tab bar, bottom sheet, FAB): `0 -1px 0 var(--pp-border), 0 8px 24px rgba(13, 74, 94, 0.10)` (light); dark uses border only.

### 3.4 Breakpoints

| Name | Min width | Behaviour |
|---|---|---|
| `xs` | 0 | Member baseline 360 px. Admin: sidebar becomes a drawer, tables become card lists |
| `sm` | 576 | |
| `md` | 768 | Member content max-width 520 px, centred |
| `lg` | 992 | Admin sidebar visible (collapsible) |
| `xl` | 1200 | Admin dashboards go 4-up KPI row |
| `xxl` | 1600 | Admin content max-width 1440 px |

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
    colorSuccess: '#1E8A5F',
    colorWarning: '#B86E00',
    colorError: '#C2362F',
    colorInfo: '#2F6FB0',
    colorBgLayout: '#F5F7F8',
    colorBgContainer: '#FFFFFF',
    colorBorder: '#DCE3E6',
    colorBorderSecondary: '#E8EDEF',
    colorText: '#1C2A31',
    colorTextSecondary: '#52646C',
    colorTextTertiary: '#7A8B92',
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
    colorSuccess: '#4CC28F',
    colorWarning: '#E6A23C',
    colorError: '#F0716A',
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
    Button: { primaryShadow: 'none', fontWeight: 600, primaryColor: '#0B2530' },
  },
};
```

Theme selection: `system` (default, follows `prefers-color-scheme`) / `light` / `dark`, kept in a Zustand UI store and mirrored to `<html data-theme>`. UI preferences (theme, collapsed sidebar) may be persisted in localStorage; the access token never is (spec 11.5).

### 3.7 CSS variables (paste into `src/app/tokens.css`)

```css
:root {
  --pp-bg:#F5F7F8; --pp-surface:#FFFFFF; --pp-surface-raised:#FFFFFF;
  --pp-border:#DCE3E6; --pp-border-strong:#B8C5CB;
  --pp-text:#1C2A31; --pp-text-secondary:#52646C; --pp-text-tertiary:#7A8B92;
  --pp-primary:#0D4A5E; --pp-primary-hover:#13657F; --pp-primary-soft:#E6F0F3;
  --pp-pulse:#E8445A; --pp-pulse-soft:#FDECEE;
  --pp-turmeric:#E9A23B; --pp-turmeric-soft:#FDF3E2;
  --pp-success:#1E8A5F; --pp-warning:#B86E00; --pp-danger:#C2362F; --pp-info:#2F6FB0; --pp-muted:#7A8B92;
  --pp-sleep:#5B6CD9; --pp-water:#2A9BB8;
  --pp-radius-sm:6px; --pp-radius-md:10px; --pp-radius-lg:18px; --pp-radius-pill:999px;
  --pp-font-display:'Anek Latin','Anek Devanagari','Mukta',system-ui,sans-serif;
  --pp-font-body:'Mukta','Noto Sans Devanagari',system-ui,-apple-system,'Segoe UI',sans-serif;
  --pp-tabbar-h:64px;
}
:root[data-theme="dark"] {
  --pp-bg:#121D22; --pp-surface:#1A272E; --pp-surface-raised:#22323A;
  --pp-border:#2E4049; --pp-border-strong:#41565F;
  --pp-text:#EEF2F3; --pp-text-secondary:#A9B8BE; --pp-text-tertiary:#7D8F96;
  --pp-primary:#5FB3CC; --pp-primary-hover:#7CC4D9; --pp-primary-soft:#173B47;
  --pp-pulse:#FF6B7E; --pp-pulse-soft:#3D1F26;
  --pp-turmeric:#F2B85C; --pp-turmeric-soft:#3A2E19;
  --pp-success:#4CC28F; --pp-warning:#E6A23C; --pp-danger:#F0716A; --pp-info:#6EA8E0; --pp-muted:#7D8F96;
  --pp-sleep:#8C99F0; --pp-water:#5CC0DA;
}
.pp-stat { font-family:var(--pp-font-display); font-variation-settings:'wdth' 87.5; font-weight:700; font-variant-numeric:tabular-nums; }
:lang(hi) body { line-height:1.6; }
@media (prefers-reduced-motion: reduce) { *,*::before,*::after { animation-duration:.01ms!important; transition-duration:.01ms!important; } }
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

Restraint: one orchestrated moment per surface, everything else answers a user action.

| Where | Motion | Duration / easing |
|---|---|---|
| Member Home, first load of the day | Today Pulse ring fills from 0 to value, number counts up | 700 ms, `cubic-bezier(.2,.8,.2,1)`. Only once per day (session flag) |
| Goal hit / badge earned | Ring segment flashes Turmeric, flame icon pops (scale 1 → 1.15 → 1), short bottom sheet with badge | 400 ms |
| Log saved | Button morphs to check, toast slides up from above tab bar | 180 ms |
| Water counter tap | Glass fills one step | 150 ms |
| Buddy typing | Three-dot pulse inside bubble | Loops until reply |
| Loading / WakingUp | Pulse trace draws left to right repeatedly | 1.2 s loop |
| Page transitions | None (instant). Skeletons fill the space | — |

No hover lift on cards, no scroll-triggered entrances. All motion disabled under `prefers-reduced-motion`.

---

## 6. Layouts

### 6.1 PublicLayout
Centred column, max-width 480 px (forms) or full-width (landing). Small logo top-left, language toggle (EN / हिं) top-right. Chalk background, white form surface with `radius-lg` on ≥ sm, edge-to-edge on xs.

### 6.2 AdminLayout (Platform, Owner, Branch)

```
┌───────────────────────────────────────────────────────────────────────┐
│ [≡] PulsePort   Iron Temple Fitness ▾ / Branch: All branches ▾   🔔 3 (AV)│  ← header 56px
├──────────────┬────────────────────────────────────────────────────────┤
│ Dashboard    │ [Grace banner — only when X-Gym-Status: GRACE]          │
│ Approvals  4 │  Page title                         [Secondary] [Primary]│
│ Members      │  ─────────────────────────────────────────────────────  │
│ Renewals   7 │  Filters row (search, selects, segmented)                │
│ Inactive     │                                                         │
│ Import       │  Content (table / cards / form)                          │
│ Announcements│                                                         │
│ Attendance   │                                                         │
│ QR poster    │                                                         │
│ ──────────── │                                                         │
│ Settings     │                                                         │
└──────────────┴────────────────────────────────────────────────────────┘
  sider 232px (collapsed 72px; drawer on < lg)
```

- **Header:** logo, context switcher (Gym Owner: branch selector "All branches / Branch name"; Platform Admin: none), notification bell with unread count, avatar menu (profile, language, theme, change password, log out).
- **Sider:** role-specific menu (section 8). Count badges on Approvals and Renewals use `warning-soft` background with warning text, not red.
- **Page header:** title (h2) left, actions right. Max two visible buttons; extra actions in a `More` dropdown. Destructive actions never sit in the header — they go in the detail page's "Danger zone" card.
- **Phone (< lg):** sider → drawer; tables → stacked list cards (name, code, status tag, one key value, chevron); primary action becomes a sticky bottom button.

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

- Five tabs: **Home, Log, Buddy, Progress, Profile**. Log tab icon sits in a 44 px Pulse circle (the one filled colour in the bar) because logging is the primary job.
- Content max-width 520 px centred on ≥ md, so it stays app-like on desktop.
- Respect `env(safe-area-inset-bottom)` for installed PWA on iPhone.
- Membership alert and Grace banners appear at the top of Home only, not on every tab.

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
| `FilterBar` | Search + filters for list pages | `search`, `filters[]`, `onChange` | Debounced search (300 ms), filters sync to URL query |
| `DataTable` | Wrapper on AntD `Table` with server pagination, empty state, phone card fallback | `columns`, `query`, `mobileRender` | Page size 20 default, max 100 |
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

### 7.2 Member components

| Component | Purpose | Spec |
|---|---|---|
| `TodayPulse` | **The signature element.** Three concentric rings: outer Steps (Pulse), middle Sleep (sleep indigo), inner Water (water blue). Centre: steps number `stat-xl`, "of 8,000 steps" caption | 220 px on 360 width. Track colour `--pp-border`. Ring stroke 14 / 12 / 10 px, round caps. Over 100% → ring completes and a Turmeric tick appears at 12 o'clock. Tap a ring → jumps to that field on Log tab |
| `MetricChip` | Small row under the ring: icon + value + goal | Three chips: "7 h 20 m sleep", "5 / 8 glasses", "350 est. kcal". Under-goal = neutral text, never red |
| `StreakTrace` | Last 14 days as a pulse line: a peak for each logged day, flat for missed | Peaks in Turmeric, current streak number + flame on the right ("5-day streak"). Missed days are flat neutral, never red |
| `BuddyCard` | Home preview of today's Buddy message | Buddy avatar (speech bubble mark), buddy name, message in `body-lg`, "Chat with {name}" text button |
| `MembershipAlert` | Days-left warning | Shows when ≤ 7 days left: warning-soft card "Your membership ends in 3 days (Mon, 12 Oct). Renew at reception." Expired → muted card + "Renew at reception to keep tracking with your gym" |
| `QuickStepper` | Big numeric input for steps | 56 px tall input with `stat-lg` digits, +500 / +1000 pill buttons, numeric keyboard (`inputMode="numeric"`), range 0 to 100,000 |
| `SleepPicker` | Sleep and wake times | Two large time fields ("Slept at", "Woke up at") + computed duration shown live ("7 h 20 m"). Handles crossing midnight |
| `WaterCounter` | Glasses of water | Row of 8 glass icons (goal-based), tap to fill; − / + pills; number in `stat-lg` |
| `WorkoutRow` | Add workout | Workout type select (searchable, from `/me/workout-types`) + minutes stepper (1 to 600) + live "≈ 350 est. kcal" caption; list of today's workouts with edit / delete |
| `WeightInput` | Weight entry | kg with one decimal, shows last value and date |
| `DatePills` | Choose which day to log | Today + previous 6 days as pills; older dates not shown (7-day edit rule) |
| `ChatBubble` | Buddy / member message | Member: right, Harbour fill, white text, `radius-lg` with 6 px tail corner. Buddy: left, surface with border, avatar. Max width 80% |
| `ProposalCard` | Buddy log proposal | Inside the Buddy bubble: "Save this?" title, list of detected values with icons (each editable inline), primary **Save log** + text **Edit in form** + text **Not now**. Out-of-range values shown with danger outline and cannot be saved |
| `UsageMeter` | Remaining Buddy messages | Small caption above input: "14 of 20 messages left today". At 0: input disabled, limit template message, quick log button |
| `BadgeTile` | Badge in grid | Earned: Turmeric-soft bg, icon, name, date. Locked: muted outline, how to earn ("Log 7 days in a row") |
| `ProgressChart` | Recharts wrapper | Range segmented (Week / Month / 3 months); bars for steps, line for weight, bars for sleep; dashed goal line; tooltip with exact values; average row beneath |

### 7.3 Admin components

| Component | Purpose | Spec |
|---|---|---|
| `ApprovalCard` | Pending registration | Name, phone, email, registered date, branch; inline **Plan** select + **Start date** picker (default today) + **Approve member** primary + **Reject** text-danger. Bulk select not in v1 |
| `MemberHeader` | Member detail top | Avatar initials, name, member code (copyable), status tag, membership tag with days left, branch, actions (Renew, Transfer [owner], Deactivate in More) |
| `MemberHealthPanel` | Admin view of member activity | Steps, workouts, est. calories, weight trend charts; **sleep shown as weekly average only** (privacy rule). Caption: "Detailed sleep times are private to the member." |
| `PlanLimitMeter` | Branch / member usage vs plan | "2 of 3 branches used" progress bar; at limit → warning and "Upgrade plan" info |
| `GymLifecycleTimeline` | Platform gym detail | Horizontal status path PENDING → ACTIVE → GRACE → BLOCKED with current state highlighted and timestamps |
| `DangerZone` | Destructive gym actions | Bordered `danger` card at bottom of gym detail: Hold, Block, Export data, Schedule deletion, Delete permanently. Each disabled with tooltip when the state machine forbids it (e.g. "Block the gym before scheduling deletion") |
| `ImportWizard` | Bulk import | 3 steps (this is a real sequence, so numbering is used): 1 Download template, 2 Upload file (drag-drop, .xlsx, max 5 MB), 3 Result: "142 imported, 6 rejected" + Download rejected rows |
| `AttendanceDesk` | Check-in by member code | Large code input with autofocus and autocomplete from member list, Check in button, today's live list with Check out actions |
| `RenewalRow` | Renewals list item | Member, plan, end date, days left (tag: ≤ 1 day danger-soft, ≤ 3 warning-soft, ≤ 7 neutral), **Renew** button opens drawer |

---

## 8. Screen inventory

Format per screen: **Route · Purpose · Layout · Content · States**. All screens need loading (skeleton), empty, error and Hindi variants.

### 8.1 Public

**Landing** · `/` · Sell PulsePort to gym owners.
- Hero: left-aligned headline "Run every branch of your gym from one place." Sub: "Members join by scanning a QR, log their day in 30 seconds, and stay motivated with a buddy that speaks their language." CTAs: **See pricing**, **Log in**. Right side: a phone frame showing Member Home (TodayPulse) next to a laptop frame showing the Branch dashboard — the product itself is the hero.
- Sections: How it works (Scan → Approve → Track, a real 3-step sequence), For gym owners, For members, Pulse Buddy (sample Hinglish chat), Pricing (cards from `/public/subscription-plans`: name, monthly/yearly toggle, price in ₹, branches, members, Buddy included yes/no), Contact, footer with Privacy policy and Terms (required before launch).

**Login** · `/login` · Email or phone + password, **Log in**, Forgot password link. Error inline under form: "Email/phone or password is incorrect." Phone shared by several accounts (`PHONE_LOGIN_AMBIGUOUS`): inline "This phone number is used by more than one account. Log in with your email." Rate-limited (5 attempts per 15 minutes per account): "Too many attempts. Try again in 15 minutes." When the response has `mustChangePassword: true` (first login of a Branch Admin, a reset by the Gym Owner, or the initial Platform Admin), go straight to **Change password**; every other API call returns `PASSWORD_CHANGE_REQUIRED` until it is done.

**Change password (forced)** · `/change-password` · Shown after login when `mustChangePassword` is true, and from Profile / account menu otherwise. Current password, new password (min 8), confirm. On success the response carries a new access token; continue to the role's home.

**Forgot / Reset password** · `/forgot-password` · Step 1 email → always "If an account exists for r***@gmail.com, we've sent a 6-digit code" (the backend never reveals whether the email exists; 3 code requests per hour per email). Step 2: OTP (6 boxes, auto-advance, paste support) + new password + strength hint (min 8 characters). The code expires after 10 minutes and allows 5 attempts; after a successful reset all sessions are signed out and the user logs in again.

**Gym registration** · `/register-gym/:token` · Long form in three sections on one page with sticky section nav on desktop: *Your gym* (name, city, state, address — the backend takes no separate gym phone; the owner's phone is the gym's contact number), *First branch* (name, city, address, phone optional, "Same as gym address" checkbox), *Your account* (owner name, email, 10-digit mobile, password 8–72 characters). On load call `GET /public/gym-registration/{token}`; invalid token → full-page "This registration link is not valid. Ask PulsePort for a new one." Duplicate owner email → field error on email. Success → Approval pending page. Limited to 5 registrations per hour per IP (`RATE_LIMITED`).

**Member join** · `/join/:branchQrToken` · The "front door". Top: branch card with gym name (h1) and branch name + city, plus "Not your branch? Don't submit — ask reception for the right poster." Form: full name, phone (+91 prefix, 10 digits), email, gender (optional), date of birth (optional), password. Consent: required checkbox "I agree to PulsePort storing my health and activity data for my own tracking and my gym's member management" with "Read privacy policy" link. **Join {gym name}**. On load call `GET /public/join/{token}`: unknown token (404) → full-page "This join link is not valid. Ask the gym for the current QR poster."; `acceptingRegistrations: false` → full-page message by `unavailableReason` (`BRANCH_INACTIVE`: "This branch isn't taking registrations. Contact the gym."; `GYM_UNAVAILABLE`: "This gym isn't taking registrations right now."). Submitting without consent returns `CONSENT_REQUIRED` (keep the form, highlight the checkbox); a registered email returns `DUPLICATE` on `email` ("This email already has an account. Log in instead."). Success → Approval pending page with "{gym} · {branch} will review your registration". 5 registrations per hour per network (`RATE_LIMITED`).

**Set password** · `/set-password?token=…` · Opened from the email sent to imported members (and future staff invitations). New password + confirm (8–72 characters), **Set password**. `POST /auth/set-password`; an unknown, used or expired link returns a `token` field error → full-page "This link is invalid or has expired. Ask your gym to send a new one." Success → `/login` with toast "Password set. Log in with your email." Imported members still have to accept the health-data consent before logging activity (Phase 3).

**Approval pending** · `/pending` · Illustration (pulse trace flat line with a dot waiting), "Your registration is waiting for approval", sub: "{Gym/Branch} will review it soon. You'll get an email once you're approved." Log out button.

**Service unavailable** · `/unavailable` · Variant by error code: blocked / on hold / deletion scheduled. "{Gym name}'s PulsePort service is paused. Contact your gym owner." (owner sees: "Contact PulsePort to renew or reactivate.") Log out.

### 8.2 Platform Admin (`/platform/*`)

Sider: Dashboard, Gym requests (count), Gyms, Renewals due (count), Subscription plans, Masters (Workout types, Buddy templates), AI usage, Audit log, Settings.

| Screen | Content |
|---|---|
| **Dashboard** | Data: `GET /platform/dashboard` (13.2). ActionStrip: Gym requests (`pendingRequests`), Expiring in 15 days (`renewalsDueIn15Days`), In grace and Blocked (from `gymsByStatus`). KPI row: Total gyms (`totalGyms`, excludes deleted and rejected), Active gyms, Revenue this month (₹), Revenue this year. Chart: gyms by status (horizontal bar). Lists: Renewals due (top 5, from `GET /platform/renewals-due?days=15`), Inactive gyms (`inactiveGymList`, "No logins for 14 days", count `inactiveGyms`). *Not provided by the backend yet:* total members across gyms, monthly revenue series, AI usage — leave these out of the MVP screen |
| **Gym requests** | List of PENDING gyms (`GET /platform/gyms?status=PENDING`; card per request: gym, city, owner, first branch, submitted). Detail drawer → **Plan** select (active plans only) + **Start date** + optional amount paid and payment note + **Approve gym** / **Reject** (ReasonModal, reason required). Approval issues the gym code and first branch code and emails the owner |
| **Gyms list** | DataTable: code, name, city, branches, members, plan, expiry, status. Filters: status (segmented), city, search |
| **Gym detail** | MemberHeader-like gym header + GymLifecycleTimeline. Tabs: Overview (contacts, plan limits used), Branches, Subscription history (table + **Record renewal**), Usage (members, AI). DangerZone at bottom |
| **Record renewal drawer** | Plan, start date (defaults to day after current end), end date (auto), amount paid (₹), payment note (mode, reference). Toast "Renewal recorded. {Gym} is active until 9 Oct 2027." |
| **Subscription plans** | Table + create/edit drawer: name, cycle, price, max branches, max members (blank = unlimited), Buddy included switch, Buddy daily limit (disabled when switch off), active switch |
| **Renewals due** | Days filter (7 / 15 / 30), table with RenewalRow pattern |
| **Workout types** | Editable table (`/platform/workout-types`): name, MET (one decimal, 0.1–25), active. Seeded with the 20 types of spec Appendix A. Helper text: "Changing a MET value affects workouts logged from now on; saved workouts keep their calories." |
| **Buddy templates** | Table filtered by category + language; editor shows placeholders as chips ({name}, {steps}, {streak}) and a live preview bubble |
| **AI usage** | Per gym per day: requests, tokens; date range |
| **Audit log** | Filters: gym, action, date range. Rows: time, actor (name and role, or "System" for the daily job), action, target, gym. Expandable row shows the `details` object as a readable key/value list (the backend records the changed values and context, not a before/after diff) |
| **Settings** | Grace days, deletion retention days, chat retention days (numeric inputs with helper text); Registration QR card with QRPosterPreview and download PNG / PDF |

### 8.3 Gym Owner (`/owner/*`)

Sider: Dashboard, Branches, Branch admins, Members, Approvals, Renewals, Membership plans, Transfers, Reports, My subscription + all Branch Admin screens via the header branch selector.

| Screen | Content |
|---|---|
| **Dashboard** | Data: `GET /manage/dashboard?branchId=` (13.2.11). Branch selector (All / single). ActionStrip: Pending approvals, Renewals in 7 days (`renewalsDueThisWeek`), Inactive 7+ days (Phase 5; hide until available). KPIs: Active members, New this month, Expiring this week, Active today. Branch comparison table (active members, renewals due, activity rate) with bar sparkline. Activity trend chart (members who logged per day, 30 days) |
| **Branches** | Card grid (one card per branch — branches are genuinely parallel items): name, code, city, status, attendance switch, **QR poster**, **Edit**, **Deactivate / Activate** (ConfirmDangerModal for deactivate: "Admins and members of {branch} will lose access immediately."). PlanLimitMeter at top from `GET /owner/subscription` (`usage.branchesUsed` / `usage.branchesMax`); **Add branch** disabled at the limit with "Upgrade your plan to add more branches". Only *active* branches count; reactivating a branch also needs a free slot (`PLAN_LIMIT_REACHED`). Member count per branch is not in the branch API yet |
| **Branch admins** | Table: name, email, branch, status, last login; filters: branch, status. Create drawer: full name, email, phone (optional), branch (active branches only). The admin receives a temporary password by email and must change it at first login; show toast "{name} was added. Sign-in details were emailed." More menu: **Change branch** (signs the admin out everywhere), **Disable / Enable**, **Reset password** (emails a new temporary password, signs the admin out; only for enabled admins). The sign-in email cannot be edited: disable and create a new admin instead |
| **Members** | DataTable across branches with branch filter; columns: code, name, branch, membership, days left, last active, status. Row action **Transfer** |
| **Transfer modal** | Member summary, destination branch select, reason (required). If plan is single-branch: inline warning "This member's plan is valid only at {branch}. Assign a plan for {new branch}." + plan select |
| **Membership plans** | Table: name, access ("This branch only: Arera Colony" / "All branches"), duration, price ₹, status. Drawer form with access radio |
| **Transfers** | History table |
| **Reports** | Report cards: Members, Renewals, Branch summary, Activity; each with date range + branch + **Download Excel** / **Download PDF** |
| **My subscription** | Plan card (name, cycle, expiry, days left), PlanLimitMeters for branches and members, Buddy included, renewal instructions ("Renew by contacting PulsePort. Payment is collected offline.") |

### 8.4 Branch Admin (`/branch/*`)

Sider: Dashboard, Pending approvals, Members, Renewals, Inactive members, Bulk import, Announcements, Attendance (only if enabled), QR poster.

**Dashboard wireframe (desktop):**

```
┌────────────────────────────────────────────────────────────────────┐
│ Good morning, Neha · Arera Colony branch                              │
│ ┌─Needs action────────────────────────────────────────────────────┐ │
│ │ 4 pending approvals   7 renewals this week   2 end today  12 inactive│ │
│ └─────────────────────────────────────────────────────────────────┘ │
│ [Active members 248] [Logged today 96] [New this month 18] [Expired 9]│
│ ┌ Activity trend (30 days) ──────────────┐ ┌ Ending today ─────────┐ │
│ │ ▁▂▃▅▆▅▇▆▅▇█▆▅▆▇                        │ │ Rahul S.   Renew      │ │
│ └────────────────────────────────────────┘ │ Priya K.   Renew      │ │
│ ┌ Recent registrations ──────────────────────────────────────────┐ │
└────────────────────────────────────────────────────────────────────┘
```

(Note: the greeting line is the one place a middle dot is acceptable because it separates a name from a context; do not reuse the pattern elsewhere.)

| Screen | Content |
|---|---|
| **Pending approvals** | ApprovalCard list, oldest first (`GET /manage/approvals`): name, phone, email, gender, age from date of birth, registered time, branch (owner view). **Approve** drawer: membership plan (from `GET /manage/membership-plans?active=true`; only plans valid at the member's branch can be chosen), start date (default today; allowed 30 days back to 90 days ahead), end date shown as start + duration − 1, amount ₹ and notes (optional). Toast "{name} approved. Member code {code}." **Reject**: ReasonModal (required, max 500). `PLAN_LIMIT_REACHED` → modal "Your gym has reached its member limit ({n}). Contact the gym owner." Empty: "No pending approvals. New registrations from your branch QR will appear here." + **Download QR poster** |
| **Members** | DataTable (`GET /manage/members`): code, name, phone, membership tag (`membershipState`) + days left, status. Filters: membership state (Active / Expiring / Expired), status (Active / Inactive), search (name, code, email or phone). "Last log" arrives with health tracking (Phase 3) |
| **Member detail** | MemberHeader (`GET /manage/members/{id}`); tabs: Overview (contact, emergency contact, profile; **Edit** drawer: name, phone, gender, date of birth, emergency contact — email is read-only; **Deactivate / Activate** with ConfirmDangerModal "{name} will be signed out immediately"), Membership (history from `GET /manage/members/{id}/memberships`, cancelled rows greyed with reason; **Renew membership**; row action **Cancel** with ReasonModal), Activity (MemberHealthPanel from `GET /manage/members/{id}/health?from=&to=`: steps, water, est. calories and workout-minute series, averages, 10 recent workouts, weight trend; sleep shown only as the average — no per-day sleep, D14), Attendance (if enabled, Phase 4) |
| **Renew drawer** | Plan select (branch + all-branch plans, active only), start date (leave empty to start the day after paid-up coverage ends, or today if expired; an overlapping date returns a `startDate` field error with the first free date), end date = start + duration − 1 shown read-only, amount ₹, notes. Toast "Membership renewed until 12 Jan 2027" |
| **Renewals** | Segmented: Today / 3 days / 7 days, from `GET /manage/renewals-due?days=3` and `?days=7` (the minimum is `days=1`; for Today show the rows with `daysLeft` 0); RenewalRow list with **Renew** opening the Renew drawer. Renewed members drop off the list |
| **Inactive members** | Days filter (7 / 14 / 30), list with last active date, phone (tap-to-call on phone), WhatsApp is out of scope so no button |
| **Bulk import** | ImportWizard (7.3). Step 1: **Download template** (`GET /manage/members/import/template`; columns per spec Appendix D, rules on its Instructions sheet). Step 2: upload (.xlsx only, max 2 MB, max 1000 members; owners choose the branch, Branch Admins import into their own). Step 3 result: "{imported} imported, {rejected} rejected", table of the first 100 rejected rows (row number, email, reason) and **Download error file** (available for 1 hour) to fix and re-upload just those rows. Note: imported members get an email to set their password; Brevo's free plan sends 300 emails per day, so very large imports finish their emails the next day |
| **Announcements** | List with expiry; create drawer: title, message (max 500), expires on. Owner additionally sees "Send to all branches" switch |
| **Attendance** | AttendanceDesk; date picker for history |
| **QR poster** | QRPosterPreview + Download PNG / Download PDF + printing tip "Print on A4 and place at reception at eye level". A Branch Admin can only download their own branch's QR; the Gym Owner can download any branch of the gym |

**QR poster (PDF, A4 portrait):** generated by the backend (`GET /manage/branches/{id}/qr-poster`), so the frontend only previews and downloads it. Current layout: "PulsePort" wordmark; headline "Scan to join" with the Hindi line "जुड़ने के लिए स्कैन करें"; subtitle "{gym name} · {branch name}"; QR code about 10 × 10 cm; the join URL in small text; three bilingual steps ("Open your phone camera / अपने फ़ोन का कैमरा खोलें", "Scan the QR code / QR कोड स्कैन करें", "Fill the form and wait for approval / फ़ॉर्म भरें और मंज़ूरी का इंतज़ार करें"); tagline "Scan. Join. Track. Thrive." Fonts: Noto Sans and Noto Sans Devanagari, embedded (decision D20), every line centred. A Harbour top band and brand fonts (Anek / Mukta) are a possible later visual refresh of the backend template; agree changes with the backend team. The QR (PNG, `GET /manage/branches/{id}/qr`) never changes for the life of the branch.

### 8.5 Member (`/app/*`)

**Home wireframe (360 px):**

```
┌──────────────────────────────┐
│ PulsePort            🔔 (RS) │
│ Good morning, Rohit          │  h1
│ Fri, 9 Oct                   │  caption
│ ┌ Membership ends in 3 days ┐│  only when ≤ 7 days
│                              │
│        ╭───────────╮         │
│      ╭─│  6,240    │─╮       │  TodayPulse rings
│      │ │ of 8,000  │ │       │
│      ╰─╰───────────╯─╯       │
│ [🌙 7h 20m] [💧 5/8] [🔥 350] │  MetricChips
│                              │
│ 🔥 5-day streak  ╱╲_╱╲╱╲_╱╲╱╲ │  StreakTrace (Turmeric)
│                              │
│ ┌ Buddy ───────────────────┐ │
│ │ Kal 9,200 steps! Aaj bhi  │ │
│ │ waisa hi karte hain 💪    │ │
│ │ Chat with Buddy          │ │
│ └──────────────────────────┘ │
│ Announcements (1)            │
│ Gym closed on Dussehra, 20 Oct│
├──────────────────────────────┤
│ ⌂    (＋)   💬    📈    👤    │
└──────────────────────────────┘
```

- Data from one call: `GET /me/home`. Skeleton matches this layout exactly.
- Not logged yet today: ring empty, centre shows "0 steps" and a **Log today** Pulse button under the ring instead of the chips.
- Consent missing (`CONSENT_REQUIRED`): Home replaced by a consent card; logging blocked until accepted.

**Log** · Single scrolling form, sections in order of frequency: DatePills → Steps (QuickStepper, hint "Copy from your phone's health app") → Sleep (SleepPicker) → Water (WaterCounter) → Workouts (WorkoutRow list + **Add workout**) → Weight (WeightInput, collapsed by default). Sticky bottom **Save log** (Pulse fill, white text, full width, above tab bar). Secondary link at top: "Rather type it? Tell Buddy". After save: Buddy reaction toast (template) + streak update. Goal: whole flow in < 30 s. Backend (section 13.2.8): the day is `GET /me/logs/daily?date=`; **Save log** is `PUT /me/logs/daily/{date}` (steps, sleep, water — sending null clears a value), workouts are separate calls (`POST/PUT/DELETE /me/workouts`), weight is `POST /me/weights`. DatePills show today and the 6 previous days only (D18; older days read-only, response `editable: false`). Without health-data consent every save returns `CONSENT_REQUIRED` → open the consent dialog (Settings toggle `healthDataConsent`). Calories are never entered: show `totalCaloriesBurned` as "Est. calories".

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

**Progress** · Range segmented (Week / Month / 3 months) = `GET /me/progress?range=week|month|3months`. Charts: Steps (bars + goal line), Sleep (bars, hours), Est. calories (bars), Weight (line, from `weights`). Averages row ("Avg 6,850 steps/day", averages over logged days only). Weekly recap card (generated on first open: show skeleton text lines while loading, then Buddy-voiced recap). Badges grid (BadgeTile) with streak stats: current and longest streak.

**Profile** · Header (initials avatar, name, member code copyable, gym + branch). Groups as list rows with chevrons:
- Membership: plan, ends on, days left, history.
- Goals: steps, sleep, water.
- Settings: App language (English / हिंदी), Theme (System / Light / Dark), Buddy language (Hinglish / Hindi / English), Buddy name (max 30 chars), Pulse Buddy on/off, Consents (view, withdraw AI consent).
- Notifications, Attendance (if enabled), Install app (shows platform-specific instructions when not installed), Download my data, Delete account (ConfirmDangerModal: "Your gym will process the request. Your data will be permanently deleted."), Change password, Log out.

---

## 9. System states and error mapping

| Backend signal | UI behaviour |
|---|---|
| `/health` > 3 s on app load | `WakingUpScreen`, retry with backoff (1 s, 2 s, 4 s, 8 s), after 30 s show "Still waking up. Check your connection or try again." + **Try again** |
| `TOKEN_EXPIRED` | Silent refresh, retry once; parallel requests queued. If refresh fails → `/login` with toast "Your session ended. Log in again." |
| `TOKEN_INVALID` (401) | No refresh attempt for the failed call. Clear the in-memory token, try one silent refresh on the next navigation; if that fails → `/login`. The backend sends it when the token is malformed or revoked, and also when the account changed since sign-in (moved to another branch, password reset by the gym owner): show the API `message` as a toast, e.g. "Your branch has changed. Please sign in again." |
| `PASSWORD_CHANGE_REQUIRED` (403) | Redirect `/change-password`; only change-password, `/auth/me` and logout work until it is done |
| `PHONE_LOGIN_AMBIGUOUS` (400) | Inline on the login form: "This phone number is used by more than one account. Log in with your email." |
| `GYM_REJECTED` (403) | Full page: "Your gym registration wasn't approved" + reason from API |
| `INVALID_STATUS_TRANSITION` (422) | Toast with the API `message` (e.g. "Branch is already INACTIVE", "Coverage has ended. Record a renewal first."); refresh the record |
| `ACCOUNT_PENDING` | Redirect `/pending` |
| `ACCOUNT_REJECTED` | Full page: "Your registration wasn't approved" + reason from API + "Contact {gym} reception" |
| `ACCOUNT_INACTIVE` | Full page: "Your account is inactive. Contact your gym." Can arrive in the middle of a session: disabling an account takes effect on the user's next request |
| `GYM_BLOCKED` / `GYM_ON_HOLD` / `GYM_PENDING_DELETION` | Redirect `/unavailable` with variant |
| `X-Gym-Status: GRACE` | Non-dismissible warning StatusBanner in AdminLayout: "Your PulsePort subscription expired on 9 Oct. Service continues until 16 Oct. Renew to avoid interruption." Members see nothing |
| `BRANCH_INACTIVE` | Full page: "This branch is inactive. Contact your gym owner." Returned at login, at refresh and on any request (Branch Admins and Members of a deactivated branch, effective immediately) |
| `FORBIDDEN` | `ErrorResult` 403 "You don't have access to this page." + Go to dashboard |
| `NOT_FOUND` | `ErrorResult` 404 / inline "This member doesn't exist or isn't in your branch." |
| `VALIDATION_ERROR` | Field errors from `fieldErrors[]` mapped to form fields; scroll to first error |
| `DUPLICATE` | Field-level error on the duplicated field |
| `PLAN_LIMIT_REACHED` (422) | Modal with the API `message` (e.g. "Your plan allows 3 active branches. Upgrade your plan to add more.") + "Contact PulsePort to upgrade." Also returned when the gym has no current subscription |
| `CONSENT_REQUIRED` | Open consent dialog |
| `AI_DISABLED` | Buddy info card (8.5) |
| `AI_LIMIT_REACHED` | Limit template bubble + quick log button |
| `RATE_LIMITED` (429) | Read the `Retry-After` header (seconds). Login: inline "Too many attempts. Try again in {n} minutes." Elsewhere: toast with the API `message` — either "Too many requests…" (a rate limit) or "The server is busy. Please try again in a few seconds." (overload guard). For GET requests, retry once automatically after `Retry-After` when it is 5 s or less; never auto-retry POST/PUT/PATCH |
| `INTERNAL_ERROR` | Toast / ErrorResult "Something failed on our side. Try again. Ref: {requestId}" |
| Offline (navigator.onLine false) | Thin top bar "You're offline. Changes will need a connection to save." Disable Save buttons |

**Toasts:** AntD `message`, top-centre on desktop, bottom above tab bar on member phone. Success 2.5 s, error stays 5 s. **Notifications (in-app)** use the drawer, never toasts.

---

## 10. Accessibility and quality floor

- WCAG 2.1 AA contrast (see 3.1 contrast rule). Never convey status by colour alone: StatusTag always has text; ring values always have numbers.
- Touch targets ≥ 44 × 44 px in member area, ≥ 36 px in admin.
- Visible focus ring: 2 px `--pp-primary` outline, 2 px offset, on every interactive element (do not remove AntD focus styles).
- All charts have a text summary (averages row) and accessible table fallback via `aria-describedby`.
- Forms: labels always visible (no placeholder-only fields), errors linked via `aria-describedby`.
- `prefers-reduced-motion` respected (3.7).
- Hindi: test every screen with `hi.json`; no fixed-width buttons; allow labels to wrap to two lines in tables.
- Performance: member route bundle < 250 KB gzipped (lazy-load admin areas and Recharts); fonts via `display=swap`, preconnect to Google Fonts; LCP < 2.5 s on Moto G-class device on 4G.
- PWA: install prompt shown on Profile → Install app and once on Home after 3rd visit (dismissible, not repeated for 30 days).

---

## 11. Visual QA checklist (per screen, part of Definition of Done)

- [ ] Works at 360 px, 768 px and 1440 px
- [ ] Light and dark mode both checked; no hard-coded colours
- [ ] English and Hindi both checked; no clipped or overflowing text
- [ ] Loading skeleton, empty state, error state implemented
- [ ] Copy follows section 4 (sentence case, action-named buttons, no "Submit")
- [ ] Status shown with `StatusTag`, display names from 4.4
- [ ] Pulse colour used only for member effort; Turmeric only for streaks/badges
- [ ] Destructive actions use `ConfirmDangerModal`
- [ ] Keyboard navigation and visible focus
- [ ] Error codes handled per section 9

---

## 12. Design deliverables and priority (aligns with spec roadmap)

| Priority | Phase | Screens to design first |
|---|---|---|
| P0 | 0 | Tokens, theme, logo, layouts (Public, Admin, Member), StatusTag, StatCard, DataTable, EmptyState, WakingUpScreen |
| P1 | 1 (MVP) | Login, forgot password, gym registration, member join, pending, unavailable; Platform: dashboard, gym requests, gyms, gym detail, plans, renewals, settings, audit log; Owner: dashboard, branches, branch admins, membership plans, my subscription; Branch: dashboard, approvals, members, member detail, renewals, bulk import, QR poster; Member: Home, Log, Progress (charts), Profile |
| P2 | 2 | Buddy chat + proposal card + consent, streaks and badges, inactive members, announcements, attendance, transfers |
| P3 | 3 | Reports, platform analytics and AI usage, data export / deletion, gym branding slot |

### Figma / file structure suggestion
`00 Foundations` (colour, type, spacing, icons) → `01 Components` (shared, member, admin) → `02 Public` → `03 Platform` → `04 Owner` → `05 Branch` → `06 Member` → `07 States` (errors, empty, loading, Hindi, dark).

---

## 13. Backend API reference

This section describes the backend as implemented on `master` (up to milestone M4.4: backend MVP complete). It is written for frontend developers. Field names are the exact Java record/class field names (Jackson default camelCase). Where the code is ambiguous this is stated explicitly.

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
| Public registration | `POST /api/v1/public/gym-registration/**` (and the future `/public/join/**`), per client IP | **5 per hour** | intervally |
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
| `CONSENT_REQUIRED` | 422 | Not returned yet (reserved for member features). |
| `AI_DISABLED` | 403 | Not returned yet (reserved for AI Buddy). |
| `AI_LIMIT_REACHED` | 429 | Not returned yet (reserved for AI Buddy). |
| `RATE_LIMITED` | 429 | Rate limits and overload, see 13.1.5. Always with `Retry-After`. |
| `PASSWORD_CHANGE_REQUIRED` | 403 | Any endpoint other than change-password, me, logout while the token has `mcp=true`. Route to the change-password screen. |
| `PHONE_LOGIN_AMBIGUOUS` | 400 | Login by phone number when more than one account has that phone. Ask for the email instead. |
| `INVALID_STATUS_TRANSITION` | 422 | Gym status action not allowed from the current status; branch or Branch Admin already in the requested status; resetting the password of a disabled Branch Admin; recording a subscription for a gym that is not `ACTIVE`/`GRACE`/`ON_HOLD`/`BLOCKED`; activating a gym without coverage. |
| `GYM_REJECTED` | 403 | Login, or a request with a stale token, when the gym is `REJECTED`. (A rejected owner normally gets `ACCOUNT_REJECTED` first.) |
| `INTERNAL_ERROR` | 500 | Unexpected server error. |

The frontend redirects `ACCOUNT_PENDING`, `GYM_BLOCKED`, `GYM_ON_HOLD`, `GYM_PENDING_DELETION` to public pages (CLAUDE.md). `ACCOUNT_REJECTED`, `GYM_REJECTED`, `ACCOUNT_INACTIVE` and `BRANCH_INACTIVE` also need a user-facing message; the code does not prescribe a page.

#### 13.1.7 Roles and URL areas

| Area | Allowed roles | Wrong role | No token |
|---|---|---|---|
| `/api/v1/health` | anyone | – | – |
| `/api/v1/auth/**` | anyone for login, refresh, logout, forgot-password, reset-password; any signed-in role for `me` and `change-password` | – | `401 TOKEN_INVALID` on `me` / `change-password` |
| `/api/v1/public/**` | anyone | – | – |
| `/api/v1/platform/**` | `PLATFORM_ADMIN` | `403 FORBIDDEN` | `401 TOKEN_INVALID` |
| `/api/v1/owner/**` | `GYM_OWNER` | `403 FORBIDDEN` | `401 TOKEN_INVALID` |
| `/api/v1/manage/**` | `GYM_OWNER`, `BRANCH_ADMIN` | `403 FORBIDDEN` | `401 TOKEN_INVALID` |
| `/api/v1/internal/**` | caller with the `X-Cron-Key` secret (not the frontend) | – | `401 INVALID_CREDENTIALS` without a valid key |

The role check runs before request validation, so a caller without the role never sees validation errors. `MEMBER` has no endpoints yet apart from `/auth/**`.

Tenant scoping: the gym (and, for Branch Admins, the branch) always comes from the access token, never from the request. Lists are filtered centrally. A single resource of another gym (or, for a Branch Admin, another branch of the same gym) returns **`404 NOT_FOUND`, never 403**, exactly like a non-existent id. Filter parameters that point outside the caller's scope (e.g. `?branchId=` of another gym) simply return an empty list.

---

### 13.2 Endpoints

Endpoint count: 48.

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
- `status`: `PENDING` | `ACTIVE` | `REJECTED` | `INACTIVE`. `uiLanguage`: `en` | `hi` (no endpoint changes it yet).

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
- Errors: generic only.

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

- `actorRole` is a `Role` name or `SYSTEM` (daily job; then `actorUserId` and `actorName` are null). `gymId`/`gymName`, `targetType`, `targetId` and `details` may be null. `targetType` values in use: `GYM`, `GYM_SUBSCRIPTION`, `SUBSCRIPTION_PLAN`, `PLATFORM_SETTINGS`, `BRANCH`, `USER`. `details` is free-form per action.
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

- Side effects: audit `MEMBERSHIP_PLAN_CREATED`. New plans are active.
- Errors:
  - 400 `VALIDATION_ERROR` – body rules; `fieldErrors[0].field = "branchId"` with "A single-branch plan needs a branch", "An all-branches plan must not have a branch" or "Choose an active branch".
  - 404 `NOT_FOUND` – `branchId` is not a branch of the caller's gym.
  - 409 `DUPLICATE` – name already used in the same scope (`fieldErrors[0].field = "name"`).

##### PUT /api/v1/owner/membership-plans/{id}

- Roles: `GYM_OWNER`. Message `"Membership plan updated"`.
- Body: `{ "name": "3 Month Gold Plus", "durationDays": 92, "price": 4800.00 }` (same rules as create). **Access type and branch cannot be changed**, because existing memberships were sold under them; create a new plan instead. Existing memberships keep their dates.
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
- Runs, in order, for today's date in Asia/Kolkata: `GYMS_TO_GRACE` (ACTIVE gyms without coverage today → GRACE, audit `GYM_GRACE_STARTED`; ACTIVE gyms with no subscription are reported as warnings and audited once as `GYMS_WITHOUT_SUBSCRIPTION`), `GYMS_TO_BLOCKED` (GRACE gyms past their grace end → BLOCKED, audit `GYM_AUTO_BLOCKED`), `SUBSCRIPTIONS_EXPIRED` (ACTIVE subscriptions past their grace end → EXPIRED, one audit row with the count), and from M4.2: `SUBSCRIPTION_EXPIRY_REMINDERS` (owners of ACTIVE gyms whose paid-up coverage ends in 15, 7 or 1 day(s): email + in-app), `MEMBERSHIPS_EXPIRED` (ACTIVE memberships whose end date has passed → EXPIRED; the member gets an in-app notice unless a renewal still covers them), `MEMBERSHIP_EXPIRY_REMINDERS` (ACTIVE members whose membership ends in 7, 3 or 1 day(s) or today and who have not renewed: email + in-app to the member, in-app to the Branch Admins of the member's current branch). Audits use actor `SYSTEM`. Status changes made by the job notify the owner as described in 13.2.10.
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
  "streak": null,
  "buddyMessage": null
}
```

- `membership.alert` is true when the state is `EXPIRING` or `EXPIRED`. `streak` and `buddyMessage` are null until Phase 5; `unreadNotifications` is 0 until notifications exist (Phase 4).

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
  "buddyName": "Buddy", "buddyLanguage": "HINGLISH"
}
```

- PUT body: `{ "fullName", "phone", "gender", "dateOfBirth", "heightCm", "fitnessGoal", "emergencyContact" }` — name required (2–120), phone required (10-digit Indian mobile), `gender` `MALE|FEMALE|OTHER`, `dateOfBirth` in the past, `heightCm` 50.0–260.0, `fitnessGoal` `WEIGHT_LOSS|MUSCLE_GAIN|FITNESS`, `emergencyContact` 7–14 digits with optional `+`. Null optional fields clear the value. The email cannot change. Message `"Profile updated"`.

##### PUT /api/v1/me/settings

- Body (every field optional; only fields sent change): `{ "uiLanguage": "hi", "buddyLanguage": "HINGLISH", "buddyName": "Sakha", "healthDataConsent": true, "aiConsent": false }`.
- `uiLanguage` `en|hi`; `buddyLanguage` `HINGLISH|HINDI|ENGLISH`; `buddyName` 1–30 characters. Giving a consent sets `consentAt` / `aiConsentAt`; withdrawing keeps existing data but blocks new logging (health) or Pulse Buddy (AI). Response: `MeProfileDto`; message `"Settings updated"`.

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
- **OpenAPI file:** `docs/openapi.json` is the exported OpenAPI 3 document of every endpoint (77 paths, 95 operations); generate typed clients or mocks from it. Swagger UI is at `/swagger-ui.html` in the dev profile only.

### 13.3 Backend changelog (newest first)

| Milestone | What the frontend gets |
|---|---|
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

*End of DESIGN.md. Propose changes as pull requests against this file so it stays the single source of truth for the frontend.*
