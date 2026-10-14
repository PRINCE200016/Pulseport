# PulsePort – Hardening review (M6.4)

Results of the M6.4 review (MASTER_PLAN M6.4, spec 12.2), October 2026. Decisions are in
MASTER_PLAN D42; setup steps for backups are in DEPLOYMENT.md section 9.

---

## 1. Security checklist (spec 12.2)

| Area | Control (spec 12.2) | Where it is enforced | Tests |
|---|---|---|---|
| Tenant isolation | Central Hibernate filters + TenantGuard + cross-tenant tests | `security/TenantHibernateFilters` (one definition), `TenantFilterEnabler` and `TenantAwareJpaTransactionManager` (request, REQUIRES_NEW and async), `TenantGuard` for find-by-id (out of scope = 404); staff scope follows the member's current branch (D5) via `ScopedMembers`; public pages resolve the gym only from the QR token | `TenantIsolationIntegrationTest`, per-feature scope tests (e.g. `MemberDataRightsIntegrationTest.scope`, `GymPageIntegrationTest.scopeAndRoles`, `PlatformRoleMatrixIntegrationTest`); `GymDeletionIntegrationTest.registryIsComplete` fails if a new table with `gym_id` is missing from the hard delete/export registry |
| Authentication | BCrypt, short-lived JWT, rotating hashed refresh tokens, rate-limited login and OTP | BCrypt `PasswordEncoder`; access token 15 min (`JWT_ACCESS_TTL_MIN`); refresh tokens random, hashed, HttpOnly cookie, rotated, revoked on reuse (D9); login limits count failures (D7, D28); OTP stored as HMAC; account and branch changes take effect on the next request (D26); anonymised members cannot sign in | `AuthFlowIntegrationTest`, `RefreshTokenServiceIntegrationTest`, `RateLimitAndOverloadIntegrationTest`, `AuthServiceTest` |
| Transport | HTTPS everywhere (Vercel and Render provide TLS) | Vercel and Render terminate TLS; the API is same-origin through the Vercel rewrite (no third-party cookies); `vercel.json` sets `X-Content-Type-Options`, `X-Frame-Options: DENY`, `Referrer-Policy`, `Permissions-Policy` | Staging check at F5 (security headers present) |
| Secrets | Environment variables; rotate JWT and cron secrets if leaked | Only env vars (`.env*` git-ignored, `.env.example` placeholders); prod profile fails fast without required secrets (D21); keys never logged (`AiProperties`/`CloudinaryProperties` `toString`, Brevo key, OTP bodies hidden); Cloudinary secret only signs; gitleaks job in CI with `.gitleaksignore` for reviewed placeholders (D42) | `EmailSenderConfigTest`, `CloudinaryImageStorageTest` (secret never sent or logged), CI secret scan |
| Input | Validation on every DTO; Excel import sanitised; file size limits | Bean Validation on request DTOs + one `@RestControllerAdvice`; import: FastExcel streaming, 2 MB / 1000 rows / zip-bomb guard, formula-safe cells (`SpreadsheetText`); body 1 MB, uploads 3 MB only on the import/logo/photo paths (`OverloadProtectionFilter.isUpload`); images checked by magic bytes, SVG refused (`ImageUploads`); HTML emails escape every value and link only http(s) (`EmailHtml`); PDF logo fetch only from `res.cloudinary.com` over HTTPS, 2 MB / 5 s (`RemoteImages`, SSRF guard); gym-page website must be https, external links `noopener noreferrer nofollow` | Import tests, `GymLogoIntegrationTest.validation`, `GymPageIntegrationTest.validation`, `WelcomeKitTest.htmlEscapes...` and `remoteImagesOnlyFetchCloudinaryHttpsAsPng` |
| Auditability | Audit log for all admin actions | `@Audited` on state-changing admin/staff methods; gym status changes through `GymStatusService` (D10); audit rows contain no personal data for deletions; the audit trail survives a gym hard delete | `AuditAspectIntegrationTest`, audit assertions in feature tests |
| Backups | Weekly pg_dump; tested restore | `.github/workflows/backup.yml` (weekly encrypted dump + restore check, 90 days); it needs the two repository secrets (DEPLOYMENT.md 9.1) | Workflow run |
| Dependencies | Dependabot alerts on the GitHub repository | `.github/dependabot.yml`; Boot 3.5.16 + pinned patched libraries; accepted advisories with reasons in D42 | CI |

The controller review found every request body `@Valid` and every endpoint behind a role rule.

### 1.1 Follow-ups (not blockers)

1. **No Content-Security-Policy header** in `frontend/vercel.json` (verified). A CSP would limit the damage of any future XSS. Suggested start: `default-src 'self'; img-src 'self' data: blob: https://res.cloudinary.com; connect-src 'self'; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; frame-ancestors 'none'; base-uri 'self'; form-action 'self'` — verify against the PWA service worker and AntD inline styles before enabling (try `Content-Security-Policy-Report-Only` first).
2. **HSTS**: not set in `vercel.json`; verify whether Vercel adds `Strict-Transport-Security` on the production domain (it does for `*.vercel.app`); set it explicitly for a custom domain.
3. **Public data**: the branch welcome page shows only owner-entered fields, branch address/phone and plans (D41); gym codes appear in referral links by design (D43) — acceptable, they are printed on posters anyway.
4. **Startup time** on the free instance (~92 s at 0.1 CPU) can exceed Render's port scan once; a redeploy fixes it (observed 2026-10-15). Paid instance or lighter startup if it recurs.

