# PulsePort – Master Development Plan (for the AI coding agent)

> Place this file at `docs/MASTER_PLAN.md`. It works together with `CLAUDE.md` (project rules)
> and `docs/PulsePort_Spec_v1.0.pdf` (full specification). If anything here conflicts with the
> spec, THIS FILE wins, because it contains decisions made after the spec was written.

---

## 0. How you (the agent) must work

### 0.1 Session start checklist (every new session)
1. Read `CLAUDE.md`, this file, and `docs/PROGRESS.md`.
2. Run `java -version` and `docker info`. Java must be 21 and Docker must be running.
   If not, STOP and tell the user exactly what to fix. Do NOT downgrade versions and do NOT
   silently set JAVA_HOME inside commands without saying so in your report.
3. Run the full backend test suite (`.\mvnw.cmd test` on Windows) to confirm a green baseline.
   If it is red, report it before doing anything else.
4. Continue with the first milestone in `docs/PROGRESS.md` whose status is not DONE.

### 0.2 The milestone loop
For every milestone:
1. **Plan** – write a short plan: files to create/change, migrations, endpoints, tests.
2. **Implement** – small commits with clear messages (`feat(m2.3): ...`, `fix(m1.2): ...`).
3. **Self-review** – go through the Definition of Done (section 0.5) and the milestone's
   acceptance list. Fix anything missing.
4. **Verify** – run the full test suite. Fix failures. Re-run until green.
5. **Update** `docs/PROGRESS.md` (status, date, test count, notes).
6. **Report** using the template in section 0.6.
7. **STOP and wait.** Do not start the next milestone until the user replies with
   "approved", "continue" or similar. If the user asks for changes, make them, re-verify,
   report again, and wait again.

### 0.3 Hard gates (never skip)
- **GATE F0 – Frontend design gate.** Before writing ANY frontend UI code (pages, components,
  styles, layouts), STOP and follow section 6.0. The user will provide their own design.
  Frontend infrastructure that already exists from Phase 0 may stay, but do not build screens.
- **Mini design gate** before frontend work in Phase 5 and Phase 6 (new screens): show the
  screen list and ask whether the user has designs for them.
- **Open decision gate.** When a milestone needs an open decision (section 8), ask before
  implementing that part.
- **Destructive actions.** Never drop tables, delete migrations, rewrite git history,
  `flyway repair`, or delete/disable existing tests without asking first.

### 0.4 Honesty and verification rules
- Never claim tests pass without running them in this session. Paste the real Maven/Vitest
  summary lines in the report.
- If a test is failing, skipped or deleted, say so explicitly with the reason.
- Never delete or weaken a failing test to get a green build. Fix the code or ask.
- If something in the existing code is broken (even outside the current milestone), report it
  in "Problems found" and propose a fix; fix it only if it blocks the current milestone.
- If the spec is unclear, ask. Do not invent business rules.
- Every bug you fix gets a regression test.

### 0.5 Definition of Done (backend milestone)
- Flyway migration added for every schema change (never edit an applied migration).
- DTOs only in controllers; Bean Validation on every request DTO.
- `@PreAuthorize` on every endpoint; roles exactly as specified.
- Tenant scope enforced centrally; out-of-scope access returns 404.
- Every state-changing admin action is audited (`@Audited`).
- Standard response envelope and error codes (spec 9.2 + additions in section 7).
- Swagger annotations on new endpoints.
- Tests: unit tests for business logic, Testcontainers integration tests for endpoints,
  role matrix test, tenant isolation test (section 5.2).
- Full suite green; app starts on a fresh database (`docker compose down -v` then up).
- `docs/PROGRESS.md` updated.

### 0.6 Report template (use exactly this structure)
```
## Milestone <id> – <name>: REPORT
Status: COMPLETE | PARTIAL (explain)
1. What was built (short bullets)
2. Endpoints added/changed (method + path + roles)
3. Migrations added
4. Problems found in existing code (and what you did)
5. Decisions you made that need my confirmation
6. Test results (paste the real summary lines) – total, new tests, failures
7. Acceptance checklist (each item: ✅ / ❌ with reason)
8. New/changed/deleted files
9. Next milestone and anything you need from me
STOPPED – waiting for approval.
```

### 0.7 Environment notes
- Developer machine is Windows. Use `.\mvnw.cmd`, PowerShell syntax, and Docker Desktop.
- CI runs on Linux (GitHub Actions). Never commit Windows-only test settings.
- Local DB: docker compose Postgres 16. Staging/prod: Neon (pooled URL).

---

## 1. Decisions log (already decided – follow these)

