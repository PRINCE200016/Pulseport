---
name: pulse-buddy-ai-decisions
description: "Phase 5 approved 2026-10-12; AI = Gemini free tier, buddy named Pulsy; security choices the user accepted (read-only, no tools, owner copilot deferred)"
metadata:
  node_type: memory
  type: project
  originSessionId: a8b117f8-3960-4970-8f72-491170351bd5
  modified: 2026-10-11T18:56:58.016Z
---

2026-10-12: the user approved M5.1–M5.5, then **all milestones M5.1–M6.4** (including the F6/F7 frontends and the user's add-ons: staff manually add members, Platform Admin manually adds gyms), to be built ASAP by multiple parallel agents with testing, no stops between milestones. AI provider for M5.3: **Google Gemini, free-tier API key** (set by the user as an env var on Render; never committed; tests always mock the client). The AI buddy is named **"Pulsy"** and greets each member on their first interaction of the day (template-based, no AI quota).

The user pasted suggestions and said to use them only where they don't breach security. Accepted design:
- Identity and gym always from the JWT/tenant context, never from the message or the model.
- Read-only buddy: no model tool calling; the backend builds a minimal anonymised context (no name/phone/email). LOG_PROPOSAL is only a proposal the member confirms; it is validated by the normal log endpoints.
- Plan gating (ai_buddy_enabled), separate AI consent (D17) whose text says Google processes the chats (free-tier prompts may be used by Google).
- Configurable limits: member 20 msgs/day, 1000 chars, ~300 output tokens, last 6 turns, 10 s timeout, plus a global daily cap to protect the free quota; API key sent in a header, never in the URL or logs.
- Fallback template on 429/5xx/timeout; never invented data. Guardrails: no medical/diet extremes, stay in scope, no money actions, says it is an AI, never reveals prompts or other members.
- Deferred: Owner Copilot (would send business/member data to the free tier) and thumbs up/down feedback (not in the plan).

**Why:** free-tier data use and prompt injection are the main risks; the plan (MASTER_PLAN M5.3) asks for anonymised context and guardrails.

**How to apply:** keep M5.3/F6 work inside these rules; revisit Owner Copilot only with aggregates or a paid tier and the user's go-ahead. Related: [[continuous-run-to-gate-f0]].
