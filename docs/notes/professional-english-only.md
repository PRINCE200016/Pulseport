---
name: professional-english-only
description: "PulsePort code, comments, commits and docs in professional English only; the product UI itself is bilingual (English + Hindi)"
metadata:
  node_type: memory
  type: feedback
  originSessionId: a8b117f8-3960-4970-8f72-491170351bd5
  modified: 2026-10-10T17:58:45.913Z
---

Everything engineering-facing in PulsePort must be professional English, not a single Hindi or Hinglish word: code, identifiers, comments, test names, commit messages, docs (PROGRESS.md, reports), log and error messages, placeholder/sample text.

The PRODUCT is bilingual (corrected by the user on 2026-10-10): the UI is English + Hindi (frontend/src/i18n/hi.json), gym and branch names may be in Devanagari, posters carry Hindi call-to-action lines (master plan D20), and Pulse Buddy supports Hinglish/Hindi/English (M5.2). Hindi in those user-facing strings is expected, not a violation.

**Why:** User rule on 2026-10-10; later clarified that "PulsePort is NOT English-only" for the product.

**How to apply:** Write engineering artefacts in English even when the user chats in Hinglish. Put Hindi only in user-facing content (i18n files, poster/notification text, test data that exercises Devanagari). PDFs must use the embedded Noto fonts via `PdfFonts` (D20).
