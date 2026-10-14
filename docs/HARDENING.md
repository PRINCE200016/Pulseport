# PulsePort – Hardening review (M6.4)

Results of the M6.4 review (MASTER_PLAN M6.4, spec 12.2), October 2026. Decisions are in
MASTER_PLAN D42; setup steps for backups are in DEPLOYMENT.md section 9.

---

## 1. Security checklist (spec 12.2)

| Area | Control | Status and evidence |
|------|---------|---------------------|
| Tenant isolation | Central Hibernate filters, TenantGuard, cross-tenant tests | Done. Filters are enabled per request from TenantContext; find-by-id goes through TenantGuard (out of scope = 404). `TenantIsolationIntegrationTest`, `TenantHibernateFiltersTest`. |
| Authentication | BCrypt, short-lived JWT, rotating hashed refresh tokens, rate-limited login and OTP | Done. `AuthFlowIntegrationTest`, `RefreshTokenServiceIntegrationTest`, `RateLimitAndOverloadIntegrationTest`. |
| Transport | HTTPS everywhere | Done by the hosts (Vercel and Render TLS); the API is reached same-origin through the Vercel rewrite. |
| Secrets | Environment variables only | Done. gitleaks runs in CI over the full history; the only findings are documented placeholders, listed in `.gitleaksignore`. |
| Input | Validation on every DTO, sanitised Excel import, size limits | Done. Every controller was reviewed: each request body is `@Valid`, each endpoint has a role rule. The member import reads cell values as text, never evaluating formulas, and is limited to 2 MB; request bodies are limited to 1 MB. Every exported spreadsheet escapes text that starts like a formula (`SpreadsheetText`). |
| Auditability | Audit log for all admin actions | Done. `@Audited` on admin actions; `AuditAspectIntegrationTest`. |
| Backups | Weekly pg_dump, tested restore | Done. `.github/workflows/backup.yml`: weekly dump of the public schema, restore into a throwaway PostgreSQL 18 with checks, AES-256 encryption, 90-day artifact. Needs the two repository secrets (DEPLOYMENT.md 9.1). |
| Dependencies | Dependabot alerts | Done. `.github/dependabot.yml` (Maven and npm weekly, Actions monthly). |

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
