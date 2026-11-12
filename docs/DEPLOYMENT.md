# PulsePort – Deployment Guide

Staging and production run on free tiers, all in the **Singapore** region, close to users in India:

| Layer    | Platform   | Region                                   | Notes                                       |
|----------|------------|------------------------------------------|---------------------------------------------|
| Database | **Neon**   | AWS Asia Pacific (Singapore), `ap-southeast-1` | Postgres 16, pooled connection string |
| Backend  | **Render** | Singapore                                | Free web service, Dockerfile in `backend/`  |
| Email    | **Brevo**  | –                                        | Transactional email HTTP API (D21)          |
| Frontend | **Vercel** | –                                        | From the frontend milestones on (not in Phase 1) |

Render's free web services block outbound SMTP (ports 25, 465 and 587), so email is sent through
Brevo's HTTPS API, never SMTP (decision D21).

---

## 1. Local development

### Docker Compose (database, backend, MailHog)

```bash
docker compose up --build
```

| Service     | URL                                    |
|-------------|----------------------------------------|
| Backend API | <http://localhost:8080/api/v1>           |
| Swagger UI  | <http://localhost:8080/swagger-ui.html>  |
| MailHog UI  | <http://localhost:8025>                  |

Compose runs the `dev` profile with local-only secrets and `MAIL_PROVIDER=SMTP` pointing at MailHog,
so emails (including password-reset codes) appear in the MailHog UI.

### Backend from the IDE or `mvnw`

Start only the database (`docker compose up db`), then run the backend with the `dev` profile (the
default). `MAIL_PROVIDER` defaults to `LOGGING`: emails are written to the log, and in `dev` the
password-reset code is printed so you can use it. See `backend/.env.example` for every variable.

### Frontend

```bash
cd frontend
npm install
npm run dev        # http://localhost:5173; /api is proxied to http://localhost:8080
```

The frontend always calls the relative path `/api/v1`; there is no backend URL in frontend code.

### Pulsy without a Gemini key (local stub)

`scripts/gemini-stub.mjs` stands in for the Gemini API, so the member chat takes the same success
path as in production. A keyword in the chat message picks the reply:

