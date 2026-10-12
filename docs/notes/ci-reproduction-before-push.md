---
name: ci-reproduction-before-push
description: "Before every push, run the backend suite with CI's env vars (DATABASE_URL etc. set), not only a plain local run"
metadata:
  node_type: memory
  type: project
  originSessionId: a8b117f8-3960-4970-8f72-491170351bd5
  modified: 2026-10-11T08:54:36.710Z
---

CI (.github/workflows/ci.yml) exports DATABASE_URL, JWT_SECRET, CRON_SECRET, PLATFORM_ADMIN_INITIAL_PASSWORD and the other CI env vars, while a plain local `mvnw clean test` has none of them. Tests that read config can pass locally and fail in CI (2026-10-11: FlywayConnectionConfigTest broke CI because the DATABASE_URL env var overrode SpringApplicationBuilder default properties).

**Why:** a red CI blocked the user's Render deploy; the user sees GitHub failure emails.

**How to apply:** before pushing, run `./mvnw clean verify -B` in bash with the env block from ci.yml exported. In tests, pass config as command-line args (`--KEY=value`), which outrank env vars, never as default properties. Check the Actions result through the GitHub API with the stored git credential (gh CLI is not installed); never print the token. Related: [[push-after-milestone]].
