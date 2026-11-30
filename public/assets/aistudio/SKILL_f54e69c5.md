---
name: vscode-kinetic-typography
description: >-
  All-in-one studio skill for (1) building 1080x1920 @ 120fps 3D Curved OLED Monitor VS Code
  kinetic coding typography videos synced to any song (flagship "About You" aesthetic with
  After Effects Graph-Editor 3D camera, authentic VS Code IDE UI, IntelliSense, Live Replace,
  pure #000000 OLED black, and clean TikTok HD 60fps delivery), AND (2) forensically learning
  and replicating ANY user-provided reference video's exact visual aesthetic, typography
  anatomy, color science, 2D-vs-3D camera grammar, VFX fingerprint, and pacing with side-by-side
  A/B visual parity verification and zero AI slop or jedag-jedug. Use whenever the user asks
  to create a VS Code coding typography edit, clone/copy the exact style of a reference video,
  or export crisp 60fps TikTok HD masters.
---

# VS Code 3D Kinetic Coding Typography & Reference Video Cloner

Unified production skill combining:
- **Mode A (Flagship Primary)**: Studio-grade **VS Code 3D Curved OLED Monitor Kinetic Coding Typography** (`1080×1920 @ 120fps` + anti-burik **TikTok HD 60fps**).
- **Mode B (Reference Video Cloner)**: Forensic **Reference Video Reverse-Engineering & Exact Style Replication** — dissects real pixels, cuts, and transition bursts from ANY reference `.mp4`/`.mov` so you replicate its exact look & motion with zero *AI slop* and zero *jedag-jedug*.

---

## Bundled Kit (White-Label & Portable)

- **Starter Templates**: [`templates/engine.js`](./templates/engine.js), [`templates/choreography.template.js`](./templates/choreography.template.js), [`templates/index.html`](./templates/index.html), [`templates/server.mjs`](./templates/server.mjs)
- **Executable Scripts (Zero extra npm deps for FFmpeg tools)**:
  - [`scripts/extract_audio_beats.mjs`](./scripts/extract_audio_beats.mjs) — Slices song climax, detects exact BPM + beat phase, generates 120Hz `edit_envelopes.json`.
  - [`scripts/transcribe_lyrics.py`](./scripts/transcribe_lyrics.py) — faster-whisper word-level lyric timestamps (`python -I ... edit.wav medium`).
  - [`scripts/audio_envelopes.py`](./scripts/audio_envelopes.py) — numpy/scipy alternative envelope + BPM + per-0.1s vocal map + onset peaks.
  - [`scripts/analyze_reference.mjs`](./scripts/analyze_reference.mjs) — Forensically dissects any reference video into `reference_probe.json`, 4×3 contact sheet, per-scene keyframes, and 5-frame transition burst strips.
  - [`scripts/ab_compare.mjs`](./scripts/ab_compare.mjs) — Stitches side-by-side `[REFERENCE | GENERATED]` visual parity audit sheets.
  - [`scripts/render_120fps.mjs`](./scripts/render_120fps.mjs) — Deterministic 1080×1920 @ 120fps Playwright + FFmpeg master renderer.
  - [`scripts/tiktok_prep.mjs`](./scripts/tiktok_prep.mjs) — 100% local TikTok HD 60fps anti-burik converter (`tmix` 2:1 shutter blend, H.264 High L4.2, Rec.709, `aq-mode=3`, FastStart).
- **Deep Technical Manuals** (read before customizing shaders, cameras, references, or delivery):
  - [Architecture, VS Code IDE Geometry & Shaders](./references/architecture-and-shaders.md)
  - [After Effects Graph-Editor 3D Camera Choreography](./references/camera-choreography.md)
  - [TikTok HD 60fps Anti-Burik Delivery Spec](./references/tiktok-hd-delivery.md)
  - [9-Pillar Forensic Reference DNA Rubric](./references/dna-extraction-rubric.md)
  - [Anti-AI-Slop & Anti-Jedag-Jedug Pro-Editor Doctrine](./references/anti-slop-doctrine.md)
  - **[Production Lessons from Real Client Jobs](./references/production-lessons.md) — READ FIRST on every new song** (intake, lyric correction, branding, line limits & scroll, full-color text, camera vocabulary, revision loop)

---

## Non-Negotiable Visual Laws

1. **Pure `#000000` OLED Black & Zero Gradients**: Keep empty void strictly `#000000` (VS Code editor body flat `#030406`) unless a reference video explicitly proves otherwise in `REFERENCE_DNA.md`. Never invent muddy gray fog or neon background gradients.
2. **Zero AI Slop & Zero Jedag-Jedug**: Read [anti-slop-doctrine.md](./references/anti-slop-doctrine.md). Never pump zoom mechanically on every kick drum, never trap lyrics in generic translucent boxes, and never use stiff linear camera slides.
3. **Strict 2D vs. 3D Separation**: When cloning a reference or building hybrid motion graphics (e.g., stickman / ASCII / kinetic lyrics), lock smooth 2D illustrations cleanly to 2D while reserving 3D camera motion strictly for transitions or real 3D surfaces (such as the curved OLED monitor).
4. **Native IDE Branding Only**: On VS Code edits, place branding inside native chrome (Explorer root, second tab `<brand>.ts`, titlebar, breadcrumbs, terminal prompt, status bar `@BRAND`, monitor bottom chin) — **never** fake inline GitLens clutter beside code lines. **For videos made for a buyer/client, the brand is the SONG TITLE — never the seller's watermark.**
5. **Visual Audit Before Every Render**: Never run a full render before inspecting captured preview frames (and `[REFERENCE | GENERATED]` A/B sheets when cloning a reference).
6. **Full-Color Code**: every token class gets a vivid hue. Dark mood comes from the grade (`darkFx`), never from gray/monochrome text (`darkDesat: 0`).
7. **Code Never Enters the Terminal Panel**: max 19 lines without scroll; longer files rely on the engine's editor scroll (`scrollKeepRow`). Verify the last line at wide shots and the outro.

---

## Mode A — Flagship VS Code 3D Coding Typography Workflow

Use this mode whenever the user wants a VS Code coding lyric edit (with or without a reference video).

### 1. Intake & Project Scaffold
Confirm audio file (mp3 / mp4 / TikTok download — default is the whole clip, add a 0.3–0.5s end fade), lyrics, brand (`author` — the song title for buyer videos), filename (`title`, e.g. `december.rs`), language skin (`fileIcon`, `langLabel`: TypeScript, Rust, Python...), and main function name (`fnName`). One folder per song.
Copy `templates/engine.js`, `templates/index.html`, `templates/server.mjs`, `templates/assets/CascadiaCode.ttf` (into `<project>/assets/CascadiaCode.ttf`), `scripts/render_120fps.mjs`, and `scripts/tiktok_prep.mjs` into `<project>/`.

### 2. Extract Audio, BPM & 120Hz Envelopes
```bash
node scripts/extract_audio_beats.mjs --input "<song.mp3>" --start <sec> --duration <sec> --outdir "<project>/assets"
```
Verify `assets/edit.wav`, `assets/edit.mp3`, and `assets/edit_envelopes.json`, then get word timestamps with `python -I scripts/transcribe_lyrics.py assets/edit.wav medium` and map `t0`/`t1` for every token. Whisper mishears lyrics (especially Indonesian): list corrected/uncertain words in your reply for the buyer to confirm.

### 3. Author `<project>/choreography.js`
Read [architecture-and-shaders.md](./references/architecture-and-shaders.md) and [camera-choreography.md](./references/camera-choreography.md), then build `<project>/choreography.js` from [`templates/choreography.template.js`](./templates/choreography.template.js):
- Fill `META` (`title`, `artist`, `author`, `brandTab`, `fnName`, `duration`, `totalFrames`, `bpm`, `beatPhase`, `gitBumpAt`, `errorTimes`, `clearErrorAt`), `EXPLORER_FILES`, and `TERMINAL_LOGS`.
- Set the v10 look knobs: `blurAmount` (1.4), `monitorFx` (1.0), `darkFx` (0 or 1), `darkDesat` (0), `camBold` (1.0 calm – 1.7 bold), optional `moodShift`, `flareWindow`, `highlightWord`/`highlightAt`, `scrollKeepRow` (see the template comments).
- Author continuous, authentic code `LINES` (≤19 lines for short clips; any length with editor scroll, ~30 for 60s+ songs, blank lines between verses, repeated chorus in a `loop { }`) incorporating `autocomplete` (`anchorChar <= 24`), `liveReplace`, `squiggle`, `badge`, and `hero` weights (`0.85–1.55`). Keep line lengths `<= 41` chars incl. indent. Column offsets exclude the indent.
- Choreograph 16–30 Graph-Editor `CAMERA_SHOTS` (vocabulary for "calm", "bolder", "a little farther" in production-lessons.md) mixing `snapOut`, `float`, `whip`, and `zolly` (*Hitchcock Vertigo dolly-zoom*), plus `IMPACT_TIMES`, `ERROR_GLITCH_WINDOWS`, and `RACK_FOCUS_WINDOWS`.

### 4. Live Preview & Visual QA Gate
Start `<project>/server.mjs` (`PORT=4174`; use a different free port per song folder), capture 8–12 frames across all acts, longest lines, IntelliSense popups, and wide flyovers (`?capture=1`, `window.__seek(t)`), and inspect them directly:
- Zero JS/WebGL console errors.
- Zero Minimap overlap and zero IntelliSense viewport clipping.
- Pure `#000000` OLED void, balanced sleek caret, crisp native branding (no seller watermark on buyer videos).
- Last code line stays above the terminal panel at wide shots and in the outro.
- Tile the stills into one contact sheet (`ffmpeg ... -vf "scale=270:480,tile=6x2"`) and inspect it.

### 5. Deterministic 120fps FHD Render & Clean TikTok HD 60fps Delivery
```bash
STUDIO_URL="http://127.0.0.1:4174/?capture=1" AUDIO_WAV="<project>/assets/edit.wav" OUTPUT_MP4="<project>/<slug>_vscode_120fps_fhd.mp4" node scripts/render_120fps.mjs
node scripts/tiktok_prep.mjs "<project>/<slug>_vscode_120fps_fhd.mp4" "<project>/<slug>_vscode_TIKTOK_HD_60FPS.mp4"
```
Confirm `ffprobe` reports `1080x1920`, `120/1` (master) and `60/1` CFR + `H.264 High L4.2` + `Rec.709` + `fastStartOk: true` + `< 72 MB` (TikTok HD), then extract 2–3 decoded frames from the final MP4 for visual sign-off.

---

## Mode B — Forensic Reference Video Learning & Exact Cloning Workflow

Run this mode **before** building whenever the user provides a reference video (`.mp4`/`.mov`/clips) and says *"make it just like this video"*, *"copy this exact style"*, or *"study this edit"*.

### 1. Forensically Dissect the Reference Video
```bash
node scripts/analyze_reference.mjs --input "<reference.mp4>" --outdir "./ref_audit"
```
This outputs `reference_probe.json` (resolution, FPS, duration, detected cuts, avg shot length), `contact_sheet.jpg` (4×3 overview), `keyframes/scene_*.png`, and `transitions/trans_*.jpg` (5-frame strips across cuts to measure real easing & motion blur).

### 2. Inspect Pixels & Lock `<project>/REFERENCE_DNA.md`
Inspect `contact_sheet.jpg`, 4–6 `keyframes/scene_*.png`, and 2–3 `transitions/trans_*.jpg` directly. Following [dna-extraction-rubric.md](./references/dna-extraction-rubric.md) and [anti-slop-doctrine.md](./references/anti-slop-doctrine.md), write `<project>/REFERENCE_DNA.md` locking all 9 pillars:
1. Exact color swatches & black-floor (`#000000` vs lifted, zero-gradient check).
2. Strict spatial topology (**Domain A: Pure 2D Grounded** vs **Domain B: 2.5D Parallax** vs **Domain C: True 3D Camera Space**).
3. Typography anatomy (font pairing, hierarchy, reveal physics, NO-box vs native chrome).
4. Subject/illustration grammar (VS Code IDE vs clean stickman vs high-res ASCII vs vector).
5. Measured camera grammar & transition physics (`whip` / `snapOut` / `zolly` / `float` / hard cut + shutter blur length).
6. Optical/VFX fingerprint (DOF, Pro-Mist bloom, halation, chromatic aberration, lit-only grain).
7. Musical sync & cut cadence.
8. Explicit **FORBIDDEN LIST** (what the reference NEVER does).
9. Measurable A/B acceptance criteria.

### 3. Build Strictly to `REFERENCE_DNA.md`
- If the reference is a **VS Code coding edit**, execute **Mode A** tuned directly to `REFERENCE_DNA.md`.
- If the reference is **dark aesthetic stickman / ASCII / kinetic lyrics**, build a modular WebGL2/Canvas2D engine honoring the exact 2D-vs-3D separation, typography craft, and Graph-Editor transitions documented in `REFERENCE_DNA.md`.

### 4. Mandatory Side-by-Side A/B Visual Parity Gate
Capture 4–6 stills from your build at matching structural moments and stitch side-by-side comparison sheets:
```bash
node scripts/ab_compare.mjs --ref "./ref_audit/keyframes/scene_02.png" --gen "./preview/gen_02.png" --out "./preview/ab_02.jpg"
```
Inspect every `ab_*.jpg` sheet ruthlessly. Fix any mismatch in black floor, typography personality, subject proportions, glow radius, or camera motion and re-run `ab_compare.mjs` until true visual parity is achieved — only then proceed to final render & `scripts/tiktok_prep.mjs` delivery.