| # | Decision |
|---|----------|
| D1 | QR codes (platform and branch) are fixed and never expire. Every registration needs approval. |
| D2 | Gym statuses: PENDING, ACTIVE, REJECTED, GRACE, ON_HOLD, BLOCKED, DELETION_SCHEDULED, DELETED. |
| D3 | Users of BLOCKED / DELETION_SCHEDULED gyms cannot log in (GYM_BLOCKED / GYM_PENDING_DELETION). ON_HOLD users can log in but see only the hold state. GRACE works normally with header `X-Gym-Status: GRACE`. |
| D4 | Members get only the gym filter (not the branch filter); member endpoints always filter by the member's own user id. |
| D5 | Member-owned data (health logs, workouts, weights, memberships, attendance) is shown to a Branch Admin based on the member's CURRENT branch (`users.branch_id`), not the branch stored on each old record. So a transferred member's full history is visible to the new branch. |
| D6 | Login: password checked first, then status. Phone login works only if exactly one user has that phone, else `PHONE_LOGIN_AMBIGUOUS`. |
| D7 | Rate limits: login 5/15 min per account and 30/15 min per IP; forgot-password 3/hour per email; registrations 5/hour per IP. |
| D8 | Missing/invalid bearer token on a protected endpoint → 401 `TOKEN_INVALID`; expired → `TOKEN_EXPIRED`. |
| D9 | Refresh tokens: random, hashed, HttpOnly cookie, rotated, revoked (never deleted) on theft detection. |
| D10 | Gym status changes only through `GymStatusService` with the transition table in M1.3a. |
| D11 | Subscription end: MONTHLY = start + 1 month − 1 day; YEARLY = start + 1 year − 1 day; grace_end = end + grace days. Early renewal starts the day after the current end. |
| D12 | Daily job triggered only by `POST /api/v1/internal/jobs/daily` (cron-job.org). No `@Scheduled`. Idempotent per day. |
| D13 | Calories are always calculated, never entered. MET formula (spec 8.4). |
| D14 | Detailed sleep times are private to the member; admins see averages only. |
| D15 | Defaults: grace 7 days, deletion retention 90 days, chat retention 30 days, auto-block after grace = YES. |
| D16 | Member codes `GYM0007-M0001` via `gyms.last_member_no`; branch codes `GYM0007-B01` via `gyms.last_branch_no` (UPDATE … RETURNING). |
| D17 | Health logging requires `health_data_consent = true`; Buddy requires separate AI consent. |
| D18 | Members can edit logs for the last 7 days only. |
| D19 | No images or binary files in the database. |
| D20 | PulsePort is bilingual (English + Hindi); gym and branch names may be in Devanagari. Every PDF (posters, reports) embeds Noto Sans and Noto Sans Devanagari (SIL OFL, `backend/src/main/resources/fonts`) with per-character font fallback and complex-script shaping (OpenPDF `LayoutProcessor`) so matras and conjuncts render correctly. All PDF text goes through `PdfFonts`. Poster calls to action are bilingual: gym registration "Scan to register your gym" / "अपना जिम रजिस्टर करने के लिए स्कैन करें"; branch posters "Scan to join" / "जुड़ने के लिए स्कैन करें". Tests render Devanagari posters to PNG under `target/poster-preview/` for visual checks and assert the fonts are embedded. Centred lines are positioned from the width of the shaped text (not the unshaped glyph advances), via a shared PDF text helper used by every poster, including the platform registration poster (M2.1). The platform registration poster keeps English-only instructions; branch posters use short bilingual instructions, e.g. "1. Open your phone camera / 1. अपने फ़ोन का कैमरा खोलें", "2. Scan the QR code / 2. QR कोड स्कैन करें", "3. Fill the form and wait for approval / 3. फ़ॉर्म भरें और मंज़ूरी का इंतज़ार करें". |
| D21 | Email is sent over an HTTP API, not SMTP: Render's free web services block outbound SMTP ports 25, 465 and 587. `EmailSender` has three implementations chosen by `MAIL_PROVIDER`: `LOGGING` (dev default; bodies with one-time codes are hidden unless `pulseport.mail.log-sensitive-content` is true, set only in the dev profile), `SMTP` (local testing only, e.g. MailHog), `BREVO` (staging/prod; Brevo transactional email API over HTTPS, key from `BREVO_API_KEY`, sender from `MAIL_FROM`/`MAIL_FROM_NAME`). Connect timeout 5s, read timeout 10s, one retry on 5xx or timeout, no retry on 4xx. The API key and bodies containing one-time codes are never logged; recipients are masked. The prod profile refuses to start unless the provider is `BREVO` with an API key and a sender; `LOGGING` and `SMTP` are both refused in prod (SMTP cannot leave Render's free tier, so a prod start with SMTP would silently send nothing). Tests use a local mock HTTP server; CI never calls Brevo. |
| D22 | The backend image is tuned for Render's 512 MB free instance and a fast cold start: `SPRING_PROFILES_ACTIVE=prod` by default and `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75.0 -Xss512k -XX:+UseSerialGC -XX:TieredStopAtLevel=1`. `TieredStopAtLevel=1` (C1 JIT only) trades some peak throughput for faster startup and less memory, which suits a low-traffic free instance that sleeps when idle. Revisit when moving to a paid instance. |
| D23 | Neon connections: the application pool (HikariCP) always uses the pooled URL (`DATABASE_URL`). Flyway migrations use Neon's direct endpoint via the optional `FLYWAY_URL` (prod profile; falls back to `DATABASE_URL`). Flyway always uses a transaction-scoped advisory lock (`spring.flyway.postgresql.transactional-lock=true`), so migrations are also safe through the PgBouncer pooler in transaction mode. |
| D24 | Abuse and overload protection on top of D7. Every /api/v1 call except GET /health counts against a budget of 120 requests/minute per signed-in user, or 60/minute per client IP when anonymous (refilled gradually). At most 10 requests are processed at once; a request that cannot start within 2s, or that waits more than 5s for a database connection, gets RATE_LIMITED (429) with Retry-After, which the frontend already treats as "try again later" (spec 9.2), so no new error code is needed. Bodies over 1 MB get VALIDATION_ERROR. Queries are limited to 10s and transactions to 30s. The client IP is the X-Forwarded-For entry `TRUSTED_PROXY_HOPS` positions from the right (Render only: 1; Vercel + Render: 2), never the client-controlled left-most entry. All limits are environment variables. |
| D25 | One backend instance on Render free; no load balancer. Render adds its own load balancer automatically when a service runs 2+ instances, which needs a paid plan. Before scaling out: move rate-limit buckets and the gym status cache to a shared store (e.g. Redis), keep the daily job single-run (job_runs already makes it idempotent), and keep `TRUSTED_PROXY_HOPS` correct. Measured capacity (local, prod image, 512 MB): 0.1 CPU serves about 1.5 requests/s (a few people actively using the app at the same moment) and rejects the excess safely; 0.5 CPU serves about 35 requests/s at 200 simultaneous users (p95 1.5s) with no rejections. The first step up is a larger single instance, not more instances. |
| D26 | Account changes take effect on the next request, not when the 15-minute access token expires. The subscription guard also checks the caller's account (cached, evicted after commit): not ACTIVE → ACCOUNT_INACTIVE; token branch or must-change-password flag no longer matching the account (branch move, password reset) → TOKEN_INVALID (sign in again); Branch Admin or Member of an INACTIVE branch → BRANCH_INACTIVE, also at login and refresh. |
| D27 | Branch rules (M2.1): max_branches counts ACTIVE branches against the plan of the current coverage period (during grace, the period that just ended); creating and reactivating are checked with the gym row locked. Branch Admins are created and reset by the Gym Owner with a 12-character temporary password emailed after commit (never returned, logged or audited) and must change it at sign-in; their sign-in email cannot be edited (disable and recreate). The gym profile's email and phone are contact details; timezone, gym code and status are read-only. |
| D28 | Member data model (M2.2, V5): gender MALE / FEMALE / OTHER (optional); goals default 8000 steps, 450 min sleep, 8 glasses (ranges 1000–100000, 180–720, 1–30); membership plans: name unique per scope (one branch, or the gym for ALL_BRANCHES), duration 1–3660 days, access type and branch fixed after creation, status change idempotent; memberships keep cancelled_by / cancelled_at / cancel_reason. Set-password links: 72 hours, single use, newest link only, SHA-256 stored; an invalid link is VALIDATION_ERROR on token (not TOKEN_INVALID). Login rate limits count failed attempts only. |
| D29 | Member registration and approval (M2.3): the join page accepts registrations while the branch is ACTIVE and the gym ACTIVE or GRACE; consent false → CONSENT_REQUIRED (422); phone may be shared, email may not; a rejected email cannot register again. Approval: plan active and valid at the member's branch; start date default today, window −30 to +90 days; end date = start + duration − 1; max_members counted across the whole gym with a native query (branch filters must not shrink limit counts) under the gym row lock; member and decision emails are sent after commit. |
| D30 | Member management (M2.4): coverage state is derived, never stored — ACTIVE (covered today, paid up 7+ days), EXPIRING (covered, paid up < 7 days), EXPIRED (not covered today); cancelled memberships never count. Assign/renew: default start = day after paid-up coverage, else today; window −30 to +400 days; no overlap with ACTIVE memberships; member must be ACTIVE. Renewals due = ACTIVE members' memberships ending in the window with no later ACTIVE membership. Member scope follows the member (owner: gym, Branch Admin: own branch); staff edit name, phone, gender, birth date and emergency contact only. Stored membership status EXPIRED is set by the daily job later (M4.2); until then coverage uses dates. |
| D31 | Bulk import (M2.5): FastExcel (streaming, small footprint) instead of Apache POI. Owner passes branchId, Branch Admin imports into own branch. Phone unique within the gym for imports (Appendix D) while self-registration allows shared phones; email unique platform-wide; duplicates inside the file rejected. Valid rows saved in one transaction (timeout 120 s) under the gym lock; rows beyond max_members rejected. Imported members: ACTIVE, member code, profile without consent, a non-matching password marker (no 1000 BCrypt hashes) and a set-password link emailed after commit. Error file in memory for 1 hour, per gym; spreadsheet cells written formula-safe. Limits: 2 MB file, 1000 rows, 20 MB unpacked, 100 zip entries, 5000 scanned rows. Brevo free plan sends 300 emails/day. |
| D32 | Health tracking (Phase 3): member-owned rows (memberships, daily logs, workouts, weights) carry only the gym filter; Branch Admin access always goes through the member's current branch (D5). Edit window = today and the 6 days before (D18); consent false → CONSENT_REQUIRED on every write (D17). Calories: workout calories stored at save time (a later MET or weight change never rewrites them); the day total is recalculated on changes of steps, workouts or weight; a new weight recalculates step calories of the editable days from its date. Sleep is start+end (minutes calculated, ≤ 24 h) or minutes alone. Progress averages count logged days only. Staff view: up to 92 days, sleep only as an average (D14). |
| D33 | Notifications (M4.1–M4.2): one row per (user, ref_key), inserted with ON CONFLICT DO NOTHING so emails and notifications happen once; emails only after commit. Gym status notifications come from GymStatusService (admin and job alike); approval/rejection stay in-app because their dedicated emails already exist. Reminder thresholds: owners 15/7/1 days before paid-up coverage ends (key includes paid-until, so a renewal restarts the series); members 7/3/1 days (email + in-app) with the member's current-branch admins in-app; a missed day falls back to the next threshold. Membership expiry marks EXPIRED per row and notifies only when no renewal covers today. Daily job items run in their own transactions. |
| D34 | Dashboards and demo data (M4.3–M4.4): /manage/dashboard figures follow the member's current branch (D5) in the gym timezone; a Branch Admin always sees their own branch, an owner the whole gym (with per-branch rows) or one branch. Renewals due use the D30 rule; expired this month = ACTIVE members whose coverage ended between the 1st and yesterday; activity trend = 14 days of members with a daily log. Inactive gyms = ACTIVE/GRACE gyms with no login by any of their users for 14 days (top 10 on the platform dashboard). Demo data only outside prod (refused with the prod profile), idempotent via a marker account, started by scripts/seed-demo; never part of normal startup. |
| D35 | AI provider (M5.3): Google Gemini, free-tier API key in `GEMINI_API_KEY` (model configurable), called over its REST API from an `AiClient` interface (no Spring AI: it would add startup time and memory on the free instance); tests always use a fake client. Read-only design: no model tool calling; the backend builds a minimal anonymised context from the member's own data (no name, phone or email); a LOG_PROPOSAL is only saved when the member confirms it through the normal log endpoints. Identity and gym come only from the JWT and tenant context. Plan gating plus separate AI consent (D17) whose text says Google processes the chats. Configurable limits: per-member daily messages, message length, output tokens, history turns, timeout, and a global daily cap to protect the free quota; the key travels in a request header and is never logged. Provider failure or quota exhaustion returns a template fallback, never invented data. Owner Copilot and message feedback are deferred. |
| D36 | The member's AI buddy is named **Pulsy** by default and greets each member on their first interaction of the day with a template message (no AI call). |
| D37 | Subscription pricing is **per gym** (decided by the user on 2026-10-13): one subscription plan price covers the whole gym, whatever its number of branches. Platform revenue figures sum subscription payments per gym; branch counts only limit the plan (max_branches). |
| D38 | **Staff Pulsy** (M6.5, approved by the user on 2026-10-13): Pulsy also assists the Platform Admin, Gym Owners and Branch Admins. Read-only, like the member buddy (D35): it answers from figures the backend computes with the existing tenant-scoped dashboard queries (platform totals; the owner's gym or one branch; the Branch Admin's own branch) and sends the AI **numbers and business names only** (gym and branch names), never member names, phones or emails; when an answer concerns people, the app lists them from its own data behind an action button. Outputs: a reply, action buttons from a fixed per-role catalogue (opening a screen), and drafts (announcement, renewal reminder) that staff edit and post through the normal forms; it never changes data. Owners and Branch Admins need the gym plan's AI flag (ai_buddy_enabled) and a one-time staff AI consent; the Platform Admin needs only the consent. Staff limits: per user per day (AI_STAFF_DAILY_LIMIT, default 30) and for all staff per day (AI_STAFF_DAILY_CAP, default 60), both inside the platform cap (AI_GLOBAL_DAILY_CAP), so staff can never use up the members' replies. Quick questions ("What should I do today?" and the like) and the daily brief are answered from templates without an AI call. Chats are kept 30 days like member chats. |
| D39 | **Data rights and gym deletion** (M6.2, decided by the user on 2026-10-13). Member deletion requests (one PENDING per member) are decided by the Gym Owner or the Branch Admin of the member's current branch (D5). Approval **anonymises** the member in one transaction: logs, workouts, weights, badges, visits, Buddy chats, recaps, AI usage, notifications, sessions, set-password links and reset codes are deleted; the profile is reset (consents off); name, email and phone are replaced, the password can never match, status INACTIVE, `users.anonymized_at` set. Memberships (the gym's payment records) and transfer history stay with the anonymised account; staff endpoints treat it as not found and it can never be reactivated. The member's old address gets a confirmation email after commit. Member export: `GET /me/data-export` as JSON or XLSX, every own row including sleep times, never the password hash. Gym deletion follows spec 4.9 with the M1.3a transition table: schedule only from BLOCKED, cancel back to BLOCKED, immediate delete only from DELETION_SCHEDULED with the exact gym name. Hard delete removes every row of every table in `TenantTables` (a test compares it with all tables having `gym_id`) in batches of 5000, each in its own short transaction, plus the users' reset codes and the logo; the audit trail is kept, and the gym row stays as a DELETED tombstone without contact details (`purged_at`). An interrupted purge is finished by the daily job (step GYMS_HARD_DELETED), which also deletes gyms whose `deletion_retention_days` have passed. The gym export (ZIP of one XLSX per table) is not enforced before scheduling. |
| D40 | **Gym logo storage: Cloudinary free tier** (M6.3, decided by the user on 2026-10-13). Signed uploads over the REST API (no SDK); credentials only from `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` (the secret only signs and is never sent or logged); without them the app starts and uploads answer the new error code `STORAGE_UNAVAILABLE` (503). One fixed public id per gym (`pulseport/gyms/{id}/logo`), overwritten and CDN-invalidated on each upload and shrunk to fit 512 x 512 by an incoming transformation. Accepted: PNG, JPEG, WebP detected from the first bytes (SVG refused), at most 1 MB. Only the HTTPS URL is stored (`gyms.logo_url`, D19). `/auth/me` returns `gymName` and `gymLogoUrl` for the member header; the gym profile and the Platform gym detail return `logoUrl`. Provider calls never run inside a database transaction. |
| D41 | **Gym welcome page** (add-on W1, decided by the user on 2026-10-14: "a welcome page with the gym's details when members scan the QR"; up to 6 photos). The branch QR opens the gym's welcome page before the join form (`?step=form` for the form, so Back returns): logo, tagline, open-now state, offer (hidden after its end date), call/WhatsApp/directions/Instagram/website buttons, welcome message, about, facilities from a fixed list of 14, plans valid at the branch (prices unless the owner hides them), opening hours (empty or all seven days, closing after opening), branch address and photos, and a "Powered by PulsePort" footer linking to `/?ref=GYMCODE`. Only owner-entered fields and the branch's own address and phone are public; a paused gym shows no page. Photos: 6 fixed slots per gym on Cloudinary (`pulseport/gyms/{id}/photos/{slot}`, 1600 px), checked like the logo, deleted with the gym. Owner editor at /owner/gym-page with a live preview. Tables gym_pages and gym_photos (V16), part of the hard delete. |
| D42 | **Hardening baseline** (M6.4, 2026-10-14). Dependencies: Spring Boot 3.5.x (3.5.16) with patched releases of the same line pinned in pom.xml where Boot still manages a version with advisories (Jackson 2.21.7, PostgreSQL driver 42.7.14, Tomcat 10.1.61, commons-lang3 3.21.0, Log4j API 2.25.5); Dependabot (Maven, npm weekly, Actions monthly) and a gitleaks secret scan in CI, with reviewed placeholders in .gitleaksignore. Accepted for now, with reasons: spring-webmvc 6.2.19 advisories GHSA-j9f9-w8pj-32f8 and GHSA-pc63-qcmh-9cmg are fixed only in Spring Framework 7 and need SSE view fragments or XsltView, which PulsePort (a JSON REST API) does not use; react-router 6 open redirect (GHSA-wrjc-x8rr-h8h6) is fixed only in v7 and every redirect target goes through safeNext (own area only); dev-only Vite/Vitest advisories (dev server and test UI, never shipped). Planned later: Spring Boot 4 and React Router 7 migrations. Backups: weekly encrypted pg_dump with an automatic restore check in GitHub Actions, 90-day retention (DEPLOYMENT.md 9). |
| D43 | **Referral tracking** (add-on W2, user decision 2026-10-14). PulsePort ads in gym pages, emails and kits link to `/?ref=GYMCODE`; the landing page remembers the code on the device for 90 days (gym code only); the gym registration form (platform QR and Platform Admin "Add gym") has an optional "Referred by (gym code)" field, prefilled. An unknown or deleted gym's code is a field error. `gyms.referred_by_gym_id` (V17); the Platform gym detail shows "Referred by" and the number of gyms referred. Tracking only, no rewards. The platform QR now opens a PulsePort welcome page (what the gym gets, how joining works, live plans, FAQ) before the form; the registration token is never put into ads. |
| D44 | **Branded emails and PDF welcome kits** (add-on W3, user decision 2026-10-14: PDFs in English). Emails gain an HTML version (600 px table layout, inline styles, every value escaped, http(s) links only) next to the plain text, and attachments (Brevo base64, SMTP multipart). New: "registration received" for members (gym-branded) and gym owners. Member approval sends a "welcome to {gym}" email with a PDF welcome kit (member card with a QR of the member code for the desk, plan and dates, branch details, hours, facilities, the gym's welcome message, three steps with an app QR). Gym approval sends "Welcome to PulsePort" with an onboarding kit (gym facts, first-week checklist, support contacts, the referral invitation, and the first branch's join QR page). New Branch Admins get a quick-start PDF (never the password). Every kit page ends with "Powered by PulsePort" and the referral link. Kit data is read in the approval's transaction just before commit (no second pooled connection) and the email is sent after commit; a kit failure never fails an approval, and a PDF failure still sends the email without it. Logos for PDFs are fetched only from res.cloudinary.com over HTTPS, as PNG, at most 2 MB in 5 s. PulsePort's website and support contacts come from PULSEPORT_WEBSITE_URL, PULSEPORT_SUPPORT_EMAIL, PULSEPORT_SUPPORT_PHONE. |
| D46 | **Visual refresh R1** (user request 2026-10-17: "the More drawer does not scroll or close, the logo and colours look like a hospital app"; the whole redesign approved, push and report afterwards). Look only, no behaviour or API change. Palette: Indigo primary `#4338CA` and Ember accent `#EA580C` replace Harbour and Pulse pink (all text pairs WCAG AA, axe scans green in both modes); fonts Poppins + Inter (Mukta for Devanagari); new logo (gradient tile, white "P", Ember chevron) and favicon/PWA icons; free-licence Unsplash gym photos (lazy, srcset, gradient fallback, dark overlay) on sign-in pages, the landing hero and dashboard greetings; soft card shadows, 12-20 px radii; page-enter, staggered-list and hover motion (transform/opacity, reduced motion honoured). The More sheet becomes a custom bottom sheet (max 80dvh, drag handle, grouped 4-column tile grid, search above 8 items, iOS-safe body scroll lock, closes on drag/scrim/close/Esc/selection/route change). Design.md 1.6 records the values and the rules it supersedes. Photos load from images.unsplash.com, so viewers' browsers contact Unsplash (no referrer sent) |
| D47 | **Plan descriptions and benefits** (user request 2026-10-20: "make adding a subscription more custom so admins can set the utilities and benefits of each plan"; user chose both plan kinds). `subscription_plans` and `membership_plans` gain `description VARCHAR(200)` and `benefits JSONB` (array of at most 12 strings, CHECK in V19); requests accept both (Bean Validation: 12 items, 80 characters each, 200 for the description), the service trims, drops blanks and removes repeats ignoring case (`PlanBenefits`). Exposed in `SubscriptionPlanDto`, `PublicPlanDto`, `OwnerSubscriptionDto.Plan`, `MembershipPlanDto`, `PublicGymPlan` and `MyMembershipDto` (`planDescription`, `planBenefits` of the current plan). Free text, not feature flags: limits stay in their columns. Migration **V19** because V18 is taken by the unmerged M6.4 branch: M6.4 must renumber its V18 to V20 (or merge with `outOfOrder`) before it reaches master |
| D48 | **Plan feature flags** (Phase 7, 2026-10-20). Subscription plans carry boolean feature flags for the Phase 7 features; existing plans get every flag on so no gym loses anything; gated endpoints answer 403 `FEATURE_NOT_IN_PLAN`; the UI shows an upgrade card rather than hiding the item. Limits (branches, members, AI) stay as they are |
| D49 | **Automatic health tracking through an Android app** (user decision 2026-10-20). A Capacitor Android wrapper of the member app reads Health Connect (steps, sleep, resting heart rate, active calories, exercise, weight) after the one system permission screen that Android requires, then syncs in the background. Phone values fill gaps and never overwrite what the member typed. iPhone/HealthKit later (needs a Mac and an Apple developer account). A web-only motion-sensor counter was rejected as unreliable |
| D50 | **WhatsApp one-tap links, no Meta API** (user decision 2026-10-20). Staff lists with a WhatsApp button opening `wa.me` with a gym-editable, pre-filled message; sends are recorded. No per-message cost and no Meta approval |
| D51 | **Phase 7 run mode** (user decision 2026-10-20): milestones back to back, each tested and committed, one combined report at the end, push after the user's OK. Online fee collection is out of scope (user decision) |
| D52 | **Branch location for directions** (user report 2026-10-20: "the gym page Directions do not work correctly, and the gym admin cannot set the location"). Each branch is its own place, so the location lives on the branch (V21: latitude, longitude, map_url). The Gym Owner sets it in Gym page › Location and directions, per branch: "Use my current location" while at the gym (phone GPS, accuracy shown, a warning above 100 m) or a pasted Google Maps link (only Google Maps hosts are accepted; coordinates are read from the link text, never fetched, so short maps.app.goo.gl links are kept as links). PUT /owner/branches/{id}/location, audited. Directions (welcome page and a new "Directions to {branch}" row in the member Profile hub) navigate to the coordinates, else open the owner link, else search the gym name and address; with none of these the button is hidden instead of searching only the gym name. |
| D53 | **Staff attendance and payroll rule** (M7.9). Staff records per branch (branch admin or trainer optionally linked, once each, or other staff by name) with a monthly salary and an optional weekly off. The Gym Owner adds staff, sets salaries and sees payroll and its Excel; both staff roles record days in their scope, a Branch Admin never their own record and never sees salaries. One row per staff member and day: PRESENT (check-in/out times), HALF_DAY, PAID_LEAVE or UNPAID_LEAVE; days can be recorded back to the 1st of last month, never in the future. Payable days = present + paid leave + half days / 2 + weekly offs with no record, counted to month end (to today in the current month); salary due = salary × payable days ÷ days in the month, rounded to paise, at most the salary. |
| D54 | **Money dashboard figures** (M7.10). "Collected" is the amount staff recorded on memberships and PT packages, on the day it was recorded (created_at in the gym's time zone), cancelled ones left out; nothing is derived from plan prices except renewals due (next 30 days, the renewals-due rules) at each plan's current price. Average per member = collected ÷ active members today. While the month runs it is compared with last month up to the same day, a past month with the whole of last month. Owner only, no new tables. |
| D55 | **Health sync rules and the Android app shell** (M7.12, 2026-10-23). (1) Each phone value keeps its source: `daily_health_logs.steps_source` and `sleep_source`, `weight_logs.source` (MANUAL or MOBILE_APP); the phone fills a value only when it is empty or came from the phone, never a value the member typed; saving the day form with the phone's value unchanged keeps it a phone value, a changed value becomes MANUAL. Resting heart rate and active calories are phone-only fields that are shown but not used for calories (D13). Exercise sessions become workouts (`source` MOBILE_APP) mapped from the Health Connect type to the platform workout types (else "Other"), made idempotent by the Health Connect record id (`workout_logs.external_id`). Only the 7-day edit window (D18) is accepted. (2) Background sync uses a **device token**, not the refresh cookie: "Sync from phone" registers the phone (`POST /me/health-sync/device`), the token is shown once, stored hashed (SHA-256) and sent as `X-Device-Token` to `POST /device/health-sync`; one active phone per member; turning sync off or registering another phone revokes it. This avoids racing the WebView's rotating refresh token. On app open the WebView syncs with the normal session (`POST /me/health-sync`, 422 while sync is off). (3) The Capacitor app loads the live PWA (`server.url` = the Vercel site + `/app`), so `/api/v1`, the HttpOnly cookie and every release work unchanged without an app update; `CAP_SERVER_URL` points a build elsewhere |
| D57 | **WhatsApp reminder rules** (M7.11, within D50). Five staff lists under Operations › WhatsApp reminders, for the Gym Owner (any branch, branch selector) and Branch Admins (own branch): renewals due in 7 days (the D30 rule), memberships ended in the last 30 days and not renewed (each member's latest only), birthdays today in the gym's time zone (29 February birthdays on 28 February in other years), inactive for 7 days (the M5.4 rule) and enquiry follow-ups due today or overdue (only with the ENQUIRIES feature). Each row carries the message already written in the member's app language (staff can switch all to English or Hindi; enquiries default to English). Owner-editable templates per list and language (max 600 characters, placeholders {name} = first name, {plan}, {date}, {days}, {gym}, {branch}; unknown placeholders refused; blank restores the built-in text); Branch Admins can read them. Opening WhatsApp records one send per occasion (renewal: membership and end date, lapse: membership, birthday: year, inactivity: last active date, follow-up: its date), shown as "Sent by {name}, {time}" so two staff do not message the same member twice; nothing is sent by PulsePort itself. V31 (whatsapp_templates, whatsapp_sends); audited; feature WHATSAPP_TOOLS. |
| D60 | **Member punch in/out and attendance KPIs** (M7.13, user decisions 2026-10-24). (a) Members punch in with a button in the app (method APP, at their current branch) as well as with the branch QR (SELF; POST /me/check-in stays); the M7.3 rules apply (feature SELF_CHECK_IN, attendance on at the branch, a current membership, not frozen) and several visits a day were allowed (replaced by D62: one visit a day). (b) Staff KPIs for today in the gym time zone: active members (ACTIVE with a current, unfrozen membership), came today, inside now, not yet today and not coming 7+ days (never visited included), with the inside and not-coming lists; Gym Owner all branches or one, Branch Admin own branch (another branchId 404); not feature-gated. (c) Auto-out after 3 hours: a visit without a check-out is open (inside now, blocks a second punch-in, QR or desk check-in, which then returns or refuses it) only for 180 minutes after check-in; the daily job step AUTO_CHECK_OUT sets check_out_at = check_in_at + 180 minutes on older ones. Staff responses carry the member phone (AttendanceDto.memberPhone). V33. |
| D61 | **Rebrand to SYNO** (user request 2026-10-24: "change the name, logo and theme colours to the screenshot"; only those three are taken from it). Name SYNO, tagline "Healthier Members. Stronger Gyms." (hi: "स्वस्थ सदस्य, मज़बूत जिम"). Logo: bold uppercase SYN plus the O drawn as a thick open ring, green to teal, with a gap at the top right; the ring alone is the small mark (inline SVG `Logo`/`LogoMark`; favicon, PWA and Android launcher and splash bitmaps are rendered from the same geometry by `frontend/scripts/brand-assets.mjs`). Theme from the logo on the existing tokens: navy #0B2B3A ink, dark teal #0F766E for buttons and links on white (5.47:1), green #15803D accent, mint #E6FAF6 soft tint; dark mode on #071E28 with teal #2DD4BF; every text pair at least 4.5:1, the raw logo green and teal only inside the logo. Every user-visible "PulsePort" becomes "SYNO" (frontend texts, titles, manifest, backend emails, PDFs and download names `syno-...`); internal names stay (packages, storage keys, cookies, API paths, domain, Android applicationId com.pulseport.app so installed apps update). Android label SYNO, versionCode 2 / versionName 1.1. Pulsy keeps its name |
| D62 | **One visit a day for members** (user bug report 2026-10-24: "a member can punch in and punch out many times"; replaces the "several visits a day" part of D60). A member gets one visit per day in the gym time zone, at any branch of the gym: punch-in is refused with 422 INVALID_STATUS_TRANSITION "You are already punched in" while a visit is open and "You have already visited today" once any visit started today (open, closed, or past the 180-minute auto-out). The branch QR returns the open visit, or today's finished one, with alreadyCheckedIn and records nothing new. Punch-out is unchanged. GET /me/attendance/current adds todayVisit (today's latest visit when none is open) and the reason DONE_TODAY after FEATURE_OFF, ATTENDANCE_OFF, NO_MEMBERSHIP and FROZEN. Staff desk check-in stays possible as a manual correction (only the open-visit 409 applies); the KPIs are unchanged. No migration. |
| D63 | **Simpler mobile navigation** (user request 2026-10-24: "I do not know which feature is where"). Members: tabs Home, Log, Pulsy, Progress, Me; Home starts with the punch card and the day, then shows every feature the gym has as a big tile with a one-line description (My plan, Classes, Membership, Attendance, Invite friends, Goals and badges, Announcements, Directions, Sync from phone in the app); features not in the plan are hidden; a member without an active membership sees one clear card above the tiles; Me keeps only account items. Staff: tabs Home, Approvals, Attendance, Renewals, More; Home starts with "Find a member" (name, phone or member code); More is grouped (People, Daily desk, Grow, Money and insights, Setup) with a one-line description per item and the search box when long. Every page that is not a tab has a Back button to its parent; empty states say what the screen is for and the next step. Routes and URLs do not change (deep links, Android back) |
| D64 | **Local Gemini stub for Pulsy** (Round 1 #1, user approval 2026-10-25). `scripts/gemini-stub.mjs` answers the Gemini generateContent call with a canned reply chosen by a keyword in the chat message (`#proposal`, `#workout`, `#reject`, `#fenced`, `#badjson`, `#blocked`, `#error`, `#slow`), so the Pulsy success path runs locally with `GEMINI_BASE_URL` and a dummy key (DEPLOYMENT.md 1). Development tool only; production is unchanged. BuddyChatContractIntegrationTest pins the chat JSON of every variant: inside `data` absent values are `null` (only the envelope leaves nulls out). Outcome: the Pulsy crash was not reproduced on the current bundle (production and dev builds, every stub reply, the daily limit, a 40-message history, saved, dismissed and edited proposals, Hindi); the probable cause is a stale service worker running an old bundle against the new API, fixed by D73. The app now shows a crash screen with Reload, Go home and copyable details including the build (commit and main bundle), and builds hidden source maps that are never deployed. |
| D65 | **Staff always start a member on a plan** (Round 1 #3, user decision 2026-10-25). POST /manage/members requires `membership` with at least `planId` (field errors on `membership` / `membership.planId`); the member and the first membership are created in one transaction, so a refused plan adds nothing. Approving a registration already required a plan and does the same atomically. Both audit rows record planId and amount. The bulk import is unchanged. |
| D66 | **Renew on the same plan** (Round 1 #9, user approval 2026-10-25). POST /manage/members/{id}/memberships/renew-same (optional body amount, notes) renews on the plan of the member's latest non-cancelled membership, starting the day after the paid-up coverage ends (today if it lapsed, after any freeze shift), at the plan's current price unless an amount is given; it goes through the normal assign rules, scope and audit (MEMBERSHIP_ASSIGNED). GET .../renew-same/preview returns planId, planName, price, startDate and endDate with the same errors, so the app shows exactly what will happen. 422 INVALID_STATUS_TRANSITION when there is no earlier membership or its plan is no longer offered (the app then opens the full renew form); 400 planId when the plan is only valid at another branch. |
| D67 | **Freeze effects on classes and personal training** (Round 1 #5, user approval 2026-10-25). In the same transaction as the freeze (Spring events, no new endpoints): the member's BOOKED and WAITLISTED class bookings dated inside the freeze are cancelled at every branch of the gym, a freed spot goes to the first person on that class's waitlist, and the member gets one CLASS_BOOKING_CANCELLED notification. ACTIVE PT packages ending on or after the freeze start move by the frozen days (a running package moves its end only, one starting during or after the freeze moves entirely); completed, cancelled and already-ended packages stay. Each move is recorded (table membership_freeze_pt_shifts), so an early unfreeze or a cancelled planned freeze moves exactly those packages back by the unused days. No PT session can be logged on a frozen day (422 INVALID_STATUS_TRANSITION "The membership is frozen on that date"). Cancelled bookings are not restored on unfreeze; the member books again. |
| D68 | **Shared phone numbers: warn and confirm** (Round 1 #7, user approval 2026-10-25). Families often share one phone, so a phone already used by another member of the same gym is never blocked and there is no unique index; it is never compared across gyms. Phones are stored and compared in one canonical 10-digit form (PhoneNumbers.normalize: spaces, dashes, dots, brackets and a leading +91/91/0 removed) on every request DTO, at sign-in and in the import. Staff add (POST /manage/members) and staff edit with a changed phone (PUT /manage/members/{id}) return 409 PHONE_IN_USE (fieldErrors phone) with data {members: [{id, memberCode, fullName, branchId, status}], inOtherBranch}; the request repeated with confirmDuplicatePhone: true saves. A Branch Admin sees only members of their own branch; inOtherBranch says that another branch has the phone, without details. Self-registration is allowed; the pending list (GET /manage/approvals) carries phoneMatch with the same shape (null when unique). Import: POST /manage/members/import/check is a dry run returning importable/rejected counts, errors and per-row phoneWarnings {row, email, phone, sameAsRow, match}; POST /manage/members/import rejects shared phones as before unless allowDuplicatePhones=true. Existing duplicates are only reported (scripts/report-duplicate-phones.sql, read-only), never merged. Sign-in with a shared phone still answers PHONE_LOGIN_AMBIGUOUS (use the email). |
| D69 | **Punch-in geofence per branch** (Round 1 #2, user approval 2026-10-25). Off by default. The owner turns it on with the D52 branch location: PUT /owner/branches/{id}/location takes geofenceEnabled and geofenceRadiusM (per-branch setting, default 200, 50 to 1000 m; null keeps the current value). Turning it on without coordinates is 422 BRANCH_LOCATION_MISSING, and clearing the location turns it off, so a branch without coordinates punches in as before. GET /me/attendance/current has geofenceRequired; then POST /me/attendance/punch-in takes {latitude, longitude, accuracyM}. The maximum accepted accuracy is a server constant, 100 m (AttendanceRules.GEOFENCE_MAX_ACCURACY_M). No location, or one less precise than that, is 422 LOCATION_REQUIRED; farther than the radius (haversine) is 422 LOCATION_TOO_FAR. In both cases the app offers the QR scan (POST /me/check-in, not geofenced), so a denied permission or poor GPS never leaves the member stuck. The location is compared at punch time only: it is not stored on the visit, audited, logged or put in any message. The geofence check runs after the existing punch rules. The vercel.json Permissions-Policy geolocation=(self) change is Frontend's. |
| D70 | **Payment mode and payment receipts** (Round 1 #4, user approval 2026-10-25). A receipt is a **payment receipt, not a GST tax invoice**, and says so on the PDF. Assign/renew (POST /manage/members/{id}/memberships), renew-same, approval (PATCH /manage/approvals/{id}/approve) and staff add (its membership) take paymentMode: CASH, UPI, CARD, BANK or OTHER. An amount above zero is a payment: paymentMode defaults to CASH and a receipt number is allocated; amount 0 or none records neither. MembershipDto has paymentMode and receiptNo. Earlier payments and imported memberships keep both null (shown as "—"). Receipt numbers are R00001, R00002 ... per gym (unique index on gym_id, receipt_no), allocated from gyms.next_receipt_no by an UPDATE that holds the gym row lock until commit, so concurrent payments never share a number; plain SQL that also runs on H2; a rolled-back payment leaves a gap. The column is read-only on the Gym entity, so a stale Gym save cannot reset it. PDF (A5, en or hi, OpenPDF with the embedded Noto fonts of D20, so Devanagari names render; no images or database fonts): GET /manage/memberships/{id}/receipt (members in scope) and GET /me/memberships/{id}/receipt (own); 404 without a receipt. Signed link: POST /manage/memberships/{id}/receipt-link and POST /me/memberships/{id}/receipt-link (lang en/hi) return {url, expiresAt}; the url (GET /api/v1/public/receipts/{token} on the public site) opens that one receipt without a bearer token for 5 minutes. The token is HMAC-SHA256 over membership, gym, language and expiry with a key derived from JWT_SECRET for this purpose only (HMAC of a fixed label): no new secret to configure, and a receipt token can never pass as a JWT. Scope is checked when the link is issued; an expired, altered or unknown token is 404; responses are no-store; the app never logs tokens (the hosting provider's request log is outside our control, which the 5-minute lifetime limits). PT package payments are out of scope. The link is built on app.api-public-url (env API_PUBLIC_URL, default PUBLIC_BASE_URL): set to the backend URL on Render, so the Android app, whose WebView keeps links on its own (Vercel) host, hands the receipt to the browser or PDF viewer; a plain GET navigation, no CORS change. A Render cold start (about 50 s) still fits in the 5-minute lifetime. |
| D71 | **Renewal nudge on the member Home** (Round 1 #10, user approval 2026-10-25). Kept minimal: a nudge on Home only, with no new job and no notifications. GET /me/home: membership gains renewPlanName and renewPrice, the plan that renew-same (D66) would use (the plan of the latest non-cancelled membership) at its current price, both null when there is none or the gym no longer offers the plan. The existing daysLeft and alert (expired or ending within 7 days) are computed in the gym's time zone and drive the nudge. A new contact {phone, whatsapp} gives the branch phone (else the gym phone) and the gym page WhatsApp, null when not set, so the member can call or message the gym to renew; members do not renew in the app. |
| D72 | **Phone-sized date fields** (Round 1 Bug A, user report "the calendar is cut off"). On phones every date and month field uses the device's own picker (input type date or month, with min and max); larger screens keep the antd picker with its popup limited to the screen width. Date of birth (Add member, Edit member, Edit profile) is three selects, Day / Month / Year, years from 10 to 100 years ago, newest first; the day is clamped to the month and the field stays optional. |
| D73 | **Service worker updates** (Round 1 Bug B, user report: old "PulsePort" screens from a stale cache). The app registers the worker itself (virtual:pwa-register, immediate) with registerType 'prompt' and explicit skipWaiting and clientsClaim, on purpose: autoUpdate's built-in reload has no guard and would reload twice, so do not switch back to autoUpdate. A page an older worker served reloads once when the new one takes over: never on the first install, at most once a minute (sessionStorage guard plus an in-page flag). The app checks for a new build on focus or visibility at most every 30 minutes. Vercel sends Cache-Control: no-cache for /, /index.html, /sw.js, /registerSW.js and /manifest.webmanifest. |
| D74 | **Health sync check** (Round 1, user request 2026-10-27). App (Frontend): a check screen shows, per health data type, whether the phone allows reading it and on how many recent days it found data; this is read on the phone and nothing is stored. Backend: the sync result (HealthSyncResultDto) gains keptManual: [{date, field: STEPS, SLEEP or WEIGHT}], the days and fields where the phone had a different value but the member's own entry was kept (the phone never overwrites typed values, M7.12); an empty list when none; computed during the sync, no new storage. Known limit: with only some permissions granted, the native code reads all or nothing until APK 1.2. |
| D75 | **App permission setup for members** (Round 1, user request 2026-10-27; the user chose a setup screen with no hard block). After a member's first login on a device, /app/setup shows only the permissions that apply there: Health data (Android app with Health Connect, gym has health sync) and Location (only when the member's branch has a punch-in area, D69). Each card says why, has an Allow button that opens the real prompt, and shows the result (Allowed, Not allowed, Blocked with settings steps, or Not in this version). Continue and Not now always work. While something is still not allowed, Home shows a closeable "Finish setup" banner, and Me › App permissions opens the same screen. The done flag is per device (localStorage). Staff are not asked. The Android app before versionCode 3 (1.1) has no location permission and is pointed to the QR; APK 1.2 must ship as versionCode 3 or higher. |
| D76 | **Trial pass check-in and convert reminder** (Round 2 #6). Plan: a trial guest has no account, so they check in with the branch check-in QR plus trial code and phone; visits go to a new trial_visits table; a daily job step reminds staff once when the trial ends. Done: POST /public/check-in/{checkinToken}/trial {trialCode, phone} (no sign-in; phone in any form, D68) records one visit a day at the enquiry's own branch on the trial days only (403 other branch or attendance off, 422 before/after the trial, 404 for an unknown code or wrong phone so codes cannot be probed, 30 tries/hour per IP); a repeat scan returns alreadyCheckedIn. Staff: GET /manage/enquiries/{id}/trial-visits. Daily step TRIAL_ENDED_REMINDERS: trials ended in the last 7 days still in TRIAL notify the branch admins and the owner once (TRIAL_ENDED, refKey per enquiry), so reruns and missed days send nothing twice. |
| D77 | **Not-coming KPI tile: WhatsApp nudge** (Round 2 #8). Plan: reuse the M7.11 WhatsApp lists (D57) rather than a new log: a new list kind NOT_COMING over the attendance not-coming list, with a built-in en/hi template the gym may edit. Done: GET /manage/whatsapp/lists/NOT_COMING (days 1-90, default 7) gives each member's phone, language (from their app language), the ready message and sentAt; POST /manage/whatsapp/sends {kind NOT_COMING, targetId, refKey "d<today>"} records the nudge once per member per day (unique occasion; repeating changes nothing; audited). GET /manage/attendance/not-coming rows also carry uiLanguage. The summary counts NOT_COMING. |
| D78 | **Workout done tick** (Round 2 #11). Plan: one row per member per day in a new workout_completions table, tied to the active workout plan and the day of its rotation; staff read a 7/30-day summary. Done: PUT /me/plans/workout/done ticks today (gym time zone) as done, repeating changes nothing; DELETE /me/plans/workout/done undoes today only; 422 without a workout plan or before it starts; feature WORKOUT_PLANS. MemberPlanDto gains doneToday (null for diet plans). Staff: GET /manage/members/{id}/plans/workout/completion gives hasPlan, done7/planned7, done30/planned30 (plan days from its start, today included) and the ticked dates of the last 30 days; member scope as usual (404 out of scope). |
| D79 | **Online enquiry from the public gym page** (Round 2 #18). Plan: the gym page is served per branch by the join QR token, so the form posts to that branch; reuse enquiries (source WEBSITE) and the in-app staff notifications. Done: POST /public/join/{branchQrToken}/enquiry {name, phone, email?, interest?, website} (no sign-in) creates a NEW enquiry with a follow-up today and notifies the branch admins and the owner (ENQUIRY_ONLINE). The phone is validated as an Indian mobile and normalised (D68); a phone with an open enquiry in the gym gets a note on it instead of a duplicate. website is a honeypot: when filled the answer is the same success and nothing is saved. 5 requests per hour per IP (own bucket). GET /public/join/{token} gains acceptingEnquiries (branch active, gym open, ENQUIRIES feature); otherwise the POST is 404. |
| D80 | **Staff ID sign-in for Branch Admins** (Round 2, user request 2026-10-27). Plan: a unique staff ID made from the branch code replaces the one-gym-email workaround; email becomes optional for Branch Admins only; the owner resets a password and sees it once. Done: users.staff_code (unique), e.g. GYM0001-B02-M1 (branch code, -M, next free number; never reused; kept when the admin moves branch); existing admins backfilled in V35, numbered per branch by creation order (checked on a copy of the local data). Sign-in accepts email, staff ID (any case) or phone. POST /owner/branch-admins: email optional (users.email nullable, with a CHECK that only a Branch Admin may lack one); the response carries staffCode and, once, temporaryPassword (also emailed when there is an email). POST /owner/branch-admins/{id}/reset-password returns the new temporaryPassword once, signs the admin out everywhere and is audited (BRANCH_ADMIN_PASSWORD_RESET). Passwords are only ever stored hashed. Without an email, forgot-password does not apply; the owner resets. |
| D81 | **First-use guide** (Round 2 #15). Four short slides per role, once per device, on the role's Home. Owner and Branch Admin: today's punch-in numbers; approvals and renewals; Plans (owner) or Find a member (Branch Admin); More. Member: punch in, My plan, membership and renewal, Log. Skip or Got it closes it for good on that device; Show guide again (account sheet; member Me) brings it back. For members it waits until the permission setup (D75) and the goal celebration are closed. |
| D82 | **Import preview** (Round 2 #14, on top of D68's Check file). Rejected rows show as cards with the template's columns; the bad cell is red with its own reason, and a whole-row problem shows the row's reason. Download rows to fix gets the error workbook; choosing the fixed file resets the check, so staff check again, then import. |
| D83 | **Expenses and profit** (Round 3 #17). Plan: the owner records expenses per branch or gym-wide by category; the money dashboard subtracts them from what was collected; payroll is shown beside it and never subtracted, so nothing is counted twice. Done: table expenses (V36; branch_id NULL = gym-wide; category RENT, SALARY, ELECTRICITY, EQUIPMENT, MAINTENANCE, MARKETING, OTHER; amount > 0; date not in the future in the gym's zone). /owner/expenses list (month or from/to, branchId, gymWide, category; paged), create, edit, delete; audited EXPENSE_CREATED/UPDATED/DELETED; feature MONEY_DASHBOARD like the dashboard. The dashboard's months and branches gain expenses and profit (collected minus expenses); a branch counts only its own expenses, gym-wide ones are shown apart (gymWideExpenses) and are in the gym total; expenseCategories, salaryExpenses (SALARY recorded) and payrollSalaryDue (the payroll's salary due, information only; null without STAFF_ATTENDANCE). The Excel adds expense and profit columns and an Expenses sheet. |
| D84 | **Monthly report email** (Round 3 #19). Plan: a daily-job step mails each ACTIVE gym's owner last month's report as a PDF on the 1st, one gym at a time, once per gym and month. Done: step MONTHLY_REPORTS (order 950) runs on the 1st in the gym's time zone, catching up to the 7th if the job missed days; gyms.monthly_report_sent_for (V36) records the month handled, so reruns send nothing twice. Each gym runs in its own transaction under the owner's tenant context (the usual Hibernate filters), and the email goes after commit. The PDF (OpenPDF, D20 Noto fonts, English or Hindi by the owner's language) has money collected (memberships, PT, sales; expenses and profit only when expenses were recorded), new members, active members, renewals (memberships that ended in the month, renewed, not yet renewed), visits and members who came, and a branch table when there are several branches. Skipped and marked handled: owners without email, and gyms approved after the month. gyms.monthly_report_enabled (default on) via GET/PUT /owner/monthly-report {enabled}; audited MONTHLY_REPORT_SETTING_CHANGED. No download endpoint. |
| D85 | **Push notifications, web and Android** (Round 3 #16; the user added native APK push on 2026-10-28). Plan: one device table and one send path that fans out to browsers (Web Push) and the Android app (FCM); off while unconfigured. Done: push_subscriptions (V36: user_id, kind WEB or FCM, token = endpoint URL or registration token, p256dh and auth for WEB; unique (kind, token); goes with its user, no gym_id). GET /push/config {webEnabled, vapidPublicKey, fcmEnabled}; PUT /push/subscriptions (idempotent, moves a token to the caller, keeps the newest 10 per user; WEB endpoints must be https to a public host name, so the server never posts into a private network); DELETE /push/subscriptions (own devices only). Pushed types: MEMBERSHIP_EXPIRY, MEMBERSHIP_EXPIRED, CLASS_SPOT_CONFIRMED, CLASS_BOOKING_CANCELLED, PLAN_ASSIGNED (new: a plan assigned to a member is now an in-app notification), MEMBER_APPROVED, NEW_REGISTRATION, GYM_APPROVED. When such a notification is created, the push goes after commit on a small executor (pushTaskExecutor, 1-2 threads, queue 100) with {title, body, type, link}; FCM gets notification plus the same data map. Devices answering 404/410 (Web Push) or UNREGISTERED/INVALID_ARGUMENT (FCM) are removed. Library choice: none. Web Push (RFC 8291 aes128gcm, RFC 8292 VAPID ES256) and the FCM HTTP v1 service-account JWT (RS256, exchanged for an access token cached until 5 minutes before expiry) use JDK crypto and java.net.http only, so there is no BouncyCastle or Google SDK at startup. Env: VAPID_PUBLIC_KEY, VAPID_PRIVATE_KEY, VAPID_SUBJECT, FCM_SERVICE_ACCOUNT_JSON (base64), FCM_PROJECT_ID (syno-4d1c4); each kind is off while unset. Keys and tokens are never logged. Tests stub the push services and Google's token endpoint. |
| D86 | **Turning notifications on** (Round 3 #16, the screens on top of D85). Notifications are opt-in per device. Members turn them on from a card on the setup screen (Me › App permissions); staff from the account menu. The card is hidden when the server has push off or the browser/app cannot push; APK 1.2 and older show 'Update the app to get notifications'. Notifications never trigger the setup banner. Sign-out deletes this device's subscription first. A tapped notification opens only in-app links. The Android build reads google-services.json from outside the repo (PULSEPORT_GOOGLE_SERVICES_JSON); without it the app builds and push is hidden. |
| D87 | **Member level, XP and stats** (member app v3). GET /me/game (MEMBER) derives everything from existing data; no new table, no coins. XP per day in the gym time zone: a visit (attendance check-in) +50, the plan workout ticked done (D78) +40, steps goal hit +30, water goal hit +20, sleep logged +10, weight logged +10, mood logged (D88) +5; days after today are ignored. Goals are the member's current goals from member_profiles (defaults 8000 steps, 450 sleep minutes, 8 glasses when there is no profile), applied to the whole history. Level n starts at 50·n·(n−1) XP (level 1 at 0, 2 at 100, 3 at 300); the response has level, xp, levelStartXp, nextLevelXp, weekXp (Monday start), todayXp and streakDays (consecutive days with any XP, ending today, or yesterday while today has none yet; a log worth no XP does not count). stats, each an integer 0-100 over the last 30 days, today included: strength = plan workouts ticked / planned days (the D78 completion numbers; 0 without a plan or without WORKOUT_PLANS); stamina, recovery and hydration = average steps, sleep minutes and water glasses of the days they were logged (as D32) against the goal; consistency = visit days × 5, so 20 visit days in 30 is 100 (visits exist only where the branch records attendance). All capped at 100; 0 without data or goal. One query per source over the member's history (daily logs, weights, workout ticks, check-in times; at most one row a day each), added up in GameEngine. |
| D88 | **Mood on the daily log** (member app v3). daily_health_logs.mood SMALLINT NULL with CHECK (mood BETWEEN 1 AND 5) (V37); 1 = low, 5 = great. PUT /me/logs/daily/{date} takes an optional mood (1-5, else 400 on field mood) and GET/PUT return it in DayLogDto. Same semantics as steps, sleep and water: the PUT replaces the day, so an omitted or null mood clears it. Older clients keep working; every client that saves a day must send the mood it read (the Pulsy log in Buddy.tsx included). Mood logged is worth 5 XP (D87). |
| D89 | **Own workout plan completion** (member app v3). GET /me/plans/workout/completion (MEMBER) returns the WorkoutCompletionDto staff see (D78: hasPlan, done7, planned7, done30, planned30, doneDates of the last 30 days, newest first), computed by the same FitPlanService code with today in the gym time zone. Without WORKOUT_PLANS on the gym's plan it returns hasPlan false, zeros and no dates instead of 403, like GET /me/plans. |
| D90 | **Member app v3 screens** (the Android app only, on top of D87-D89). Inside the Capacitor app (Capacitor.isNativePlatform(), or pp-app-ui=1 in localStorage for development) the member area switches to its own shell: a floating tab bar Today · Journey · Log (+) · Stats · Me. Today shows the level ring, streak, steps/water/workout rings with Pulsy's message, slide to punch in (a drag past 80%; a tap never punches in; keyboard activation does) and today's workout; a punch-in opens a reward screen. Log is tap-only (water glasses, a 24-hour sleep dial in 15-minute steps, a mood emoji, +1k/+2k/+5k steps when not synced, weight with − / + in 0.5 kg) and saves each change after 0.7 s. Journey draws the coach's plan round as a path from D89 done days; the workout player ticks sets and runs the rest timer on the phone only (session storage), and Finish ticks the plan workout done (D78). Stats shows level, rank names by level band, the five-stat radar, badges and the XP table. No coins. The website keeps the classic member screens; the APK needs no update because it loads the live site. |
| D91 | **Post-workout quick log and exercise catalogue** (member flow, 2026-11-12). Plan: members do not keep the phone while training, so the session is logged once afterwards by select and tap, in under a minute, on the existing workout_logs row; a fixed catalogue gives body parts and optional sets/reps/weight; a suggestion prefills the day. Done (V38): exercises (platform catalogue of 66, name, name_hi, body_part, optional secondary_part, aliases for matching plan names; read once and cached); workout_logs.effort (1-5); workout_log_body_parts (the parts picked plus each exercise's main part) and workout_log_exercises (catalogue id, optional sets 1-20, reps 1-100, weight 0-500 kg in 0.1). POST /me/workouts stays compatible: workoutTypeId optional (for calories: cardio-only sessions count as cardio machines, flexibility-only as yoga, others as general weight training), optional bodyParts, effort, exercises (at most 20), planDone (also ticks that day's plan workout, D78, quietly nothing without a plan); dates in the last 7 days (D18); several sessions a day. PUT /me/workouts/{id}: null keeps, an empty list clears. WorkoutDto gains effort, bodyParts and exercises (with English and Hindi names). GET /me/exercises?bodyPart= (main or second part). GET /me/workouts/suggest?date= (default today): alreadyLogged (the day's session id), durationMinutes (the day's first visit with punch-in and punch-out, rounded to 5), suggestedParts from the plan day's exercises matched to the catalogue (case, punctuation and a plural s ignored; aliases), else the parts of the same weekday a week before, with suggestedFrom PLAN or LAST_WEEK; planExercises (exerciseId or null, name, sets, reps as written) and lastByExercise (last sets, reps, weight and date of those exercises within 180 days, for "same as last time"). XP (D87): a day with a logged (not synced) workout earns the workout +40, counted once with the plan tick. The member data export (GET /me/data-export) adds the sheets workout_log_body_parts and workout_log_exercises (with the exercise name); effort is a workout_logs column. |
| D92 | **Body-part balance** (member flow). Plan: show which body parts the member trains most and misses, and one part to focus on, without nagging new users. Done: GET /me/workouts/balance?days=7 or 30 (default 30; else 400) and the staff mirror GET /manage/members/{id}/workouts/balance (Owner and Branch Admin, member scope D5, out of scope 404, read only). Counts the member's logged sessions (synced MOBILE_APP workouts have no parts and are left out): sessions and minutes in the window, lastLoggedDate, and for all eight parts (CHEST, BACK, SHOULDERS, ARMS, LEGS, CORE, CARDIO, FLEXIBILITY) sessions, minutes, last day over the whole history, days since and share of part sessions. minSessionsMet is false below 3 sessions with parts, and then missed and focus are null (suggestionKey workoutBalance.logMore). Otherwise missed = the strength parts (the first six) not trained in the window; focus = the missed part trained longest ago (never first, reason MISSED), else LEGS when legs had under a quarter of the upper-body part sessions (LEGS_BEHIND), else the strength part with the fewest sessions, then the oldest (LEAST_TRAINED). suggestionKey is an i18n key (workoutBalance.focus.missed, .legsBehind, .leastTrained); the app writes the words. |
| D93 | **Every member feature reachable in the app UI** (member flow). The v3 app UI had dropped the tap path to several member screens. The Me hub now has grouped rows: My gym (Membership & receipts incl. PT packages and freeze, Classes, Gym visits, Announcements), My plan (Diet plan, Goals), Progress (charts, Weekly recap) and More (Invite friends, Chat with Pulsy), each gated by its feature like the old tiles. Today adds the renewal nudge (D71), a Next class card with Book or Join waitlist, a tappable Pulsy line and the weekly recap. Journey switches between Workout and Diet and says when a plan has not started yet. Log shows 7 day pills (D18). |
| D94 | **Post-workout quick log** (member flow, on top of D91). Members log after training, never during it: one sheet with body-part chips, time (30/45/60/90 or a stepper, prefilled from the punch-in) and effort faces, plus Followed today's plan when there is a plan; three taps when prefilled. Details (plan exercises with sets/reps/kg, Same as last time, catalogue by part) are optional. Entry points: after punch-out, a Today/Home card (or Log yesterday's workout for a visit without a session, up to 2 days back) and Log. The guided player is optional and its Finish opens the same sheet prefilled, so its sets are no longer lost. A draft is kept on the device and resent when back online. |
| D95 | **Body balance on screen** (member flow, on top of D92). A Stats card for 7 or 30 days with a bar and days since per body part, Missing chips and Focus next with its reason; a Today chip suggests the next part. Hidden until 3 sessions with parts are logged. Staff see the same card read-only on the member's Activity tab. |
| D96 | **Platform Admin gym directory and join QR** (2026-11-12). Plan: extend the existing Platform Admin gym list and detail rather than add new ones; counts only, never member details (the user's choice); reuse the branch's existing self-registration link. Done: GET /platform/gyms gains branchCount, activeMembers, totalMembers (PENDING, ACTIVE and INACTIVE members) and subscriptionStatus (ACTIVE, UPCOMING or NONE), and search also matches the city (it already matched name, owner, email, phone and gym code). GET /platform/gyms/{gymId}: each branch gains address, geofenceEnabled, activeMembers, pendingMembers, totalMembers, joinUrl (the branch's member self-registration link, as on the owner's QR) and admins (id, name, staff ID, email or null, phone, status). New GET /platform/gyms/{gymId}/branches/{branchId}/join-qr (PNG) and /join-qr-poster (the owners' A4 poster; PosterContent.join is now shared); a branch of another gym is 404. Members who register through the link stay PENDING for the gym's owner or Branch Admin, as before. Read only and not audited, like the other Platform Admin reads (the Platform Admin has no tenant filter; no new bypass). |
| D97 | **Pulsy's weekly and monthly member reports** (2026-11-12). Plan: a report per member and period from existing data, written by the AI (the user's choice) in the member's language with a rule-based fallback so a report always exists, within the free tiers; stored, emailed as a PDF and shown in the app. Done (V39): member_reports (one per member, period WEEK or MONTH and start; stats and content as JSON; language en or hi; source AI or RULES; email_status PENDING, SENT, SKIPPED or FAILED) and member_profiles.report_email_enabled (default on). Daily job step MEMBER_REPORTS (order 960): on Monday last week's and on the 1st last month's in each gym's time zone, catching up on the next 2 days; ACTIVE members approved before the period ended; gyms one at a time under the owner's tenant context, members in batches of 200, each in its own transactions; existing reports are skipped, so reruns change nothing. Stats: visit days (and the period before), longest visit streak, rest days, steps, sleep, water and mood averages against the member's goals, weight change, workouts (sessions, minutes, average effort, parts trained and strength parts missed, D92) and XP and level change (D87; MemberGameService.compute works for any member and date). Text: content {wentWell, mistakes, fixNext, actions[3]}. The report row is written with the rules text first (English or Hindi, from message keys), then the AI is asked once (Gemini JSON mode, at most 700 output tokens; the first name and numbers only) when the gym's plan has the AI buddy and the member gave AI consent and there was any activity; a valid answer (all sections, at most 400 characters each, exactly 3 actions of at most 140) replaces the text, anything else keeps the rules text. At most 30 AI reports a run (MEMBER_REPORTS_AI_PER_RUN) and within the platform AI daily cap, which now also counts AI reports; members the AI would write for wait for the next run and get the rules text on the last catch-up day. Then up to 100 report emails a run (MEMBER_REPORTS_EMAILS_PER_RUN) go out one by one outside any transaction, from "Pulsy at <gym>" (EmailMessage.fromName) with the PDF (OpenPDF, D20 fonts, the report's language); SKIPPED without an email, with the setting off or for a member no longer active. A REPORT_READY notification (in-app and push to /app/me/reports; refKey REPORT:<id>, now in NotificationDto) goes out for each report. API (MEMBER): GET /me/reports (period filter, newest first), GET /me/reports/{id} (another member's is 404), GET /me/reports/{id}/pdf, POST /me/reports/{id}/pdf-link with GET /public/reports/{token} (the receipt link pattern, D70, now signed per purpose so a receipt token cannot open a report), GET and PUT /me/reports/settings {emailEnabled}. Member data export and gym data rights include member_reports. |
| D98 | **Member report screens** (on top of D97). Reports live under Me › Progress › My reports in the app and on the website, with weekly/monthly chips and the email switch. A report reads as a message from Pulsy: tiles for gym days, health, workouts and rest, then Went well, What held you back and Fix next week with three actions. A new-report card shows once per report on Today/Home, and REPORT_READY notifications open the report. The PDF opens outside the APK through a short-lived signed link. Reports stay in the language they were written in. |

---

## 2. Overall order of work

```
PHASE 1 (backend)  M1.2-FIX → M1.3a → M1.3b → M1.3c → M1.4 → M1.5
PHASE 2 (backend)  M2.0 → M2.1 → M2.2 → M2.3 → M2.4 → M2.5
PHASE 3 (backend)  M3.1 → M3.2 → M3.3
PHASE 4 (backend)  M4.1 → M4.2 → M4.3 → M4.4        (backend MVP complete)
GATE F0            Design intake and approval  ◄── STOP, user provides design
FRONTEND MVP       F1 → F2 → F3 → F4 → F5           (MVP complete → pilot with 2–3 gyms)
PHASE 5            M5.1 → M5.2 → M5.3 → M5.4 → M5.5 → mini gate → F6
PHASE 6            M6.1 → M6.2 → M6.3 → mini gate → F7 → M6.4
PHASE 7 (growth)   M7.1 → M7.2 → … → M7.11 → M7.12   (full stack each; fee collection skipped)
```
The user may change this order at any STOP. Always follow the latest instruction.

---

## 3. PHASE 1 – Auth, Gym Onboarding, Subscriptions (backend)

**Already done:** Phase 0 foundation; M1.1 (V1, V2 migrations, bootstrap); M1.2 auth endpoints,
refresh tokens, OTP, filters, tenant filter, subscription guard (73 tests).

### M1.2-FIX – Final auth fixes
1. Missing/absent bearer token → 401 `TOKEN_INVALID` (D8).
2. Tenant filters must apply to EVERY Hibernate session, including `REQUIRES_NEW` transactions
   and `@Async` threads. Propagate `TenantContext` to async tasks with a `TaskDecorator`.
   Test: a query inside a `REQUIRES_NEW` method is still tenant-filtered.
3. Produce a table mapping each required auth test (login success / wrong password / each
   status / rate limit / refresh rotation / logout / OTP wrong-expired-6th attempt /
   must-change-password / cross-gym 404 / BLOCKED / GRACE header / expired token) to the test
   method covering it. Add any missing.
4. Commit.

### M1.3a – Audit, gym registration, approval
1. V4: add `REJECTED` to `gyms.status` CHECK.
2. `audit` package: `AuditLog` entity (existing table), `@Audited(action=…)`, `AuditAspect`.
   Actor from `TenantContext`, or `SYSTEM` for jobs. Store `target_type`, `target_id`,
   small JSON `details`.
3. `GymStatusService` – the only place that changes `gyms.status`. Transition table:
   - PENDING → ACTIVE (approve) | REJECTED (reject)
   - ACTIVE, GRACE → ON_HOLD (hold) | BLOCKED (block)
   - ON_HOLD → BLOCKED (block)
   - GRACE, ON_HOLD, BLOCKED → ACTIVE (activate or renewal)
   - ACTIVE → GRACE, GRACE → BLOCKED (daily job only)
   - BLOCKED → DELETION_SCHEDULED, DELETION_SCHEDULED → BLOCKED (cancel), DELETION_SCHEDULED → DELETED (Phase 6)
   - anything else → 422 `INVALID_STATUS_TRANSITION`.
   Sets lifecycle timestamps, evicts `GymStatusCache`, writes audit.
4. Public: `GET/POST /public/gym-registration/{token}`, `GET /public/subscription-plans`.
   POST creates gym (PENDING) + first branch (`member_qr_token` = 32 random bytes hex) +
   GYM_OWNER (PENDING) in one transaction. Validation: 10-digit Indian phone, email, password
   ≥ 8, duplicate email → `DUPLICATE`. Rate limit D7.
5. `PATCH /platform/gyms/{id}/approve {planId, startDate}` → gym_code, branch code (D16),
   activate gym/branch/owner, create subscription (D11), async approval email.
6. `PATCH /platform/gyms/{id}/reject {reason}` → gym + owner REJECTED, email.

**Acceptance tests:** register → approve end-to-end; reject flow; approve non-PENDING → 422;
invalid token → 404; unique codes under concurrent approvals; audit rows written.

### M1.3b – Status actions, plans, subscriptions
1. `PATCH /platform/gyms/{id}/hold|block|activate` (reason required for hold/block).
2. Plans: `GET/POST /platform/subscription-plans`, `PUT /{id}`, `PATCH /{id}/status`.
   Inactive plans cannot be assigned.
3. `GET /platform/gyms/{id}/subscriptions`; `POST /platform/gyms/{id}/subscriptions
   {planId, startDate?, amountPaid, paymentNote}` using D11; gym → ACTIVE via GymStatusService;
   downgrade below current active branch count → 422 `PLAN_LIMIT_REACHED`.
4. `GET /platform/renewals-due?days=15`.

**Acceptance tests:** each transition allowed/blocked per table; early renewal dates; renewal
from BLOCKED restores login immediately (cache evicted); downgrade limit; inactive plan rejected.

### M1.3c – Platform dashboard, settings, QR, audit list, owner subscription
1. `GET /platform/dashboard` – counts by status, revenue this month/year, expiring in 15 days.
2. `GET /platform/gyms` (status, city, search, paginated); `GET /platform/gyms/{id}`.
3. `GET/PUT /platform/settings` with range validation.
4. `GET /platform/settings/registration-qr?format=png|pdf` – ZXing QR of
   `PUBLIC_BASE_URL + /register-gym/{token}`; OpenPDF poster.
5. `GET /platform/audit-logs` (gymId, action, date range, paginated).
6. `GET /owner/subscription` – plan, dates, status, branches used/max, members used/max.

**Acceptance tests:** owner cannot call `/platform/**` (403); QR is a valid PNG and PDF;
filters and pagination; dashboard numbers correct on seeded data.

### M1.4 – Subscription engine (daily job)
Extend `POST /internal/jobs/daily` (idempotent via `job_runs`, each step in its own transaction):
1. ACTIVE gyms whose current subscription `end_date < today` → GRACE.
2. GRACE gyms whose `grace_end_date < today` → BLOCKED.
3. Old subscriptions → EXPIRED.
4. Return a summary (counts per step). Audit actor SYSTEM.

**Acceptance tests (fixed `Clock`):** correct dates; running twice changes nothing; renewal on
the last grace day prevents blocking; a failure in one step does not roll back the others.

### M1.5 – Phase 1 hardening and staging deploy
1. OpenAPI complete for all Phase 1 endpoints.
2. CI green on GitHub (Linux) – backend tests with Testcontainers.
3. Docker image builds and starts with `prod` profile using env vars only.
4. `docs/DEPLOYMENT.md` updated; a `scripts/smoke-test.ps1` (and `.sh`) that calls health,
   login, platform dashboard against a given base URL.
5. Report what the USER must do to deploy to Neon staging + Render staging, then STOP.
   (The user performs the deployment; you guide.)

---

## 4. PHASE 2 – Branches and Members (backend)

### M2.0 – Overload protection and rate limiting (added at the user's request)
1. Client IP from the proxy-appended end of X-Forwarded-For (`TRUSTED_PROXY_HOPS`), also for the
   existing D7 per-IP limits.
2. General request budget: per signed-in user, per IP when anonymous; health ping exempt (D24).
3. Overload guard: cap on requests processed at once with a fast RATE_LIMITED + Retry-After;
   request body limit; Tomcat, connection-pool, query and transaction limits; graceful shutdown;
   JVM exits on out-of-memory.
4. k6 load test (`scripts/load-test.js`) run against the prod image at Render free (0.1 CPU) and
   starter-size (0.5 CPU) limits; results in DEPLOYMENT.md.
5. Single instance; scale-out path recorded (D25).

### M2.1 – Gym profile, branches, branch admins
1. `GET/PUT /owner/gym`.
2. Branches: `GET/POST /owner/branches` (enforce `max_branches`, D16 code, random
   `member_qr_token`), `GET/PUT /owner/branches/{id}`, `PATCH /{id}/status`,
   `PATCH /{id}/settings` (attendance_enabled).
3. Branch admins: `GET/POST /owner/branch-admins`, `PUT /{id}` (incl. branch change),
   `PATCH /{id}/status`, `POST /{id}/reset-password`. New admin gets a temporary password by
   email with `must_change_password = true`.
4. `GET /manage/branches/{id}/qr` (PNG) and `/qr-poster` (PDF with gym + branch name).

**Acceptance:** branch limit; deactivated branch → its users get `BRANCH_INACTIVE`;
owner of gym A cannot touch gym B (404); branch admin cannot call `/owner/**` (403).

### M2.2 – Membership plans and member data model
1. Migration: `member_profiles`, `membership_plans`, `member_memberships` (spec 7.4/7.5),
   plus a `set_password_tokens` table (hashed token, expiry 72 h, used_at).
2. `GET/POST /owner/membership-plans`, `PUT /{id}`, `PATCH /{id}/status`
   (SINGLE_BRANCH needs branch_id; ALL_BRANCHES has branch_id NULL).
3. `GET /manage/membership-plans` (read-only; branch admin sees own-branch + all-branch plans).
4. `POST /auth/set-password {token, password}` (used by imported members and new staff).

**Acceptance:** plan validation; branch admin cannot create plans; set-password token single
use and expiry.

### M2.3 – Member registration and approvals
1. `GET /public/join/{branchQrToken}` (gym name, branch name, status);
   `POST /public/join/{branchQrToken}` → MEMBER (PENDING) + `member_profiles` with
   `health_data_consent` (required true) and `consent_at`. Inactive branch / non-ACTIVE gym
   → clear error. Rate limit D7.
2. `GET /manage/approvals`; `PATCH /manage/approvals/{memberId}/approve {planId, startDate}`
   → member code (D16), ACTIVE, membership created; `max_members` enforced.
   `PATCH /manage/approvals/{memberId}/reject {reason}`.

**Acceptance:** full scan → register → approve → login; owner sees approvals of all branches,
branch admin only own; member limit; duplicate email.

### M2.4 – Member management
1. `GET /manage/members` (status, branchId for owner, membership status, search, paginated);
   `GET/PUT /manage/members/{id}`; `PATCH /manage/members/{id}/status`.
2. `GET/POST /manage/members/{id}/memberships` (assign/renew; renewal starts after current end),
   `PATCH /manage/memberships/{id}/cancel`.
3. `GET /manage/renewals-due?days=7`.
4. Scope rules: owner sees all branches (optional `branchId`), branch admin only own branch,
   always forced server-side regardless of parameters (D5 for member-owned data).

**Acceptance:** role/tenant matrix for every endpoint; renewal date logic; branch admin passing
another `branchId` still sees only own branch.

### M2.5 – Bulk import
1. `GET /manage/members/import/template` (xlsx, columns per spec Appendix D).
2. `POST /manage/members/import` (multipart, max 2 MB, max 1000 rows): validate every row,
   import valid rows as ACTIVE members with codes and memberships, return
   `{imported, rejected, errorFileId}`; `GET /manage/members/import/errors/{id}` returns the
   error xlsx (keep in memory/temp for 1 hour, not in DB). Send set-password emails async.
3. Audit `MEMBERS_IMPORTED` with counts.

**Acceptance:** mixed valid/invalid file; duplicates inside file and against DB; plan name not
found; member limit respected; formula injection sanitised (cells starting with `=`, `+`, `-`, `@`).

---

## 5. PHASE 3 – Health tracking (backend)

### M3.1 – Health data model
1. Migration: `daily_health_logs`, `workout_types` (+ seed from spec Appendix A),
   `workout_logs`, `weight_logs`; goal and streak columns in `member_profiles` if not present.
2. Platform: `GET/POST/PUT /platform/workout-types`.

### M3.2 – Member APIs and engines
1. `CalorieEngine` (spec 8.4) and recalculation of the daily total on every change.
2. `GET/PUT /me/profile`, `PUT /me/settings` (ui language, buddy language, buddy name,
   consents), `GET/PUT /me/goals`.
3. `GET /me/logs/daily?date=`, `PUT /me/logs/daily/{date}` (upsert; D17 consent; D18 window;
   value ranges: steps 0–100000, sleep 0–1440 min, water 0–30).
4. `POST /me/workouts`, `PUT/DELETE /me/workouts/{id}`; `GET/POST /me/weights`.
5. `GET /me/progress?range=week|month|3months`, `GET /me/workout-types`, `GET /me/membership`.
6. `GET /me/home` – single call: today's log, goals, membership alert, unread count
   (streak and Buddy message fields return null until Phase 5).

**Acceptance:** calorie values for known inputs; 7-day window; consent required; member A can
never read member B (404); progress aggregates correct.

### M3.3 – Admin health view
1. `GET /manage/members/{id}/health?from=&to=` – activity series, averages, recent workouts,
   weight trend; sleep as averages only (D14); scope per D5.

**Acceptance:** branch admin of the member's current branch sees full history after transfer
simulation; other branch → 404; no raw sleep times in the response.

---

## 6. PHASE 4 – Notifications, renewals, dashboards (backend)

### M4.1 – Notifications
1. Migration `notifications` (with `ref_key` unique per user).
2. `NotificationService` (in-app + async email, dedupe by `ref_key`).
3. `GET /notifications`, `GET /notifications/unread-count`, `PATCH /notifications/{id}/read`,
   `PATCH /notifications/read-all`.
4. Emit notifications for: gym approved/rejected, member approved/rejected,
   new registration (to branch admin and owner), gym status changed.

### M4.2 – Daily job extension
Add steps: subscription expiry reminders (15/7/1 days), membership transitions to EXPIRED,
membership reminders (7/3/1 days) to member and branch. All idempotent via `ref_key`.

**Acceptance (fixed Clock):** each reminder sent once; job run twice = no duplicates.

### M4.3 – Dashboards
1. `GET /manage/dashboard?branchId=` – active members, pending approvals, renewals due today
   and this week, expired this month, simple activity trend (logs per day, last 14 days);
   owner gets per-branch comparison rows.
2. Extend platform dashboard with inactive gyms (no logins in 14 days).

### M4.4 – Backend MVP readiness
1. `scripts/seed-demo` (dev profile only): 2 gyms, 3 branches, plans, 30 members, 30 days of
   logs – for frontend development and demos. Must refuse to run in prod.
2. Full regression run, OpenAPI export to `docs/openapi.json`.
3. Report and STOP. Next is GATE F0.

---

## 6.0 GATE F0 – Frontend design intake (MANDATORY STOP)

Before any frontend screen work:
1. Ask the user for their design material. Request specifically:
   - Figma link, images/screenshots, or reference apps/sites
   - Brand colours, fonts, logo, light/dark preference
   - Whether to keep Ant Design as the component library or use something else
   - Any screens they want to look a particular way (especially member Home, Log, Progress)
2. After receiving it, produce for approval (no code yet):
   - Design tokens (colours, typography, spacing, radius, shadows) for light and dark
   - The full screen inventory for MVP (spec section 11.3) mapped to the user's design
   - Short layout description per screen (header, sections, components, empty/loading/error states)
   - Navigation map per role
3. STOP. Start F1 only after the user approves the tokens and the screen list. If the user
   provides designs later for some screens, build those screens only after their design arrives.

## 7. FRONTEND MVP (only after GATE F0 approval)

General rules (all F milestones): follow approved design tokens exactly; English + Hindi;
light + dark; works at 360 px; loading/empty/error states on every screen; error codes handled
per spec 9.2 + D8; access token in memory only; API types generated or hand-written from
`docs/openapi.json`; Vitest + React Testing Library tests for forms, guards and key components.

### F1 – Frontend foundation
Theme from tokens, layouts per design, router and role guards, Axios client with refresh
queue, WakingUpScreen, error pages (pending, unavailable, access denied, not found), i18n,
PWA manifest, `vercel.json` rewrites.

### F2 – Auth and Platform Admin
Login (email/phone), forgot/reset (OTP), forced change password, set-password page; landing page;
gym registration page; platform dashboard, gym requests (approve/reject modals), gyms list and
detail with actions, plans, renewals due, settings with QR download, audit log.

### F3 – Gym Owner and Branch Admin
Owner: dashboard with branch comparison, gym profile, branches, branch admins, membership plans,
my subscription, GRACE banner. Shared: approvals, members list/detail with health charts,
memberships and renewals, bulk import with error download, QR posters, notifications.

### F4 – Member app
Member registration via branch QR, approval pending; bottom tabs Home, Log (quick form),
Progress (charts), Profile (membership, settings, consents, notifications); PWA install prompt.
(Buddy tab shows "coming soon" until Phase 5.)

### F5 – MVP quality and pilot
Playwright E2E: QR registration → approval → first log; gym block → service unavailable;
renewal flow; owner/branch scoping. Accessibility pass (labels, focus, contrast). Production
build on Vercel staging against Render staging. Report → user runs the pilot with 2–3 gyms.

---

## 8. PHASE 5 – Engagement and Pulse Buddy

### M5.1 – Streaks, badges, weekly summary
`StreakEngine`, `member_badges` (codes per spec Appendix B), daily job step to reset streaks,
`GET /me/badges`, streak fields in `/me/home`, weekly summary numbers (no AI).

### M5.2 – Buddy templates and settings
`buddy_message_templates` (+ seed in Hinglish, Hindi, English for each category),
`/platform/buddy-templates` CRUD, template selection engine (log reaction, morning message,
comeback, streak, goal hit), shown in `/me/home` and after logs.

### M5.3 – Pulse Buddy AI
**Open decision gate:** ask the user for the AI provider and API key setup before starting.
Spring AI with configurable provider; `ai_messages`, `ai_usage_daily`, `ai_weekly_recaps`;
`POST /me/buddy/chat` (TEXT or LOG_PROPOSAL JSON, spec 9.9/10.4), `GET /me/buddy/messages`,
`GET /me/buddy/usage`, `DELETE /me/buddy/messages`; ContextBuilder with anonymised context
(no name/phone/email); system prompt guardrails (spec 10.4); plan + consent + daily limit
checks; graceful fallback on provider error; lazy weekly recap `GET /me/weekly-recap`;
daily job deletes chat older than retention.
**Tests:** limit reached → `AI_LIMIT_REACHED`; AI disabled → `AI_DISABLED`; provider failure →
fallback message; proposal values validated; no PII in the prompt (assert on captured request).
Use a mocked AI client in tests – never call the real provider in CI.

### M5.4 – Retention features
Inactive member detection (daily job) + comeback notification; announcements
(`/manage/announcements`, `/me/announcements`); attendance (only when branch flag on:
`/manage/attendance/*`, `/me/attendance`).

### M5.5 – Branch transfers
`POST /owner/members/{id}/transfer`, `GET /owner/transfers`, transfer history table, D5 rules,
SINGLE_BRANCH plan prompt (return a flag telling the UI a new plan is needed).

### Mini gate → F6 – Frontend for Phase 5
Show the new screen list (Buddy chat, badges, announcements, attendance, transfer dialog);
ask for designs; build after approval.

---

## 9. PHASE 6 – Reports, data rights, hardening

### M6.1 – Reports
`GET /owner/reports/{type}?format=xlsx|pdf` (members, renewals, branch-summary, activity);
platform analytics and AI usage (`/platform/ai-usage`).

### M6.2 – Data rights and gym deletion
`GET /me/data-export`, `POST /me/delete-request` (+ admin processing); gym export ZIP,
schedule/cancel deletion, `DELETE /platform/gyms/{id}` with name confirmation, daily job
hard-delete after retention. Test that hard delete removes rows from EVERY tenant table.

### M6.3 – Gym branding
**Open decision gate:** ask the user which image storage to use (e.g. Cloudinary free tier).
Logo upload (size/type limits), URL stored in `gyms`, returned in `/auth/me` for the member header.

### Mini gate → F7 – Frontend for Phase 6
Reports pages, data rights screens, deletion flows, branding settings.

### M6.5 – Staff Pulsy (added at the user's request, D38)
1. Backend: V15 (staff_ai_consents, staff_ai_messages, staff_ai_usage_daily); `/api/v1/staff-buddy`: `GET /brief` (daily brief per role, template, no AI), `POST /chat` (free text through the AI, or a quick-question intent answered from templates), `GET/DELETE /messages`, `GET /usage`, `PUT /consent`; roles PLATFORM_ADMIN, GYM_OWNER, BRANCH_ADMIN; owner may pass branchId; context from ManageDashboardService / PlatformDashboardService; reply parser that keeps only the role's allowed actions and bounded drafts; staff usage counted in the platform cap; daily job deletes old staff chats.
2. Frontend: Pulsy page for each staff role (chat, quick-question chips, action buttons, draft card with "Use in announcement" and "Copy"), Pulsy brief card on the three dashboards, consent and usage meter, nav item, English and Hindi.
3. Tests: role and tenant scoping of the context (no member PII in the prompt, owner A never sees gym B, branch admin only own branch), plan flag, consent, limits, fallback, intents without AI calls, action filtering, retention; Vitest for the page and cards; accessibility scan of the Pulsy pages.

### M6.4 – Hardening
Security review checklist (spec 12.2), dependency scan, storage review (Neon size), slow query
review with realistic seed data (10 gyms × 3000 members × 90 days), load smoke test, final docs.

## 9a. PHASE 7 – Growth features (added at the user's request, 2026-10-20)

Goal: make PulsePort worth paying for. The user asked for the growth features from the
2026-10-20 suggestion list **except online fee collection** (skipped by the user), plus automatic
step and health tracking from the phone. Decisions: D48 (plan feature flags), D49 (Android app
with Health Connect), D50 (WhatsApp one-tap links), D51 (run mode).

**Rules for every M7 milestone**
- Full stack: backend (migration, API, tests) and frontend (screens in the existing R1/R2 style,
  English and Hindi, phone first at 360 px, light and dark) in one milestone. No separate
  mini design gate: the user asked for these features in the existing style.
- Migrations start at **V22**. **V20 is reserved** for M6.4 (its unmerged V18 must become V20) and **V21** belongs to the gym page directions change from a parallel session.
- Every new tenant table: `gym_id` (+ `branch_id` where relevant), central tenant filter,
  TenantGuard on find-by-id, `TenantTables` registry entry (hard delete and export), role matrix
  and tenant isolation tests, `@Audited` staff actions.
- Feature-gated milestones check the gym's plan flag (M7.1) on the server and show an
  "Included in higher plans" state in the UI instead of hiding the menu item.
- Run mode (D51): all M7 milestones back to back; each is tested and committed; one combined
  report at the end; push only after the user's OK.

### M7.1 – Plan tiers and feature gating (V22, D48)
Subscription plans gain feature flags: `enquiries`, `selfCheckIn`, `freeze`, `personalTraining`,
`classes`, `workoutPlans`, `referrals`, `staffAttendance`, `moneyDashboard`, `whatsappTools`,
`healthSync`. Existing plans get every flag on (no gym loses anything). Platform plan form gets
toggles; the pricing page lists included features; `/auth/me` and the owner subscription return
the gym's features; a `PlanFeatures` guard returns 403 `FEATURE_NOT_IN_PLAN` (new error code) for
gated endpoints; the UI shows an upgrade card. Tests: guard per flag, defaults on existing plans.

### M7.2 – Enquiries and trial passes (V23)
Walk-in and phone enquiries per branch: name, phone, source (walk-in, phone, Instagram, referral,
other), interest, next follow-up date, status NEW → FOLLOW_UP → TRIAL → JOINED / LOST (with
reason), notes timeline. Trial pass: 1-7 days, printable/shareable code. "Convert to member"
opens Add member prefilled and marks the enquiry JOINED. Lists: due today, overdue, by status;
dashboard tile "follow-ups due". Staff (owner, branch admin) only; feature `enquiries`.

### M7.3 – Member self check-in and at-risk list (V24)
Turns on the existing attendance (the branch switch said "later release"). Each branch gets a
fixed check-in QR (separate from the join QR); a signed-in member scans it (or taps "Check in"
in the app when the branch allows it) to record a visit, once per day per branch, only with an
active membership. Staff desk stays. "At risk" list: members whose visits dropped (no visit in
N days but logged before), feeding inactive members. Feature `selfCheckIn`.

### M7.4 – Membership freeze (V25)
Staff freeze a member's current membership for 7-90 days (reason required); the end date moves
by the frozen days; while frozen the member is shown as Frozen, gets no expiry reminders and
cannot check in; unfreeze early recomputes the days. Max freezes per membership set per gym.
Audited. Feature `freeze`.

### M7.5 – Trainers and personal training packages (V26)
Trainers per branch (name, phone, speciality, commission %, active) – no login. PT packages
(name, sessions, validity days, price). Sell a package to a member (amount recorded like a
membership), log each session (trainer, date), sessions left, expiry. Trainer summary per month:
sessions taken and commission amount. Member app shows "PT sessions left". Feature
`personalTraining`.

### M7.6 – Classes and slot booking (V27)
Weekly class schedule per branch (name, trainer, day, start, duration, capacity). Members book
from the app (only with an active membership), cancel up to a cut-off, waitlist promoted on
cancel with a notification. Staff see the roster and mark attendance. Feature `classes`.

### M7.7 – Workout and diet plans (V28)
Staff build plan templates (workout: days with exercises, sets, reps, rest; diet: meals with
items and notes) and assign one of each to a member with start date. Member app gets a "My plan"
screen with today's workout and meals. Feature `workoutPlans`.

### M7.8 – Member referral rewards (V29)
Each member gets a referral code/link to the branch join page (`?ref=`). When a referred member
is approved and gets a first membership, the referrer earns the gym's reward (N bonus days added
to the current or next membership), shown in both apps; the owner sets the reward (or turns it
off). Feature `referrals`.

### M7.9 – Staff attendance and payroll summary (V30)
Staff records per branch (branch admins and trainers plus other staff by name), monthly salary,
check-in/out by the owner or branch admin, leave days; monthly summary: days present, hours,
salary due (pro-rata), exportable to Excel. Feature `staffAttendance`.

### M7.10 – Owner money dashboard
Collected per day/month and per branch (memberships and PT amounts), dues coming up (renewals in
the next 30 days with plan prices), best-selling plans, average revenue per member, comparison with
last month; Excel export. No new tables. Feature `moneyDashboard`.

### M7.11 – WhatsApp one-tap reminders (V31, D50)
Lists for staff: renewals due, expired in the last 30 days, birthdays today, inactive members,
enquiry follow-ups. Each row has a WhatsApp button that opens `wa.me` with a pre-filled message
from a gym-editable template (English and Hindi, placeholders such as {name}, {plan}, {date},
{gym}); "sent" is recorded to avoid double messages. No Meta API, no cost. Feature
`whatsappTools`.

### M7.12 – Android app with automatic health sync (V32, D49)
Capacitor Android app wrapping the member PWA (same code, `/app`), package `com.pulseport.app`.
Reads from **Health Connect** after one system permission screen: steps, sleep sessions,
heart rate (resting), active calories, exercise sessions, weight. A background WorkManager job
syncs every ~1 hour and on app open. Backend `POST /me/health-sync` accepts daily batches
(source `HEALTH_CONNECT`), idempotent per day and metric; values from the phone fill in where the
member has not typed a value, and the member can still edit. Member Settings: "Sync from phone"
on/off, last sync time. Consent: the existing health-data consent covers it; the app explains
the permission before asking. Build a debug APK and a release AAB guide (Play Console upload is
the user's step). iPhone (HealthKit) is out of scope until the user has a Mac and an Apple
developer account. Feature `healthSync`.

---

## 10. Testing standards (all milestones)

### 10.1 Test types
| Type | Tool | Rule |
|------|------|------|
| Unit | JUnit 5 + Mockito | All business rules, engines, transition tables, date logic |
| Integration | Spring Boot Test + Testcontainers Postgres | Every endpoint: success, validation error, each business error |
| Role matrix | Integration | Every endpoint × every role → expected status |
| Tenant isolation | Integration | See 10.2 – mandatory for every tenant-owned endpoint |
| Job tests | Integration + fixed `Clock` | Dates, idempotency, partial failure |
| Frontend unit | Vitest + RTL | Forms, guards, interceptor, key components |
| E2E | Playwright | Critical flows (F5) |

### 10.2 Tenant isolation matrix (for each new tenant-owned endpoint)
- Gym Owner of gym A → resource of gym B → 404
- Branch Admin of branch A1 → resource of branch A2 (same gym) → 404
- Member X → resource of member Y (same branch) → 404
- Passing someone else's `branchId`/`gymId` as a parameter never widens the scope
- List endpoints never include rows from other tenants (assert on seeded data)

### 10.3 Shared test data
Use a reusable fixture builder: 2 gyms, each with 2 branches, an owner, 1 branch admin per
branch, 3 members per branch. All integration tests build on it.

### 10.4 Coverage
Aim for ≥ 80% line coverage on service classes (JaCoCo report in CI). Do not chase coverage
with meaningless tests.

---

## 11. Additional error codes (beyond spec 9.2)
`TOKEN_INVALID` (401), `PASSWORD_CHANGE_REQUIRED` (403), `PHONE_LOGIN_AMBIGUOUS` (400),
`INVALID_STATUS_TRANSITION` (422), `GYM_REJECTED` (403), `STORAGE_UNAVAILABLE` (503, M6.3: image storage not configured or not answering). Add new ones only with a report note.

---

## 12. Open decisions (ask the user when you reach them)
| Decision | When |
|----------|------|
| Production email provider (Gmail SMTP / Brevo / other) | M1.5 |
| Subscription pricing: per gym or per branch | Decided: per gym (D37) |
| AI provider, model and API key | M5.3 |
| Image storage provider for logos | Decided: Cloudinary free tier (D40) |
| Frontend design | GATE F0 and mini gates |

---

## 13. `docs/PROGRESS.md` format (create it if missing, keep it updated)
```
| Milestone | Status | Date | Tests (total) | Notes |
|-----------|--------|------|---------------|-------|
| Phase 0   | DONE   |      |               |       |
| M1.1      | DONE   |      |               |       |
| M1.2      | DONE   |      | 73            |       |
| M1.2-FIX  | TODO   |      |               |       |
| M1.3a     | TODO   |      |               |       |
...
```
Statuses: TODO, IN_PROGRESS, WAITING_APPROVAL, DONE, BLOCKED (with reason).
