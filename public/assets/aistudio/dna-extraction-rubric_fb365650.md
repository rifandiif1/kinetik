# 9-Pillar Forensic Reference DNA Extraction Rubric

Complete all 9 pillars in `<project>/REFERENCE_DNA.md` by inspecting real extracted frames (`contact_sheet.jpg`, `keyframes/`, `transitions/`). Never fill in vague adjectives like "cool" or "aesthetic" — write concrete numbers, hex codes, and rules.

## Pillar 1 — Color & Black-Floor Audit
- Sample exact background black level (`#000000` pure OLED vs `#0a0c10` matte dark).
- Record **zero-gradient check**: does the reference use pure flat black or soft vignette/gradient?
- Extract exact primary text hex, secondary/muted hex, and 1–2 emotional accent hexes (e.g., crimson `#ff3658`, warm gold `#e5c07b`, ice blue `#7ec4ff`).
- Note overall frame luminance ratio (e.g., 85% negative black space, 15% lit pixels).

## Pillar 2 — Spatial & Layer Separation (CRITICAL!)
Explicitly classify EVERY visual element into one of three motion domains:
- **Domain A — Pure 2D Grounded**: Elements that animate smoothly inside a clean 2D plane without 3D perspective distortion (e.g., calm stickman animation, flat ASCII illustration, clean bottom credit).
- **Domain B — 2.5D Parallax / Subtle Float**: Layers that drift subtly with camera pan/zoom depth (foreground snow, dust, floating editorial words).
- **Domain C — True 3D Camera Space**: Elements that rotate/orbit in real 3D perspective (e.g., curved monitor, 3D camera whip-transition between scenes, Z-depth tunnel).
> **Rule**: Never put a Domain-A illustration into Domain-C tilt/warp unless the reference explicitly tilts it!

## Pillar 3 — Typography Anatomy
- **Font Pairing**: Monospace (`Cascadia Code` / `JetBrains Mono`) vs Editorial Serif italic (`Georgia` / `Playfair`) vs Geometric Sans (`Inter` / `Neue Haas`).
- **Hierarchy & Contrast**: How big is the hero emotional word relative to supporting words (`1.3× – 2.2×`)? Does it mix regular + *italic*, or thin + bold?
- **Container Style**: Floating directly in negative space (NO box!) vs native IDE/OS chrome.
- **Reveal Physics**: Per-character typing? Per-word masked slide-up? Opacity + tracking expansion (`letter-spacing` breathing)? Measure reveal duration in frames!

## Pillar 4 — Subject & Illustration Style
- Identify the exact visual idiom: **VS Code IDE**, **minimalist stickman**, **high-res ASCII**, **clean vector line-art**, or **silhouette**.
- Measure stroke thickness relative to 1080px width (e.g., `3–5px` crisp lines vs heavy fills).
- Record animation smoothness: 12fps stylized chop vs silky 60/120fps interpolated arcs & secondary motion (scarf, coat, blinking, breath).

## Pillar 5 — Camera Grammar & Transition Physics
Inspect `transitions/trans_*.jpg` (5 consecutive frames across a cut):
- **Transition Type**: Hard cut? Whip-pan with directional motion blur? 3D Z-push zoom-through? Rack-focus dissolve?
- **Speed Graph Curve**: Exponential `snapOut` (fast entry, long silky settle), `whip` quintic S-curve, or continuous `float`?
- **Motion Blur Presence**: Estimate streak length in pixels during transition peak vs tack-sharp settled frame.

## Pillar 6 — Optical & VFX Fingerprint
- **Bloom / Glow**: Tight neon edge, soft Tiffen Black Pro-Mist 1/4 veil, or completely dry/sharp?
- **Halation**: Red/amber film bleed around bright whites?
- **DOF / Bokeh**: Shallow macro f/1.4 blur, subtle BG soften, or infinite sharp focus?
- **Chromatic Aberration**: Zero at rest? Subtle R/B edge split only during transitions?
- **Texture**: Fine 35mm grain on lit pixels only, RGB subpixels, subtle scanlines, or ultra-clean digital?

## Pillar 7 — Pacing & Musical Sync
- Average shot duration (from `reference_probe.json`).
- Does the edit cut on **vocal phrases**, **musical bars (every 4/8 beats)**, or **single kicks**?
- Emotional arc: quiet opening → building tension → climax drop → breathing outro.

## Pillar 8 — Negative Constraints (What the Reference NEVER Does)
Write an explicit **FORBIDDEN LIST** of at least 5 things the reference avoids (e.g., "NO beat-zoom pumping / jedag-jedug", "NO boxed subtitle cards", "NO rainbow gradients", "NO random camera shake", "NO cluttered HUD widgets").

## Pillar 9 — A/B Parity Acceptance Gate
Define 4 concrete visual checks that MUST pass on `ab_*.jpg` side-by-side strips before final render.