| Keyword | Reply the app receives |
|---------|------------------------|
| (none) | `TEXT` |
| `#proposal` | `LOG_PROPOSAL` with steps, sleep and water; `workouts` is `[]` |
| `#workout` | `LOG_PROPOSAL` with one workout; steps, sleep and water are `null` |
| `#reject` | `TEXT` "could not log that" (proposal out of range), `proposal: null` |
| `#fenced` | `TEXT` (reply wrapped in a ```json fence, still accepted) |
| `#badjson`, `#blocked`, `#error`, `#slow` | fallback: `TEXT`, `fallback: true`, the message is given back |

```bash
node scripts/gemini-stub.mjs                       # http://localhost:8790 (GEMINI_STUB_PORT to change)
# start the backend with these two variables, e.g. in the IDE run configuration or the shell:
GEMINI_BASE_URL=http://localhost:8790 GEMINI_API_KEY=dummy ./mvnw spring-boot:run
```

The member needs Pulse Buddy in the gym's plan and the AI consent on (Settings). After the daily
limit the chat answers 429 `AI_LIMIT_REACHED`. Inside `data` every field is present; absent values are
`null` (only the response envelope leaves nulls out).

---

## 2. Neon (database)

The old `us-east-2` project is replaced by a new project in Singapore. Delete the old project once
the new one works.

1. Neon console → **New project**
   - Name: `pulseport`
   - Postgres version: **16**
   - Region: **AWS Asia Pacific (Singapore)**
2. Branches: the project starts with `main` (production). Create a branch **`staging`** from `main`
   (Branches → New branch). Staging uses its own branch, so it never touches production data.
3. Open the `staging` branch → **Connect**:
   - Database: `neondb`, role: `neondb_owner`
   - Turn **Connection pooling ON** (the host contains `-pooler`).
4. Neon shows a URL like
   `postgresql://neondb_owner:<password>@ep-xxxx-pooler.ap-southeast-1.aws.neon.tech/neondb?sslmode=require`.
   The backend needs it split into three variables, in JDBC form, **without** the user and password
   in the URL:

   | Variable            | Value                                                                              |
   |---------------------|------------------------------------------------------------------------------------|
   | `DATABASE_URL`      | `jdbc:postgresql://ep-xxxx-pooler.ap-southeast-1.aws.neon.tech/neondb?sslmode=require` |
   | `DATABASE_USERNAME` | `neondb_owner`                                                                     |
   | `DATABASE_PASSWORD` | the password shown by Neon                                                         |
   | `FLYWAY_URL`        | Same URL **without** `-pooler` in the host (Neon's direct endpoint), e.g. `jdbc:postgresql://ep-xxxx.ap-southeast-1.aws.neon.tech/neondb?sslmode=require` |

   The application always uses the pooled `DATABASE_URL`. Flyway migrations use the direct
   `FLYWAY_URL`, as Neon recommends for schema changes. `FLYWAY_URL` is optional: without it,
   Flyway uses the pooled URL with a transaction-scoped lock, which also works through the pooler.

5. Do not create tables by hand. Flyway creates the schema on the first start of the backend.

Notes:

- The connection pool is tuned for Neon's free tier (`minimum-idle: 0`, `maximum-pool-size: 5`,
  short idle timeout), so the database can scale to zero when the app is idle.
- Never paste the connection string into code, commits, issues or chat. If it leaks, reset the
  role password in Neon (Roles → `neondb_owner` → Reset password) and update Render.

---

## 3. Brevo (email)

### 3.1 Create the account

1. Sign up at <https://www.brevo.com> (the free plan allows 300 emails per day).
2. Complete the profile (company name, address). Brevo may review new accounts before
   transactional email is enabled; this can take up to a day.

### 3.2 Verify the sender

The address in `MAIL_FROM` must be a sender Brevo has verified, otherwise Brevo rejects the email.
1. Brevo → **Senders, Domains & Dedicated IPs** → **Senders** → **Add a sender**.
2. From name `PulsePort`, from email e.g. `noreply@<your-domain>`. Brevo emails a code to that
   address; enter it to verify.
3. Recommended for deliverability: **Domains** → **Add a domain** and add the DKIM and DMARC DNS
   records Brevo shows. Free mailbox addresses (Gmail, Outlook) work for a first test but are more
   likely to land in spam.

### 3.3 Create the API key

1. Brevo → **SMTP & API** → **API keys** → **Generate a new API key**, name it `pulseport-staging`.
2. Copy the key (`xkeysib-...`). Brevo shows it only once. Store it only in Render's environment
   variables (and a password manager). Never commit it.
3. If Brevo's IP restriction for API keys (**Security → Authorized IPs**) is enabled, requests from
   Render can be refused with HTTP 401. Either add Render's outbound IP addresses (Render service →
   **Connect** → **Outbound**) or turn the restriction off for this key.
4. Use a separate key per environment (staging, production) so one can be revoked alone.

---

## 4. Render (backend)

1. Render → **New** → **Web Service** → connect the GitHub repository `PRINCE200016/Pulseport`.
2. Settings:

   | Setting           | Value                     |
   |-------------------|---------------------------|
   | Name              | `pulseport-api-staging`   |
   | Region            | **Singapore**             |
   | Branch            | `master`                  |
   | Root directory    | `backend`                 |
   | Runtime           | Docker                    |
   | Instance type     | Free                      |
   | Health check path | `/api/v1/health`          |
   | Auto-deploy       | On commit                 |

