---
name: handoff
description: >-
  Compact the current conversation into a structured handoff document in the
  OS temporary directory so a fresh agent session can resume work cleanly.
argument-hint: "What will the next session be used for?"
disable-model-invocation: true
---

# Handoff

Write a concise handoff document summarizing the current conversation so a fresh
agent can continue without re-discovering context.

## Output Location

- Save outside the workspace in the OS temporary directory using a deterministic
  filename: `$TMPDIR/handoff-<project>-<YYYYMMDD-HHMM>.md` (fallback `/tmp/...`
  on macOS/Linux; `%TEMP%\...` on Windows).
- Return the clickable file path (`file://...`) in chat so the user can pass it
  directly to the next session.

## Required Sections

1. **Header & Freshness Disclaimer**: Current date/time, source conversation
   link (`[Previous session](conversation://<conversation-id>)` when known), and
   a notice that every claim was true at writing time — verify live state (git
   branch, status, PRs, issues, running processes) before acting.
2. **Focus & Current State**: What the next session should accomplish (if the
   user passed arguments, tailor the entire handoff around them), what is done,
   and what remains pending.
3. **References (No Duplication)**: Do not copy content already captured in
   specs, plans, ADRs, issues, commits, diffs, or session artifacts. Link them
   by absolute path or URL instead.
4. **Key Decisions, Verification & Risks**: Important trade-offs made, what was
   tested vs. not yet verified, and known blockers or edge cases.
5. **Next Concrete Step**: The exact first action the incoming agent should take.
6. **Suggested Skills**: List relevant workspace or built-in skill names with
   their `SKILL.md` paths so the next agent can load them via `read_file`.

## Security

- Redact all secrets, API keys, tokens, passwords, and PII before writing.
