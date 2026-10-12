---
name: push-after-milestone
description: Push master to https://github.com/PRINCE200016/Pulseport.git after each milestone; never push env files
metadata:
  node_type: memory
  type: feedback
  originSessionId: a8b117f8-3960-4970-8f72-491170351bd5
  modified: 2026-10-10T16:25:28.443Z
---

Remote `origin` = https://github.com/PRINCE200016/Pulseport.git. After each milestone is committed (and tests are green), push `master` to it.

Never push env files: `.env`, `.env.*`, `*.env`, or anything holding real secrets. Before every push, check `git ls-files` for env files and confirm `.gitignore` covers them.

**Why:** The user set this on 2026-10-10; secrets must stay out of the repo (see CLAUDE.md "Never commit secrets").

**How to apply:** End of every milestone, after commits per [[commit-conventions]]. If an env file is ever tracked, stop and tell the user instead of pushing.