3. **Environment variables** (Environment tab). Every value is required unless marked optional.

   | Variable                          | Value / how to create it |
   |-----------------------------------|--------------------------|
   | `SPRING_PROFILES_ACTIVE`          | `prod` (also the image default) |
   | `DATABASE_URL`                    | JDBC pooled URL from section 2 |
   | `DATABASE_USERNAME`               | `neondb_owner` |
   | `DATABASE_PASSWORD`               | Neon password |
   | `FLYWAY_URL`                      | Recommended: direct (non-pooled) JDBC URL from section 2, used only for migrations |
   | `JWT_SECRET`                      | Base64, at least 32 bytes decoded (see section 7) |
   | `OTP_SECRET`                      | Base64 random value (see section 7) |
   | `CRON_SECRET`                     | Random value, at least 32 characters (see section 7) |
   | `PLATFORM_ADMIN_EMAIL`            | The Platform Admin login email |
   | `PLATFORM_ADMIN_INITIAL_PASSWORD` | Strong temporary password; must be changed at first login. Startup fails if no admin exists and this is missing. |
   | `FRONTEND_ORIGIN`                 | Frontend URL for CORS, e.g. `https://pulseport-rho.vercel.app` (use `http://localhost:5173` until the frontend is deployed) |
   | `PUBLIC_BASE_URL`                 | Public frontend URL used in QR codes and links (same as above) |
   | `API_PUBLIC_URL`                  | Optional (D70). Backend URL for signed receipt links, e.g. `https://pulseport-api-staging.onrender.com`, so the Android app opens receipts in the browser or PDF viewer. Default `PUBLIC_BASE_URL` |
   | `MAIL_PROVIDER`                   | `BREVO` (the prod profile refuses anything else) |
   | `BREVO_API_KEY`                   | Key from section 3.3 |
   | `MAIL_FROM`                       | Verified sender address from section 3.2 |
   | `MAIL_FROM_NAME`                  | `PulsePort` (optional) |
   | `JWT_ACCESS_TTL_MIN`              | `15` (optional) |
   | `JWT_REFRESH_TTL_DAYS`            | `30` (optional) |
   | `JAVA_TOOL_OPTIONS`               | Optional; the image already sets `-XX:MaxRAMPercentage=75.0 -Xss512k -XX:+UseSerialGC -XX:TieredStopAtLevel=1` (D22) and `-XX:+ExitOnOutOfMemoryError`. Do not override on the free instance. |
   | `TRUSTED_PROXY_HOPS`              | `1` (default) while the backend is called directly; `2` once Vercel forwards to it. See section 6.2 |
   | `API_RATE_LIMIT_PER_USER`         | Optional, default `120` requests/minute per signed-in user (D24) |
   | `API_RATE_LIMIT_PER_IP`           | Optional, default `60` requests/minute per anonymous IP (D24) |
   | `MAX_CONCURRENT_REQUESTS`         | Optional, default `10` requests processed at once (D24) |
   | `GEMINI_API_KEY`                  | Optional. Google AI Studio API key for Pulse Buddy (D35). Without it the app starts and the buddy answers with template fallbacks. Sent only in the `x-goog-api-key` header, never logged |
   | `GEMINI_MODEL`                    | Optional, default `gemini-2.5-flash-lite` |
   | `AI_GLOBAL_DAILY_CAP`             | Optional, default `200` successful AI calls per day for the whole platform (keep below the free-tier daily quota); then template fallbacks |
   | `AI_MEMBER_DAILY_LIMIT`           | Optional, default `20` messages per member per day; a plan's lower `ai_daily_limit_per_member` wins |
   | `AI_STAFF_DAILY_LIMIT`            | Optional, default `30` Staff Pulsy AI answers per staff user (Platform Admin, owner, Branch Admin) per day (D38); quick questions and the dashboard brief never count |
   | `AI_STAFF_DAILY_CAP`              | Optional, default `60` Staff Pulsy AI answers per day for all staff together; staff answers also count toward `AI_GLOBAL_DAILY_CAP`, so keep this well below it to leave room for members |
   | `CLOUDINARY_CLOUD_NAME`           | Optional (M6.3, D40). Cloudinary cloud name for gym logos. Without the three Cloudinary values the app starts and logo uploads answer `STORAGE_UNAVAILABLE` |
   | `CLOUDINARY_API_KEY`              | Optional. Cloudinary API key (Console, Settings > API Keys) |
   | `CLOUDINARY_API_SECRET`           | Optional. Cloudinary API secret; only signs upload and delete requests, never sent or logged |
   | `VAPID_PUBLIC_KEY`                | Optional (D85). Web Push public key (base64url, from `npx web-push generate-vapid-keys`). Web Push is off unless both VAPID keys are set |
   | `VAPID_PRIVATE_KEY`               | Optional. Web Push private key (base64url); signs the VAPID token, never sent or logged |
   | `VAPID_SUBJECT`                   | Optional. `mailto:` or `https:` contact for push services (default `mailto:support@syno.app`) |
   | `FCM_SERVICE_ACCOUNT_JSON`        | Optional (D85). Base64 of the Firebase service-account JSON (Project settings > Service accounts > Generate new private key). Android push is off while unset; never logged |
   | `FCM_PROJECT_ID`                  | Optional. Firebase project id (`syno-4d1c4`); defaults to the service account project_id |
   | `MEMBER_REPORTS_AI_PER_RUN`       | Optional (D97). AI-written member reports per daily job run, within `AI_GLOBAL_DAILY_CAP` (default 30); the rest get the rules text or wait a run |
   | `MEMBER_REPORTS_EMAILS_PER_RUN`   | Optional (D97). Member report emails per daily job run (default 100), within the mail provider's free quota |
   | `PULSEPORT_WEBSITE_URL`           | Optional (W3, D44). Where PulsePort's own ads in gym pages, emails and welcome kits point (with `?ref=GYMCODE`). Default `PUBLIC_BASE_URL` |
   | `PULSEPORT_SUPPORT_EMAIL`         | Optional. Support email printed in the gym owner's onboarding kit |
   | `PULSEPORT_SUPPORT_PHONE`         | Optional. Support phone / WhatsApp printed in the onboarding kit, e.g. `+91 98765 00000` |

   The prod profile fails fast at startup, with a clear message in the Render log, when a required
   secret is missing, when `MAIL_PROVIDER` is not `BREVO`, or when `BREVO_API_KEY` or `MAIL_FROM` is
   empty.

