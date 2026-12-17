# 2.5D Multi-Plane Parallax Guide (Antigravity `image-generator` / `nano-banana-3`)

Load this reference whenever the brief asks for a scroll-driven **2.5D parallax**
storytelling microsite or multi-plane depth hero/stage. Generate all visual
layers directly inside Antigravity using the `image-generator` subagent
(`nano-banana-3`) — no external API keys or standalone pipeline scripts needed.

---

## 1. Plan Every Frame Before Generating Assets

Plan **5 to 6 scenes** (opening cover, >= 3 middle story beats, full-screen
finale) — or fewer if scoped to a single 2.5D hero — before prompting any image:

- **Cinema Opening Cover (`p = 0`)**:
  - Hide top navigation at `p = 0` (`opacity: 0; visibility: hidden;
    pointer-events: none` or `inert`); reveal only a transparent, bar-free corner
    header once scrolling starts (wordmark top-left, 1-2 CTA buttons top-right
    opening `<dialog>` modals).
  - **Z-Sandwiched Cover Title**: Place the monumental title
    (`clamp(3.5rem, min(11vw, 18dvh), 11rem)`) inside the shared `16:9` stack
    between `z-scene` (behind) and `z-mid`/`z-near` (in front) so a foreground
    silhouette partially overlaps the bottom/outer letters while keeping the
    title legible. Drift and fade it at mid-depth speed on scroll.
- **Target 3 Real Depth Planes (`z-scene` + `z-mid` + `z-near`)**:
  - `z-scene` (opaque `16:9`): Complete environment with focal landmark in an
    open sightline and a calm, low-detail copy pocket (`45-55%` uncluttered)
    tall enough to clear the **lowest line of body/CTA text** on both `1440x900`
    and `1366x768` viewports.
  - `z-mid` (transparent RGBA): Grounded closer subject bled off the bottom or
    side edge in an understated counter-balance zone, drifting faster than
    `z-scene`.
  - `z-near` (transparent RGBA): Near-lens framing (`0.5-2m`, outer 1-2 borders
    or window/aperture cutout) drifting `2x-3x` faster than `z-scene` with
    opposing pointer parallax and optional shallow-DOF bokeh.
- **One-Way Transitions**: Carry physical camera momentum between scenes so
  every moving foreground clears `100%` of the viewport before culling (zoom
  through aperture, track past an opaque spine while `clip-path`-masking the
  incoming scene behind it at `opacity: 1`, lift an overhead awning/curtain, or
  part symmetrical doors). Never use same-edge "yo-yo" wipes
  (`Math.sin(Math.PI * t)`) or flat opacity crossfades between rooms.

---

## 2. Generate Layered Assets Directly via `image-generator` (`nano-banana-3`)

Maintain one 1-sentence **Style Anchor** (medium, texture, palette, light
direction) across every scene, and save outputs under `assets/layers/` with
project-relative paths:

1. **Step A — Generate opaque `z-scene` (`16:9`)**:
   Prompt `image-generator` (`nano-banana-3`) with the Style Anchor, hero
   sightline zone, tall uncluttered copy pocket, and understated foreground
   margins.
2. **Step B — Gate-check `z-scene` before foregrounds**:
   Confirm hero sightline is unobstructed, foreground zones stay open, and the
   lowest line of copy clears horizons/treelines on `1366x768` (`10%-62%`
   vertical band). Regenerate or adjust layout before Step C if blocked.
3. **Step C — Generate transparent `z-mid` & `z-near` (`16:9`, RGBA)**:
   Pass the generated `z-scene` image as visual reference to `image-generator`
   (`nano-banana-3`) and explicitly request:
   - Exact matching lighting, color temperature, camera elevation angle, and
     real-world physical scale.
   - **Native transparent background (RGBA)** with `72-78%` of the frame
     completely empty/transparent so the background sightline stays open.
   - Subject anchored and bled cleanly off `1-2` outer edges (no floating
     unanchored cutouts mid-screen, no white rim halo, no fake RGBA fog/steam).

---

## 3. Engineer the Stage & Elastic Framing

- **Fixed stage + shared `16:9` overscan**: Use `position: fixed; inset: 0;`
  over a scroll-height spacer (avoids Chromium HiDPI `position: sticky` clip
  limits). Stack all layers inside one shared `16:9` cover-sized container with
  `6-10%` overscan so cutouts stay aligned with `z-scene` and parallax never
  exposes empty edges.
- **Height-aware copy & asymmetric edge-clamping**: Scale typography/offsets
  against both width and height (`clamp(..., min(3.2vw, 5.2dvh), ...)`). On
  edge-anchored cutouts, clamp *inward* travel so cut edges stay offscreen while
  allowing unrestricted *outward* tucking past the anchored edge.
- **Loading, strict wipe seams & culling**:
  - Omit `decoding="async"` on layer `<img>` tags so newly revealed plates
    render without blank flashes; warm-decode offscreen layers (`img.decode()`)
    after Beat 0 loads (`img.complete && img.naturalWidth > 0`).
  - Activate incoming scenes strictly inside their wipe/door window (zero
    pre-activation padding before `clip-path` engages).
  - Cull layers (`visibility: hidden`, clear `will-change`, reset
    `filter: none`) once `100%` occluded or offscreen (`<= 6` active high-res
    textures at any scroll progress `p`).
- **Reversible state & reduced motion**: Compute every transform, visibility,
  and nav state as a pure reversible function of scroll progress `p`. Disable
  pointer parallax and heavy camera travel under `pointer: coarse` and
  `prefers-reduced-motion: reduce`.

---

## 4. Visual & Contrast Verification

Serve locally and inspect `1440x900`, `1366x768`, `390x844`, and
`prefers-reduced-motion` via the `browser` subagent (delegate bulk multi-scene
review so the subagent returns **text-only findings**):
- **Cohesive photograph test**: Perspective, scale, lighting, and ground
  contact of `z-mid`/`z-near` read like a single real photograph with `z-scene`.
- **Sightlines & last-line contrast**: No foreground covers key landmarks;
  body/CTA text hits WCAG AA (`>= 4.5:1`; `>= 3.0:1` display) over calm space
  without muddy boxes (use a soft feathered `::before` radial gradient only if
  a specific region needs contrast help).
- **Motion seams**: Distinct within-scene parallax, zero pre-wipe flashes, zero
  mid-screen culling pops, and no pure `#000000`/`#ffffff` tokens.
