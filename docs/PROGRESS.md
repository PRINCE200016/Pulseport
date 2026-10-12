# PulsePort – Progress

See `docs/MASTER_PLAN.md` for milestone scope. Statuses: TODO, IN_PROGRESS, WAITING_APPROVAL, DONE, BLOCKED.

| Milestone | Status | Date | Tests (total) | Notes |
|-----------|--------|------|---------------|-------|
| Phase 0   | DONE   |      |               | Foundation (backend skeleton, frontend skeleton, DevOps) |
| M1.1      | DONE   |      |               | V1, V2 migrations, platform admin bootstrap |
| M1.2      | DONE   | 2026-10-10 | 73      | Auth endpoints, refresh tokens, OTP, security filters, tenant filter, subscription guard. |
| M1.2-FIX  | DONE   | 2026-10-10 | 98     | D8 TOKEN_INVALID; tenant filters on REQUIRES_NEW and async; coverage table in docs/AUTH_TEST_COVERAGE.md |
| M1.3a     | DONE   | 2026-10-10 | 221    | V4 migration; audit (@Audited); GymStatusService; public gym registration; approve/reject |
| M1.3b     | DONE   | 2026-10-10 | 271    | Hold/block/activate; plan management; subscription history and renewals; renewals due |
| M1.3c     | DONE   | 2026-10-10 | 305    | Dashboard; gym list/detail; settings; registration QR (PNG/PDF, bilingual, embedded Noto fonts per D20); audit log search; owner subscription with receipts; CI fixed |
| M1.4      | DONE   | 2026-10-11 | 312    | Daily job: ordered steps, per-gym transactions, ACTIVE->GRACE->BLOCKED, subscription expiry, retryable PARTIAL_FAILURE |
| M1.5      | DONE   | 2026-10-11 | 345 | Staging deployed by the user (Neon + Render, Singapore); smoke test passed. Email over Brevo HTTP API (D21); OpenAPI complete with security schemes and a completeness test; prod Docker image verified (env vars only) and smoke-tested in CI; smoke-test scripts; Flyway over the Neon direct endpoint (D23); DEPLOYMENT.md for Neon/Render Singapore and Brevo |
| M2.0      | DONE   | 2026-10-11 | 364 | Added at the user's request: forged X-Forwarded-For fix; per-user/per-IP API budget; overload guard (10 at once, fast 429 + Retry-After); body, pool, query and transaction limits; graceful shutdown; k6 load test with measured capacity (D24, D25) |
| M2.1      | DONE   | 2026-10-11 | 395 | Gym profile; branches with plan limit and fixed QR tokens; Branch Admins with emailed temporary passwords; branch QR PNG and bilingual poster; account and branch changes take effect on the next request (D26, D27); shaped-width poster centring (D20) |
| M2.2      | DONE   | 2026-10-11 | 408 | V5 member data model; membership plans (owner manage, staff read); set-password links; review fixes: login limit counts failures only, shared-phone leak, 72-char passwords, activate message, sort allow-list (D28). M2.2–M4.4 pre-approved by the user; stop at GATE F0 |
| M2.3      | DONE   | 2026-10-11 | 415 | Public join page and member registration with consent; approvals (member code, first membership, gym-wide member limit) and rejections with emails; fixed a branch-filtered member-limit count (D29) |
| M2.4      | DONE   | 2026-10-11 | 423 | Member list (coverage state, search), detail, edits, status; memberships assign/renew/cancel; renewals due (D30) |
| M2.5      | DONE   | 2026-10-11 | 429 | Bulk member import (template, per-row validation, member limit, error file, set-password emails, zip-bomb guard) (D31). Phase 2 complete |
| M3.1      | DONE   | 2026-10-11 | 442 | V6 health tables; workout types with Appendix A seed and Platform Admin management; memberships scoped by current branch (D5 fix) |
| M3.2      | DONE   | 2026-10-11 | 450 | Member API (/me): Home, profile, settings and consents, goals, membership, daily log, workouts, weights, progress; calorie engine (D32) |
| M3.3      | DONE   | 2026-10-11 | 453 | Staff activity view with sleep as an average only (D14); D5 scope after transfer. Phase 3 complete |
| M4.1      | DONE   | 2026-10-11 | 457 | Notifications (V7): list, unread count, mark read; emitted for gym decisions/status changes, new registrations, member decisions (D33) |
| M4.2      | DONE   | 2026-10-11 | 473 | Daily job: subscription and membership reminders, membership expiry; exactly once (D33) |
| M4.3      | DONE   | 2026-10-11 | 476 | Owner/branch dashboard (/manage/dashboard) with per-branch rows and 14-day activity trend; inactive gyms on the platform dashboard (D34) |
| M4.4      | DONE   | 2026-10-11 | 478 | Demo data (scripts/seed-demo.sh/.ps1, never in prod) and docs/openapi.json; backend MVP complete; Design.md updated through M4.4 |
| GATE F0   | DONE   | 2026-10-11 |         | Approved by the user: docs/Design.md v1.2 (tokens, phone-first shells per role, screen inventory, coverage matrix) |
| F1        | DONE   | 2026-10-11 | 25 (frontend) | Frontend foundation: Design.md tokens and light/dark/system theme; API client (single-flight refresh serialised across tabs, error codes routed per Design.md 9, short 429 GET retry); boot with WakingUpScreen and session restore; RoleGuard and safe ?next=; Public, Platform/Owner/Branch and Member shells; status pages; en/hi; PWA colours; Vercel rewrite to Render staging |
| F2        | DONE   | 2026-10-11 | 95 (frontend, F2-F4) | Shared screen kit (Motion, DataTable with phone cards, FilterBar in the URL, ResponsiveSheet, forms with server field errors, typed API from openapi.json); landing, login, password flows, gym registration, notifications; all Platform Admin screens. OpenAPI fixes: ErrorResponse schema and four clashing schema names (with tests) |
| F3        | DONE   | 2026-10-11 | (see F2) | Owner: branches, branch admins, membership plans, gym profile, subscription. Shared staff: dashboard, approvals, members (detail, renew, edit, activity with sleep average only), renewals, bulk import, branch QR; owner branch scope; nav badges; dated grace banner |
| F4        | DONE   | 2026-10-11 | (see F2) | Member app: Today Pulse, quick log, progress, profile hub, goals, membership, settings and consents, password, join page, PWA install. Main bundle 242 KB gz. Not yet checked in a real browser (F5) |
| F5        | IN_PROGRESS | 2026-10-11 |        | E2E, accessibility pass, staging build |
| M5.1      | DONE   | 2026-10-12 |     | Streaks (StreakEngine), Appendix B badges with BADGE_EARNED notification, /me/badges, /me/weekly-summary, Home streak, STREAKS_RESET job step (V8) |
| M5.2      | DONE   | 2026-10-12 | 581 (with M5.3) | V12 buddy_message_templates with 75 seeds (Hinglish, Hindi in Devanagari, English); /platform/buddy-templates CRUD (audited); BuddyTemplateEngine; Pulsy message on Home and reactions after daily log, workout and weight saves; comeback nudge uses COMEBACK templates; buddy_name default Pulsy (D36). Assumptions: Home message derived without stored state (MORNING from yesterday's data before the first log, COMEBACK after 7+ days away); no {name} placeholder (no PII in templates); weight saves get a neutral reaction (spec 10.1). Buddy settings already existed in PUT /me/settings |
| M5.3      | DONE   | 2026-10-12 | 581 (with M5.2) | V11 ai_messages, ai_usage_daily, ai_weekly_recaps; Gemini REST client (key in header only); /me/buddy/chat, messages, usage, delete; lazy /me/weekly-recap; anonymised context; guardrails; plan flag, AI consent, atomic per-member limit, global daily cap with fallback; OLD_BUDDY_MESSAGES_DELETED job step (D35). Assumptions: history = last 6 messages (spec 10.5); member limit = min(plan limit, config); messages list uses page/size. Not verified against the live Gemini API (tests use a fake client) |
| M5.4      | DONE   | 2026-10-12 |     | Inactive members and comeback nudge; announcements with 30-day purge; attendance behind the branch flag (V9) |
| M5.5      | DONE   | 2026-10-12 | 520 | Owner branch transfers with history, D5 rules, single-branch plan flag (V10) |
| F6        | TODO   |      |               |       |
| M6.1–M6.4 | TODO   |      |               |       |
| F7        | TODO   |      |               |       |