4. **Create Web Service.** The first deploy builds the image (about 3–5 minutes), Flyway creates the
   schema, and the Platform Admin account is created from the two `PLATFORM_ADMIN_*` variables.
5. Free instances sleep after about 15 minutes without traffic; the first request afterwards takes
   up to a minute. The smoke test waits for this.

### Cold starts and builds on the free tier

- **Keep-alive.** `.github/workflows/keep-alive.yml` pings `/api/v1/health` every 5 minutes (the
  endpoint never touches the database). By default it pings the Render staging backend; the
  repository variable `KEEPALIVE_URLS` (space-separated URLs) replaces that default. Ping one service
  per Render workspace: an always-awake service uses about 744 of the 750 free hours a month.
- **Neon is not kept awake.** It suspends after about 5 minutes idle and wakes in about a second on
  the next query; Hikari waits up to 5 seconds for a connection (D24), which covers the wake-up.
  Keeping it awake would use up the free compute hours.
- **Startup time.** Startup on 0.1 CPU is CPU bound and must open the port before Render's port scan
  gives up. The image ships a Class Data Sharing archive (`app.jsa`) made by a training run at build
  time, and the prod profile skips the Hibernate schema check (the CI smoke test runs the image with
  `ddl-auto=validate` instead). Measured locally at 0.1 CPU: 416 s → 262 s until the port opens.
- **Build mirror.** Maven Central rate-limits Render's shared build IPs (HTTP 429), so the Docker
  build resolves dependencies from Google's public mirror of Maven Central
  (`backend/maven-settings-docker.xml`). Local and CI builds still use Maven Central.
