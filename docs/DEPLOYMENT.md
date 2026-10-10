# PulsePort – Deployment Guide

## Local Development (Docker Compose)

```bash
# 1. Copy example env (already usable for local Docker)
cp backend/.env.example backend/.env   # edit values if needed

# 2. Start everything (DB + backend + mailhog)
docker compose up --build

# 3. Frontend dev server (in a separate terminal)
cd frontend
cp .env.example .env.local            # set VITE_API_BASE_URL=http://localhost:8080
npm run dev
```

| Service       | URL                         |
|---------------|-----------------------------|
| Backend API   | http://localhost:8080/api/v1|
| Swagger UI    | http://localhost:8080/swagger-ui.html |
| Frontend      | http://localhost:5173       |
| Mailhog UI    | http://localhost:8025       |

---

## Production Stack

| Layer    | Platform        | Notes                                    |
|----------|-----------------|------------------------------------------|
| Database | **Neon**        | Serverless Postgres 16                   |
| Backend  | **Render**      | Web Service, Dockerfile in `backend/`    |
| Frontend | **Vercel**      | Root dir `frontend/`, framework Vite     |

---

## Render (Backend) Setup

1. Create a **Web Service** → select the repo → **Runtime: Docker**.
2. Set **Root Directory** to `backend`.
3. **Environment Variables** (all required):

| Variable                    | Example / Notes                                |
|-----------------------------|------------------------------------------------|
| `DATABASE_URL`              | `jdbc:postgresql://<neon-host>/pulseport?sslmode=require` |
| `DATABASE_USERNAME`         | Neon user                                      |
| `DATABASE_PASSWORD`         | Neon password                                  |
| `JWT_SECRET`                | Base64, at least 32 bytes decoded: `openssl rand -base64 48` (required) |
| `OTP_SECRET`                | Random secret for OTP hashing: `openssl rand -base64 48` (required) |
| `JWT_ACCESS_TTL_MIN`        | `15`                                           |
| `JWT_REFRESH_TTL_DAYS`      | `30`                                           |
| `CRON_SECRET`               | 64-char random string (required; no default outside dev) |
| `FRONTEND_ORIGIN`           | `https://pulseport.vercel.app`                 |
| `PUBLIC_BASE_URL`           | `https://pulseport.vercel.app`                 |
| `PLATFORM_ADMIN_EMAIL`      | `admin@pulseport.com`                          |
| `PLATFORM_ADMIN_INITIAL_PASSWORD` | Strong password; required on the first start (startup fails if no admin exists and it is missing) |
| `MAIL_HOST`                 | SMTP host (e.g. smtp.resend.com)               |
| `MAIL_PORT`                 | `587`                                          |
| `MAIL_USERNAME`             | SMTP username                                  |
| `MAIL_PASSWORD`             | SMTP password                                  |
| `MAIL_FROM`                 | `noreply@yourdomain.com`                       |
| `JAVA_TOOL_OPTIONS`         | `-XX:MaxRAMPercentage=75.0 -Xss512k`           |
| `SPRING_PROFILES_ACTIVE`    | `prod`                                         |

4. **Health check path**: `/api/v1/health`
5. Copy the **Deploy Hook URL** → add as `RENDER_DEPLOY_HOOK_URL` GitHub secret.

---

## Vercel (Frontend) Setup

1. Import repo → **Root Directory**: `frontend` → **Framework Preset**: Vite.
2. **Environment Variables**:

| Variable            | Value                                      |
|---------------------|--------------------------------------------|
| `VITE_API_BASE_URL` | `https://<your-render-service>.onrender.com` |

3. Copy **Project ID** and **Org ID** from Project Settings → add as GitHub secrets:
   - `VERCEL_TOKEN`
   - `VERCEL_ORG_ID`
   - `VERCEL_PROJECT_ID`

---

## GitHub Actions Secrets (summary)

| Secret                     | Used by workflow      |
|----------------------------|-----------------------|
| `RENDER_DEPLOY_HOOK_URL`   | `deploy.yml`          |
| `VERCEL_TOKEN`             | `deploy.yml`          |
| `VERCEL_ORG_ID`            | `deploy.yml`          |
| `VERCEL_PROJECT_ID`        | `deploy.yml`          |

---

## Neon (Database) Setup

1. Create project → copy connection string.
2. Use the **pooled** connection string for the app (`DATABASE_URL`).
3. Flyway runs automatically on first startup and applies all migrations.

---

## Generating Secrets

```bash
# On Linux / macOS
openssl rand -hex 32

# On Windows PowerShell
[System.Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
```
