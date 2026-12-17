---
name: frontend-design
description: >-
  Design and build distinctive, polished websites, web apps, dashboards,
  landing pages, 2.5D parallax storytelling microsites, and UI redesigns
  tailored to the brief. Covers two-pass design planning, color, typography,
  layout, custom imagery (including multi-plane 2.5D assets via Antigravity
  image-generator / nano-banana-3), motion, UX copywriting, and visual QA.
license: Apache-2.0
metadata:
  origin: consolidated (gemini-frontend-design + anthropics-frontend-design)
  version: "1.2.0"
---

# Frontend Design

Approach every brief as a design lead giving the client a distinct visual point
of view. Let **typography, proportion, color, imagery, and motion** carry the
experience instead of decorative chrome, and verify the rendered page visually
before finishing.

*Precedence*: Supersedes `ponytail` while active unless the user explicitly
invokes `/ponytail` (in which case simplify features/architecture without
lowering visual craft or accessibility).

## 1. Ground & Plan in Two Passes

1. **Ground in the subject**: If the product, audience, or primary job is vague,
   propose one and confirm. Derive palette, typography, materials, and layout
   rhythm from the subject's real world — never generic category reflexes.
2. **Pass 1 — Compact design plan** (before coding):
   - **Color**: 4-6 named hex tokens (page bg, subtle secondary surface,
     primary text, muted text >= WCAG AA `4.5:1`, one deliberate accent; status
     colors only for real interactive/semantic state).
   - **Typography**: 1-2 font families and their roles.
   - **Layout**: One-sentence concept, alignment strategy, and an ASCII
     wireframe.
   - **Signature principle**: The single place where you spend your boldness.
3. **Pass 2 — Audit against AI-default tells** (revise anything generic unless
   the brief explicitly asks for it):
   - Warm cream/beige (`#F4F1EA`) + terracotta/rust (`#D97757`) + display serif.
   - Dark slate/near-black (`#0B0B0B`, `#111`) + neon purple/acid-green/vermilion.
   - Broadsheet hairline-rule newspaper columns applied regardless of subject.
   - SaaS-card kit: identical rounded cards, uniform soft shadow, decorative
     gradient washes.
   - Template chrome: `ALL CAPS` eyebrow kickers, `A · B · C` meta lines,
     `WORD — fragment` labels, monospace micro-labels, or `→` on every button.

   Explore wider color territory: chromatic color-blocking; deep roast, forest,
   ink, or marine darks; cool architectural stone/silver; sunlit pastels; or
   crisp gallery light.

## 2. Navigation, Typography & Restraint

- **Navigation & tokens**: Single-line desktop nav with a noticeably stronger
  brand wordmark than menu links. On hero-led pages, bleed the hero to `y = 0`
  behind a borderless header (give fixed headers clean surface separation once
  scrolled). Respect existing codebase tokens, or define clean `:root` /
  Tailwind `@theme` tokens when starting fresh.
- **Typography**:
  - **<= 2 font families** (1 versatile sans across weights, or 2 distinct
    families). Do **not** add a 3rd monospace font for numbers/prices — use
    `font-variant-numeric: tabular-nums` unless building a code/docs/terminal
    tool.
  - **<= 3 body font sizes** below the hero (`--text-heading`, `--text-body`,
    `--text-sm`; allow a 4th only for dense dashboards/tables). Differentiate
    `<h3>`, buttons, and labels via weight, family, and color. Hero `<h1>` and
    nav wordmark are exempt from the 3-size limit; never place `< 13px`
    (`0.8125rem`) text above the fold.
  - Keep all body paragraphs and bullet/numbered lists at one uniform body size
    (no oversized `.lead` above smaller prose, no caption-sized lists). Keep
    prose `<= 65ch` (serif may reach `~70ch` with extra line-height), tighten
    display tracking (`-0.02em` to `-0.05em`), and use sentence case for UI
    labels.
- **Restraint & CSS hygiene**: Spend boldness in one place and keep everything
  around it disciplined. Structure CSS selector specificities carefully so
  section and component spacing rules never cancel out. Build to an unannounced
  quality floor: mobile responsiveness, visible keyboard focus, WCAG AA
  contrast, and `prefers-reduced-motion`.

## 3. Opening Screen Format & Below-the-Fold Pacing

- **Skip the hero when immediacy wins**: News front pages, blogs, dashboards,
  analytics consoles, docs, search/directories, utility tools, and resumes/CVs
  must open **directly into live content or workspace** — zero `100vh`
  marketing banner.