## 2. Dependency scan

The backend was scanned with the OSV database (every resolved Maven artifact) and the frontend with
`npm audit`. Spring Boot moved to 3.5.16, and patched releases of the same line are pinned in
`pom.xml` where Boot still manages a version with advisories. 23 vulnerable artifacts went down to
one, which does not apply: spring-webmvc advisories that need SSE view fragments or XsltView. The
accepted risks and reasons are in D42.

## 3. Slow-query review

### 3.1 Data set

`scripts/perf-seed.sql` fills a throwaway database (its name must contain `perf`) with the size
named in the plan: 10 gyms × 3 branches × 3000 members, 90 days of health, workout, weight,
attendance, notification and Pulse Buddy usage logs, about 3.3 million rows. Every account uses
the demo password.

```bash
createdb pulseport_perf            # then start the backend once against it so Flyway migrates it
psql -d pulseport_perf -f scripts/perf-seed.sql
```

### 3.2 Screens

Every main API call of each role (Platform Admin, gym owner, branch admin, member) was timed on
this data with warm caches: **14–110 ms** each. The query plans use the existing indexes, so no new
index was needed. A covering index for the member trend chart was tried and rejected: it saved time
only on a cold cache, and cost 47 MB of the 0.5 GB Neon limit.

V18 drops `idx_weight_logs_member_date`, an exact duplicate of the index behind
`uq_weight_logs_member_date` (7 MB on this data). Every other index on the large tables is in use.

### 3.3 Owner reports

PDF reports were very slow: each table cell created a new OpenPDF `FontSelector`, and each one
re-read the font files. `PdfFonts.phrase` now builds the same Latin and Devanagari runs itself
(`PdfFontsPhraseTest` compares them with FontSelector's). It also keeps zero-width joiners inside
a Hindi word in the Devanagari run. Both fonts have these characters, so FontSelector used to split
the word and its conjunct was not shaped.

| Report (one gym, 3000 members) | Excel | PDF before | PDF after |
|--------------------------------|-------|------------|-----------|
| Members | 0.3–0.5 s | 107 s | 1.3–2.0 s |
| Activity | 0.6–1.0 s | 104 s | 1.3–1.7 s |
| Renewals | 0.15 s | 13–25 s | 0.35 s |
| Branch summary | 0.15 s | 0.7 s | 0.2 s |

These were measured with a 384 MB heap, the same as the 512 MB Render instance.

## 4. Load smoke test

`scripts/load-test.js` now has a gym owner mix (`-e MIX=owner`): dashboard, member list and search,
renewals, inactive members and unread count. Run on the perf data set with a 384 MB heap, the
serial GC, and no CPU limit, ramping to 100 simultaneous users:

| Requests | Served | p95 latency | Server errors | Memory after |
|----------|--------|-------------|---------------|--------------|
| 2,370 in about 2 minutes | 100% | 183 ms | 0 | about 350 MB |

The code is not the bottleneck. On Render's free instance, CPU (0.1) is the limit, as measured in
DEPLOYMENT.md 6.3.

## 5. Storage review (Neon free tier: 0.5 GB)

On the perf data set the database is **630 MB**, already over the free limit:

| Table | Rows | Size with indexes |
|-------|------|-------------------|
| daily_health_logs | 1.57 M | 257 MB |
| workout_logs | 0.86 M | 141 MB |
| attendance | 0.36 M | 113 MB |
| weight_logs | 0.23 M | 37 MB (30 MB after V18) |
| notifications | 0.12 M | 32 MB |
| ai_usage_daily | 0.11 M | 15 MB |
| everything else | | under 40 MB |

That is about **0.23 KB per active member per day**, or about 85 KB per member per year when members
log on most days. **0.5 GB holds roughly 6,000 member-years of activity**: for example 10 gyms with
300 active members each for 2 years, or 30,000 members for about 2.5 months. Activity logs are 95%
of the total; accounts, profiles and memberships are small.

Already in place: no images or files in the database (Cloudinary), compact schema, Pulse Buddy chat
retention (30 days), purge of expired announcements and tokens, hard delete of closed gyms.

Not yet in place, needs a decision (spec challenge 8):

1. **Storage monitoring.** Show the database size on the Platform dashboard, with a warning at
   70% of the plan's limit. This is cheap (`pg_database_size`) and makes the limit visible before
   Neon suspends the project.
2. **Activity retention or archival.** For example, keep daily logs for 12 months online and roll
   older ones up into monthly totals per member, or export them to the encrypted backup and delete
   them.
3. **Notification retention.** Delete read notifications older than 90 days.
4. **Paid Neon plan** once the pilot grows past a few hundred active members. It removes the limit
   without losing history.

## 6. Running the checks again

- Dependencies: Dependabot pull requests; the OSV and `npm audit` scan before each release.
- Secrets: the CI `secrets` job on every push.
- Performance: seed `pulseport_perf`, start the backend on it, time the screens and reports, and
  run `scripts/load-test.js` with `MIX=owner` (DEPLOYMENT.md 6.4).