- **Table cleanup.** The daily job's last step deletes refresh tokens, password-reset OTPs and
  set-password links that expired more than 7 days ago.

### Daily job (optional on staging)

Scheduled work runs only when something calls the internal endpoint; there are no in-app timers:

```bash
curl -X POST https://pulseport-api-staging.onrender.com/api/v1/internal/jobs/daily \
     -H "X-Cron-Key: <CRON_SECRET>"
```

The job is idempotent: running it twice on the same day changes nothing. A scheduler for staging
(e.g. a GitHub Actions cron workflow) is not part of Phase 1.

---

## 5. Smoke test

Run after every deploy. Both scripts check the health endpoint (waiting for a sleeping instance),
log in as the Platform Admin, open the platform dashboard and confirm the API docs are not public.
Passwords are read from environment variables or a hidden prompt, never from the command line.

```powershell
# Windows PowerShell. First run on a new database: -ChangePassword replaces the initial password.

.\scripts\smoke-test.ps1 -BaseUrl https://pulseport-api-staging.onrender.com -Email <admin email> -ChangePassword

# Later runs

.\scripts\smoke-test.ps1 -BaseUrl https://pulseport-api-staging.onrender.com -Email <admin email>
```

```bash
# Linux / macOS / Git Bash

scripts/smoke-test.sh https://pulseport-api-staging.onrender.com <admin email> --change-password
scripts/smoke-test.sh https://pulseport-api-staging.onrender.com <admin email>
```

Optional environment variables: `PULSEPORT_SMOKE_PASSWORD`, `PULSEPORT_SMOKE_NEW_PASSWORD`. Exit
code 0 means every check passed. On a failure the script prints the HTTP status, `errorCode` and
`requestId`; search the Render log for the `requestId`.

CI runs the same bash script on every push against the Docker image started with the prod profile.

---

## 6. Rate limits, overload protection and capacity

### 6.1 What protects the backend (D7, D24)

| Protection | Limit | Answer when exceeded |
|------------|-------|----------------------|
| Login | 5 per 15 min per account; 30 per 15 min per IP | 429 `RATE_LIMITED` + `Retry-After` |
| Password-reset code | 3 per hour per email | 429 `RATE_LIMITED` |
| Gym registration | 5 per hour per IP | 429 `RATE_LIMITED` |
| Any API call (except `/health`) | 120/min per signed-in user, 60/min per anonymous IP | 429 `RATE_LIMITED` + `Retry-After` |
| Requests processed at once | 10; a request waits at most 2 s for a slot | 429 "server is busy" + `Retry-After: 5` |
| Database connection wait | 5 s | 429 "server is busy" + `Retry-After: 5` |
| Query / transaction time | 10 s / 30 s | 429 "server is busy" |
| Request body | 1 MB | 400 `VALIDATION_ERROR` |

Overload therefore produces fast "try again in a few seconds" answers instead of crashes or
timeouts, and the health ping is never limited, so Render keeps the instance up.

### 6.2 Check the client IP once (`TRUSTED_PROXY_HOPS`)

Per-IP limits are only correct if `TRUSTED_PROXY_HOPS` matches the number of proxies that append to
`X-Forwarded-For`. Render's proxy appends to the header rather than replacing it, so the left-most
entry is whatever the client sent and is never used. Check it once on staging:

