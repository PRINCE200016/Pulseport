# PulsePort – Project Rules

## Product
PulsePort is a multi-tenant SaaS for gyms. Roles: PLATFORM_ADMIN (us), GYM_OWNER (owns a gym with
one or more branches), BRANCH_ADMIN (manages one branch), MEMBER. One shared PostgreSQL database;
every tenant-owned row has gym_id (and branch_id where relevant). Full spec: docs/PulsePort_Spec_v1.0.pdf

## Repository layout (monorepo)
/backend   Java 21, latest stable Spring Boot, Maven
/frontend  React + Vite + TypeScript
/docs      specification
/.github   CI and backup workflows

## Backend conventions
- Base package com.pulseport, organised by module (auth, registration, platform, gym, member, ...)
  plus common/, config/, security/, tenant/, audit/, jobs/.
- PostgreSQL (Neon). Schema changes ONLY via Flyway migrations. Never use ddl-auto=update.
- BIGINT identity primary keys; human-readable codes in separate unique columns.
- Status/type columns: VARCHAR + CHECK constraint, mapped to Java enums.
- TIMESTAMPTZ in UTC; DATE fields in gym timezone (default Asia/Kolkata).
- All APIs under /api/v1. Every response uses the envelope:
  { "success": bool, "data": ..., "message": "...", "errorCode": "...", "fieldErrors": [...], "requestId": "..." }
- Errors via a single @RestControllerAdvice using the error codes in spec section 9.2.
- Paginated lists: page, size (max 100), sort. Return items, page, size, totalItems, totalPages.
- DTOs for all requests/responses (never expose entities). Bean Validation on every request DTO.
- Tenant filtering is NEVER written by hand in queries. It is applied centrally (Hibernate filter
  enabled per request from TenantContext) plus TenantGuard for find-by-id. Out-of-scope = 404.
- Every admin action is audited with @Audited.
- Secrets only via environment variables. Never commit secrets.

## Free-tier constraints (must respect)
- GET /api/v1/health must NOT touch the database (keep-alive ping).
- HikariCP: minimumIdle=0, short idleTimeout; use the Neon pooled connection string.
- No @Scheduled jobs. Scheduled work runs via POST /api/v1/internal/jobs/daily,
  protected by header X-Cron-Key (constant-time compare with CRON_SECRET). Jobs must be idempotent
  (job_runs table).
- Keep startup light; the app runs on a small-memory free instance.
- Never store images or binary files in the database.

## Frontend conventions
- Ant Design, React Router, TanStack Query + Axios, Zustand (auth only), React Hook Form + Zod,
  Recharts, Day.js, react-i18next (en, hi), vite-plugin-pwa.
- All API calls go to relative /api/v1 (Vercel rewrites to Render). No hard-coded backend URLs.
- Access token in memory only (never localStorage). Refresh token is an HttpOnly cookie.
- Axios interceptor: on TOKEN_EXPIRED refresh once (queue parallel requests) then retry.
- Error codes ACCOUNT_PENDING / GYM_BLOCKED / GYM_ON_HOLD / GYM_PENDING_DELETION redirect to
  public pages. Header X-Gym-Status: GRACE shows a warning banner.
- Admin areas: sidebar layout, responsive. Member area: mobile-first with bottom tabs.
- Every screen must work at 360px width, in English and Hindi, light and dark mode.

## Working style
- Before coding a milestone, write a short plan and list files to be created/changed.
- Work in small commits with clear messages.
- Write tests with the code (JUnit 5, Mockito, Testcontainers for Postgres; Vitest for frontend).
- After each milestone: run all tests, summarise what was done, list anything not done, then STOP
  and wait for review.
- If the spec is unclear, ask instead of guessing. Do not add features outside the current phase.