- **When a hero is earned** (brands, products, storefronts, events, portfolios,
  long-form stories):
  - **Abandon the `50/50` split template** (left H1 + paragraph + dual buttons +
    3-4 bottom stat columns beside a right media box). Let headline and visual
    command full width, center, or depth.
  - Pair oversized display type (`clamp(3.5rem, 7.5vw, 8rem)`, `0.9-1.0`
    line-height) or full-bleed imagery with **<= 25 words** of supporting copy
    and **1 primary CTA** (or immediate interactive canvas). Zero bottom
    KPI/spec strips.
  - *Spatial directions* (adapt freely): (a) centered monumental `<h1>`
    (`70%-92%` width) above a wide interactive stage; (b) full-bleed
    photographic/living-canvas takeover (`100dvh` from `top: 0`) with type in a
    high-contrast clearing; (c) monumental display type behind a central cutout
    subject (`z-index` depth); (d) wall-to-wall poster typography over
    chromatic color-blocking or edge-bleeding graphics.
- **Sustain craft to the footer**: Vary below-the-fold pacing across full-bleed
  stages, interactive tools, asymmetric splits, and focused reading beats rather
  than collapsing into repetitive 3-column card grids.

## 4. Custom Imagery & Calibrated Motion

- **Imagery**: Skip decorative photos inside dense workspaces. Where imagery
  earns its place, delegate generation directly to Antigravity's
  `image-generator` subagent (`nano-banana-3`), saving outputs inside the
  project with project-relative paths (one unique visual per item, matching
  container aspect ratio and negative space for clean WCAG AA type contrast).
  Otherwise craft bespoke inline SVGs, CSS/Canvas visuals, or use user-supplied
  assets — never guess external URLs.
- **2.5D parallax & layered depth (when requested)**: For scroll-driven 2.5D
  parallax or multi-plane visual storytelling, generate layered plates directly
  in Antigravity via `image-generator` (`nano-banana-3`) — an opaque `z-scene`
  backdrop plus native transparent RGBA `z-mid` and `z-near` foreground cutouts
  — and read [references/parallax-25d.md](./references/parallax-25d.md) before
  planning or coding the stage.
- **Motion**: Use non-user-triggered motion sparingly — **one orchestrated
  moment** (page-load choreography, expressive hero kinetic type, or a cohesive
  content-driven scroll stage) beats scattered fade-up card entrances. Keep
  scrolling native on tools, feeds, data views, and sidebars. Interactive
  transitions: `140ms-240ms`, `cubic-bezier(0.22, 1, 0.36, 1)`, explicit
  properties only (`transform`, `opacity`, `clip-path`; never `transition: all`
  or `ease-in`), visible at rest (never stuck at `opacity: 0`), no idle bobbing
  loops, and full `prefers-reduced-motion` support.

## 5. UX Copywriting & Anti-Clutter Rules

- **User-centered copy**: Name things in plain user language ("Notifications",
  not "Webhook config"). Use active-voice CTAs consistent through the flow
  ("Publish" -> "Published" toast). Lead headings with user benefits, not raw
  specs ("Instant local reasoning", not "256 GB RAM Tier"). Errors explain what
  happened and how to fix it without apologizing; empty states invite action.
  Cut filler (*"seamless"*, *"elevate"*, *"reimagined"*), manifestos, and **all
  em-dashes or spaced en-dashes** in generated UI copy (preserve user text
  verbatim).
- **Hard bans**:
  - No pre-heading eyebrows/kickers (`<h1>`/`<h2>` opens sections directly) and
    no decorative non-interactive chips, badges, or category tags (pill or
    square border) above headings, over images, or inside cards.
  - No single-word italic/color headline splits (`<br><em>`).
  - No decorative numbering (`01`/`02`/Roman numerals unless genuinely
    sequential), fake `"LIVE"` dots, `"SCROLL"` cues, or rotated edge text.
  - At most **1 primary CTA button** per marketing/content section; use
    non-button controls (segmented toggle, tabs, radios, switches, `<select>`)
    for modes/filters/sizes. No cards nested inside cards.

## 6. Pre-Delivery Audit & Visual QA

1. **Code & copy gate**: Confirm Pass 2 audit passed; opening format fits
   content type (no unwanted hero, no `50/50` hero split, `<= 25` hero words,
   no KPI strip); `<= 2` font families, `<= 3` body sizes, `<= 65ch` prose, zero
   `< 13px` text above the fold; zero eyebrows, decorative chips/badges,
   decorative numbering, nested cards, `<br><em>` headline splits, em-dashes, or
   `transition: all`; `prefers-reduced-motion` honored.
2. **Rendered visual critique**: Serve locally so fonts and assets load, then
   inspect **desktop (above-the-fold + scrolled sections) and `390x844` mobile**
   via the `browser` subagent. Verify single-line nav, clean scrolled header
   separation, zero text/visual collisions, sustained hierarchy to the footer,
   and zero horizontal overflow.
   - *Image hygiene*: In long sessions (`>150k` tokens) or multi-page/viewport
     audits, have the `browser` subagent inspect screenshots internally and
     return **text-only findings** rather than loading bulk images into the main
     session.
   - Apply all fixes in one focused pass and cut any leftover decorative
     accessory before finishing.