1. Render → Environment: add `LOGGING_LEVEL_COM_PULSEPORT_SECURITY_CLIENTIPRESOLVER=DEBUG`, save.
2. From your computer (find your public IP at https://ifconfig.me):

   ```bash
   curl -s -H "X-Forwarded-For: 6.6.6.6" https://<service>.onrender.com/api/v1/public/subscription-plans > /dev/null
   ```

3. In the Render log, find `client IP taken from entry ... = <ip>`. It must be **your public IP**,
   not `6.6.6.6` and not a Render-internal address (10.x, 172.16–31.x, 192.168.x).
   - Shows `6.6.6.6`: the proxy does not behave as expected; per-IP limits can be bypassed, so
     report it before relying on them.
   - Shows an internal or other non-public-to-you address: raise `TRUSTED_PROXY_HOPS` by 1 and repeat.
4. Remove the logging variable.

Repeat this check when Vercel is put in front of the backend (expected value then: 2).

### 6.3 Measured capacity (D25)

Measured locally with `scripts/load-test.js`: the prod image limited to 512 MB, a local Postgres,
30 gyms, and a mix of dashboard, gym list, `/auth/me` and public plan requests, each simulated
user making one request every 1–3 seconds. Rate limits were raised for the test so only the
server's real capacity was measured.

| CPU | Peak simultaneous users | Served requests/s | p95 latency (served) | "Busy" answers | Server errors |
|-----|-------------------------|-------------------|----------------------|----------------|---------------|
| 0.1 (Render free) | 100 | about 1.5 | about 19 s | most requests | 0 |
| 0.5 | 200 | about 35 | 1.5 s | 0 | 0 |
| 0.5 | 500 | about 45 | 5.6 s | 0 | 0 |

- **Render free (0.1 CPU) is the limit, not the code.** A single dashboard request alone takes
  about 1 s at 0.1 CPU, so it suits a pilot with a few people using the app at the same moment.
  Under more load it stays up and answers "busy, retry", but users will notice waits.
- Startup is CPU-bound too: about 5 minutes at a strict 0.1 CPU locally, about 13 seconds without
  a CPU limit. Render's free instance started within its deploy window in practice.
- Memory stayed at about 300 MB of 512 MB in every run.
- **Scaling path:** first a larger single instance (more CPU gives the biggest gain), then
  several instances behind Render's built-in load balancer, which first needs the shared store
  described in D25.

### 6.4 Running the load test

Run it only against staging, never production. k6 runs from Docker, so nothing needs installing:

```bash
# 1. On staging, temporarily raise API_RATE_LIMIT_PER_USER and API_RATE_LIMIT_PER_IP (e.g. 100000);
#    every simulated user shares one admin token and one IP.
# 2. Run (Git Bash / Linux / macOS):
docker run --rm -i -e BASE_URL=https://<service>.onrender.com -e ADMIN_EMAIL=<admin email>   -e ADMIN_PASSWORD=<admin password> -e MAX_VUS=50 grafana/k6 run - < scripts/load-test.js
# 3. Restore the two rate-limit variables.
```

The test fails if more than 1% of requests end in a server error or no response, or if p95
latency of served requests exceeds 2 s. `rejected_busy` counts safe "try again" answers.

`-e MIX=owner` switches to gym owner screens (dashboard, members, renewals, inactive members) and
takes a gym owner's email and password instead. With the large data set of `scripts/perf-seed.sql`
it measures the database side; the M6.4 results are in HARDENING.md.

---

## 7. Vercel (frontend)

1. Vercel → **Add New** → **Project** → import `PRINCE200016/Pulseport`.
2. Settings:

   | Setting          | Value |
   |------------------|-------|
   | Root directory   | `frontend` |
   | Framework preset | Vite |
   | Build command    | `npm run build` |
   | Output directory | `dist` |
   | Node.js version  | 22.x |

3. **Environment variables** (all optional, build time):

   | Variable             | Value |
   |----------------------|-------|
   | `VITE_CONTACT_EMAIL` | Address shown on the landing page (contact section and the pricing fallback). Without it the page shows no email link |
   | `VITE_PRIVACY_URL`   | Privacy policy URL linked from the member join consent. Without it the link is hidden |

4. The frontend always calls the relative path `/api/v1`. `frontend/vercel.json` rewrites `/api/*`
   to the Render staging service, so the browser sees one origin: the refresh-token cookie is
   first-party and CORS is not involved. Point the rewrite at another service only by editing
   `vercel.json` (Vercel rewrites cannot read environment variables).
5. On Render, set `FRONTEND_ORIGIN` and `PUBLIC_BASE_URL` to the Vercel URL (QR codes and emailed
   links use `PUBLIC_BASE_URL`), and `TRUSTED_PROXY_HOPS=2`; then repeat the check in section 6.2.
6. `vercel.json` also sets security headers (no framing, no MIME sniffing, strict referrer, no
   camera/microphone/location) and caching: hashed files under `/assets` are cached for a year,
   while `index.html` and the service worker are always revalidated so a new deploy reaches
   installed PWAs on their next visit.

`.github/workflows/deploy.yml` triggers on a branch named `main`; the repository uses `master`, so
it does not run. Staging deploys through Render's and Vercel's auto-deploy instead.

---

## 8. Generating secrets

```bash
# Linux / macOS / Git Bash: JWT_SECRET, OTP_SECRET (Base64) and CRON_SECRET (hex)

openssl rand -base64 48
openssl rand -hex 32
```

```powershell
# Windows PowerShell: Base64 (JWT_SECRET, OTP_SECRET; also fine for CRON_SECRET)

[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
```

Use different values for staging and production. Store them only in Render's environment variables
and a password manager.

## 9. Database backups (D42)

`.github/workflows/backup.yml` dumps the database (the `public` schema, which holds every PulsePort table) every Sunday at 02:00 India time (and on demand from
the Actions tab), restores the dump into a throwaway PostgreSQL (same major version as Neon, 18) in the same run and checks it (tables,
gyms, users, latest migration), encrypts it with AES-256 and keeps it as a private artifact for 90 days.

### 9.1 Set it up once

1. In Neon, create a read-only role for backups (SQL Editor):
   ```sql
   CREATE ROLE backup_reader WITH LOGIN PASSWORD '<long random password>';
   GRANT CONNECT ON DATABASE neondb TO backup_reader;
   GRANT USAGE ON SCHEMA public TO backup_reader;
   GRANT SELECT ON ALL TABLES IN SCHEMA public TO backup_reader;
   GRANT SELECT ON ALL SEQUENCES IN SCHEMA public TO backup_reader;
   ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO backup_reader;
   ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON SEQUENCES TO backup_reader;
   ```
2. GitHub > Settings > Secrets and variables > Actions > New repository secret:
   - `NEON_BACKUP_DATABASE_URL`: `postgresql://backup_reader:<password>@<direct-host>/neondb?sslmode=require`
     (the **direct** endpoint, without `-pooler`)
   - `BACKUP_PASSPHRASE`: a long random value (section 8). Keep a copy in your password manager: without it
     no backup can be restored.
3. Actions > Backup > Run workflow, and check that the run lists `tables=`, `gyms=`, `users=` and
   `latest_migration=`. Until both secrets exist the job ends with a notice and does nothing.

### 9.2 Restore

1. Actions > Backup > the run to restore > Artifacts: download `pulseport-db-<date>` and unzip it.
2. Decrypt (asks for `BACKUP_PASSPHRASE`):
   ```bash
   gpg --output pulseport.dump --decrypt pulseport-<date>.dump.gpg
   ```
3. Restore into an **empty** database (a new Neon branch or database, never over the live one), with
   PostgreSQL 18 client tools (the same major version as Neon or newer):
   ```bash
   pg_restore --clean --if-exists --no-owner --no-privileges --exit-on-error -d "<empty database URL>" pulseport.dump
   ```
4. Point `DATABASE_URL` and `FLYWAY_URL` on Render at the restored database only after checking it. Flyway
   sees the restored `flyway_schema_history` and applies only migrations newer than the backup.

Neon's own point-in-time restore (7 days on the free plan) is faster for recent mistakes; these weekly
dumps cover longer windows and the case where the Neon project itself is lost.
