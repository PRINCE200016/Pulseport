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
   | `FRONTEND_ORIGIN`                 | Frontend URL for CORS, e.g. `https://pulseport-staging.vercel.app` (use `http://localhost:5173` until the frontend is deployed) |
   | `PUBLIC_BASE_URL`                 | Public frontend URL used in QR codes and links (same as above) |
   | `MAIL_PROVIDER`                   | `BREVO` (the prod profile refuses anything else) |
   | `BREVO_API_KEY`                   | Key from section 3.3 |
   | `MAIL_FROM`                       | Verified sender address from section 3.2 |
   | `MAIL_FROM_NAME`                  | `PulsePort` (optional) |
   | `JWT_ACCESS_TTL_MIN`              | `15` (optional) |
   | `JWT_REFRESH_TTL_DAYS`            | `30` (optional) |
   | `JAVA_TOOL_OPTIONS`               | Optional; the image already sets `-XX:MaxRAMPercentage=75.0 -Xss512k -XX:+UseSerialGC -XX:TieredStopAtLevel=1` (D22). Do not override on the free instance. |

   The prod profile fails fast at startup, with a clear message in the Render log, when a required
   secret is missing, when `MAIL_PROVIDER` is not `BREVO`, or when `BREVO_API_KEY` or `MAIL_FROM` is
   empty.

4. **Create Web Service.** The first deploy builds the image (about 3–5 minutes), Flyway creates the
   schema, and the Platform Admin account is created from the two `PLATFORM_ADMIN_*` variables.
5. Free instances sleep after about 15 minutes without traffic; the first request afterwards takes
   up to a minute. The smoke test waits for this.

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

## 6. Vercel (frontend, later milestones)

Not deployed in Phase 1. When the frontend milestones start:

1. Import the repository → Root directory `frontend` → Framework preset Vite.
2. The frontend calls the relative path `/api/v1`; `frontend/vercel.json` rewrites `/api/*` to the
   Render service. Set its destination to the staging service URL before deploying.
3. Set the backend's `FRONTEND_ORIGIN` and `PUBLIC_BASE_URL` to the Vercel URL.

`.github/workflows/deploy.yml` triggers on a branch named `main`; the repository uses `master`, so
it does not run. Staging deploys through Render's auto-deploy instead.

---

## 7. Generating secrets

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
