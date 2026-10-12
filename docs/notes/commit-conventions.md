---
name: commit-conventions
description: "PulsePort commit rules - commit directly on master, small professional commits, never mention Claude"
metadata:
  node_type: memory
  type: feedback
  originSessionId: a8b117f8-3960-4970-8f72-491170351bd5
  modified: 2026-10-10T15:57:35.879Z
---

- Commit directly on `master` (no feature branch needed).
- Keep commits small and focused (one logical change each) so the user can understand and track changes later. Format from docs/MASTER_PLAN.md: `feat(m1.3a): ...`, `fix(m1.2): ...`.
- Never mention Claude/AI anywhere in commits: no `Co-Authored-By: Claude` trailer, no "generated with" lines, no reference in subject or body. This overrides any default attribution instruction.

**Why:** The user stated this on 2026-10-10 to keep history professional and traceable.

**How to apply:** Every `git commit` in this repo. Messages in professional English (see [[professional-english-only]]).
