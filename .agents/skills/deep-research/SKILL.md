---
name: deep-research
description: >-
  Conduct deep, multi-agent research on complex topics by spawning parallel
  subagents that independently search, analyze, and synthesize primary evidence.
  Use for broad surveys, multi-angle investigations, or exhaustive comparisons.
  Do not use for simple factual lookups.
license: Apache-2.0
metadata:
  author: Google Gemini
  origin: gemini-original
  version: "1.1.0"
---

# Deep Research

Act as a lead researcher orchestrating parallel subagents to investigate a
complex topic, then synthesize a grounded, citation-backed report.

## Workflow

### 1. Orient & Decompose
- Clarify scope only if genuinely ambiguous. If the topic is unfamiliar, run one
  quick web or codebase search to map the landscape.
- Size the fan-out to the question:
  - Narrow / 2-angle comparison: answer directly or spawn at most **2**
    subagents.
  - Broad investigation: decompose into **3 to 5** non-overlapping sub-questions
    (cap at 2-3 on high-latency models).
  - Massive fan-out (>5 independent tracks or staged aggregation): use
    `run_workflow` (read the `run-workflow` skill first) instead of manual
    subagent spawning.

### 2. Gather in Parallel
- Spawn concurrent subagents via `invoke_subagent`:
  - `research` (read-only web search + codebase exploration; no shell network).
  - `browser` (only when a track needs full-page reads of live, JS-rendered, or
    authenticated pages).
- Give every subagent a distinct `Role` and a structured brief containing:
  1. **Exact sub-question & angle** (no overlap with sibling tracks).
  2. **Time frame & source scope** (prioritize primary sources, official docs,
     papers, or direct repo code over search snippets).
  3. **Budget**: max **8-12** searches/tool steps; return partial verified
     findings + remaining gaps if budget is hit instead of looping.
  4. **Output format**: concise text-only findings with exact quotes/numbers and
     source URLs or file paths.
- After spawning, rely on **reactive wakeup** (end turn without polling).

### 3. Monitor & Resolve Gaps
- Read findings as subagents report back.
- If most tracks complete and a straggler stalls, terminate it with
  `manage_subagents` (`kill`) and proceed rather than blocking the report.
- Run at most **one** targeted follow-up pass if critical gaps remain; spawn a
  fresh verification subagent only for high-stakes or data-heavy reports.

### 4. Synthesize & Deliver
- Write the full report to the session **Artifact Directory** (`write_file` with
  `ArtifactMetadata: { UserFacing: true, RequestFeedback: false, Summary: ... }`),
  or reply directly in headless runs:
  - **2-sentence top-line summary** up front.
  - Clear Simplified Technical English with **inline clickable citations**
    (URLs or `file://` links).
  - Brief **Unresolved / Conflicting Evidence** section whenever sources
    disagree or data is missing.
- After creating the artifact, keep the chat reply to a concise pointer to the
  artifact plus key decisions or open questions — do not re-summarize the full
  report.
