# Backup and Restore (snapshot of 2026-10-12)

This branch (`backup/2026-10-12`) is a full snapshot of local work taken before a system reset.
It is separate from `master` (production). Nothing here is deployed: CI runs only on `master`,
and the deploy workflow runs only on `main`.

## What this branch contains
- Everything on local `master`, including 3 commits that were not yet pushed to `origin/master`:
  - `3464342` docs: API reference for M5.2 and M5.3, Phase 5 gaps resolved
  - `eacf99b` Merge Design.md API reference for M5.2 and M5.3
  - `c7647cc` fix(m5.2): limit-reached reply from templates; template update keeps its condition
- The pending edit to `docs/MASTER_PLAN.md` (M6.4 seed data: 3000 members per gym).
- This file.

## Unmerged work branches (also pushed)
Each local agent branch is pushed as `backup/agent/<name>`. None of them is merged into `master`.

| Branch | Last commit |
|---|---|
| `backup/agent/a50885dd` | feat(f6): Pulse Buddy chat, Pulsy greeting, Platform Admin Buddy templates and AI usage (in progress) |
| `backup/agent/a53d9c33` | feat(f6): streak trace, Buddy card, badges, weekly recap, announcements and attendance |
| `backup/agent/aa9c0424` | feat(m6.1): owner Reports screen, OpenAPI file and API types |
| `backup/agent/ab66de2d` | feat(add-ons): Add member, Add gym and Send test email screens |
| `backup/agent/afb724ab` | feat(f6): owner branch transfer dialog and transfer history |
| `backup/agent/a1da7278` | wip(f6): Buddy templates, announcements, attendance, inactive members, transfer screens (uncommitted work, unreviewed) |

Branches whose commits are already contained in `master` were not pushed.

## Restore steps
```bash
git clone https://github.com/PRINCE200016/Pulseport.git
cd Pulseport
git fetch --all
git switch -c master origin/master          # production line
git switch backup/2026-10-12                # latest local state
# To bring the unpushed master commits into master after review:
#   git switch master && git merge --ff-only backup/2026-10-12
```

Then recreate the local environment files (never committed):
- `backend/.env` from `backend/.env.example`
- `frontend/.env` from `frontend/.env.example`

Secrets (database URL, JWT keys, CRON_SECRET, Gemini and email keys) must be copied again from
Render, Vercel, Neon and GitHub Actions secrets. See `docs/DEPLOYMENT.md`.

Build and test:
```bash
cd backend && mvn verify          # needs Docker for Testcontainers
cd frontend && npm ci && npm test
```

## Project documentation
- `CLAUDE.md`: project rules and conventions
- `docs/PulsePort_Spec_v1.0.pdf`: full specification
- `docs/MASTER_PLAN.md`: milestones
- `docs/PROGRESS.md`: what has been done
- `docs/Design.md`: frontend design and API reference
- `docs/DEPLOYMENT.md`: deployment and environment variables
- `docs/openapi.json`: API contract

## Working notes
`docs/notes/` holds the working decisions and approvals recorded during development
(commit and push rules, CI reproduction, frontend approvals, Phase 5-6 AI decisions).
`docs/notes/MEMORY.md` is the index. After a fresh clone, copy these files back to the
local assistant memory folder so the same rules apply.
