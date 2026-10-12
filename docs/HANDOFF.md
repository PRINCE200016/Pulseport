# Handoff: where the project stopped (2026-10-12)

Read this together with `CLAUDE.md`, `docs/MASTER_PLAN.md`, `docs/PROGRESS.md`,
`docs/BACKUP_RESTORE.md` and `docs/notes/`.

## Status at the time of the backup
- Phase 0 to Phase 4 (backend MVP): DONE.
- Frontend F1 to F4: DONE. F5 (E2E, accessibility, staging build): IN_PROGRESS.
  The last local Playwright run had 1 failing test.
- Phase 5 backend M5.1 to M5.5: DONE and merged into master (581 backend tests at M5.2/M5.3).
- F6 (Phase 5 frontend), M6.1 to M6.4 and F7: TODO in PROGRESS.md, but partly built
  on the unmerged branches below.
- Production: `origin/master` at `801a022`. Local master was 3 commits ahead
  (`3464342`, `eacf99b`, `c7647cc`); they are on `backup/2026-10-12` only.

## Unmerged work (pushed as backup branches)
| Branch | Content | Merge notes |
|---|---|---|
| `backup/agent/afb724ab` | F6: OpenAPI export and types, member streaks/badges/weekly summary/announcements/visits, staff inactive members/announcements/attendance, owner transfers | Frontend for M5.1, M5.4, M5.5. Branched before M5.2/M5.3 merged. |
| `backup/agent/a53d9c33` | F6: member API hooks, Pulse Buddy chat with log proposals, usage meter, consent, reactions, streak trace, badges, recap | Overlaps afb724ab on member screens; reconcile. |
| `backup/agent/a1da7278` | F6 WIP (uncommitted at backup time): Platform Buddy templates, staff announcements, attendance, inactive members, transfer | Unreviewed and untested; overlaps afb724ab. |
| `backup/agent/a50885dd` | Alternative M5.2/M5.3 backend plus F6 Buddy screens (in progress) | Its migrations `V11__buddy_templates.sql` / `V12__buddy_ai.sql` CONFLICT with master's `V11__pulse_buddy_ai.sql` / `V12__buddy_templates.sql`. Do not merge its backend; take only frontend pieces if still useful. |
| `backup/agent/aa9c0424` | M6.1: owner reports as streamed XLSX/PDF, Reports screen, OpenAPI and types | Branched before V11/V12; rebase on master. |
| `backup/agent/ab66de2d` | User add-ons: staff add member manually, Platform Admin adds a gym (owner sets password by email), Platform Settings test email, plus screens | Branched before V11/V12; rebase on master. |

Diffs against master look large mostly because these branches are behind master.
Compare with `git log master..<branch>` and `git diff master...<branch>` (three dots).

## Working flow (from MASTER_PLAN section 0 and the user's approvals)
1. Session start: read CLAUDE.md, MASTER_PLAN.md, PROGRESS.md; check Java 21 and Docker;
   run the backend suite (`.\mvnw.cmd test`) for a green baseline.
2. Per milestone: plan (files, migrations, endpoints, tests), implement in small commits
   (`feat(m6.1): ...`), self-review against the Definition of Done, run all tests,
   update PROGRESS.md, report with the template in MASTER_PLAN 0.6.
3. Before pushing: run the backend suite with the env vars from `.github/workflows/ci.yml`;
   never push env files; commits never mention Claude or AI.
4. The user approved M5.1 to M6.4 (with F6/F7 and the add-ons) to run back to back with
   parallel agents and no stops between milestones. Still report after each milestone.
5. Ask the user before: force-pushing, rewriting master history, and the open decisions
   (subscription pricing per gym or per branch before M6.1 revenue; image storage for M6.3).

## Next steps after restore
1. Restore the notes into memory, check tools, run tests.
2. Decide the Co-Authored-By trailers on the 3 local master commits, then push master.
3. Merge the unmerged branches in this order: ab66de2d (add-ons), afb724ab, a53d9c33,
   a1da7278 (F6), aa9c0424 (M6.1). Rebase each on master, resolve overlaps, run all tests.
4. Fix the failing Playwright test and finish F5.
5. Continue with M6.2, M6.3, F7, M6.4 (M6.4 seed: 10 gyms x 3000 members x 90 days).
