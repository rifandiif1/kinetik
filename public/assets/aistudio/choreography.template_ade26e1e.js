// ============================================================================
// VS CODE 3D KINETIC CODING TYPOGRAPHY — WHITE-LABEL CHOREOGRAPHY TEMPLATE
// Customize META, LINES, CAMERA_SHOTS, IMPACT_TIMES, and TERMINAL_LOGS per song!
// ============================================================================

export const META = {
  title: 'aboutYou.ts',       // Active VS Code filename in tab, Explorer & titlebar
  artist: 'Artist Name',      // Artist credit
  author: 'YOURBRAND',        // Creator brand (Explorer root, @handle, monitor chin)
  brandTab: 'brand.ts',       // Secondary open tab filename
  fnName: 'remember',         // Function name shown in Breadcrumbs (`ƒ remember`)
  width: 1080,
  height: 1920,
  fps: 120,
  duration: 36.0,
  totalFrames: 4320,
  bpm: 112.0,                 // Measured by scripts/extract_audio_beats.mjs
  beatPhase: 0.025,           // Measured by scripts/extract_audio_beats.mjs
  gitBumpAt: 19.64,           // Timestamp when live-replace commits (ticks Git badge 1 -> 2)
  errorTimes: [3.55, 16.55],  // Timestamps that increment Status Bar error count
  clearErrorAt: 30.35,        // Timestamp when final compile clears errors to 0 (9999 = never, dark ending)
  // ── IDE identity (engine v10) ──
  fileIcon: 'TS',             // Tab/explorer icon text: 'TS', 'RS', 'PY', 'JS'...
  langLabel: 'TypeScript',    // Status-bar language label
  tabIconCol: '#3178c6',      // Active tab icon color
  tab2IconCol: '#9d174d',     // Second tab icon color
  accentCol: '#f472b6',       // Accent (breadcrumbs / highlights)
  // ── Mood & highlight (optional; omit = off) ──
  moodShift: [9998, 9999],    // [t0, t1] warm-ember -> cold-moonlight halation shift (e.g. at the bridge/last chorus)
  flareWindow: [9996, 9997, 9998, 9999], // [inStart, inEnd, outStart, outEnd] extra glow swell on the climax word
  highlightWord: '',          // VS Code symbol-occurrence box on every occurrence of this word (e.g. 'remember')
  highlightAt: 9999,          // when the occurrence boxes switch on
  // ── Look knobs ──
  blurAmount: 1.4,            // 1.0 = razor crisp, 1.3-1.6 = slight-to-medium cinematic softness
  monitorFx: 1.0,             // 0 = off, 1 = thin filmed-monitor (scanlines, rolling band, flicker)
  darkFx: 0.0,                // 0 = off, 1 = dark-aesthetic grade (crushed toe, cold shadows, heavy vignette)
  darkDesat: 0.0,             // desaturation applied by darkFx; KEEP 0 so the code stays FULL COLOR (client feedback)
  camBold: 1.0,               // 1 = calm "About You"; 1.5-1.8 = bolder handheld weave + harder impact punches
  // ── Editor scroll ──
  scrollKeepRow: 14,          // caret never goes below this row; finished lines scroll up under the tab bar
  seed: 2026,
};

// One Dark Pro Flat Syntax Palette (ZERO gradients!)
export const PALETTE = {
  kw: '#c678dd',       // orchid purple (export, async, function, const, return)
  fn: '#61afef',       // electric sky-blue (method/function calls)
  obj: '#e06c75',      // coral-red (subjects: you, i, we, memory)
  strGold: '#e5c07b',  // warm gold strings (hero hook lyrics)
  strGreen: '#98c379', // crisp emerald strings
  teal: '#56b6c2',     // icy cyan properties
  orange: '#d19a66',   // warm amber variables/booleans
  danger: '#ff5370',   // crimson-rose emotional peak tokens
  white: '#e6edf3',    // crisp code white
  punct: '#8b949e',    // muted silver punctuation
  brGold: '#e5c07b',
  brViolet: '#c678dd',
  brCyan: '#56b6c2',
  comment: '#5c6370',
  backing: '#f472b6',  // soft rose italic echo comment
  gutter: '#2f3644',
  gutterAct: '#7d8590',
};

export const EXPLORER_FILES = [
  { indent: 1, icon: '▾', iconCol: '#9ca3af', name: 'src', col: '#cbd5e1' },
  { indent: 2, icon: 'TS', iconCol: '#3178c6', name: META.title, col: '#f0f6fc', active: true, git: 'M' },
  { indent: 2, icon: 'TS', iconCol: '#56b6c2', name: META.brandTab, col: '#9ca3af' },
  { indent: 2, icon: 'TS', iconCol: '#3178c6', name: 'memories.d.ts', col: '#8b949e' },
  { indent: 1, icon: '{}', iconCol: '#e5c07b', name: 'package.json', col: '#8b949e' },
  { indent: 1, icon: 'M↓', iconCol: '#61afef', name: 'README.md', col: '#8b949e' },
];

export const TERMINAL_LOGS = [
  { t0: 0.15,  t1: 0.55,  prefix: `${META.author.toLowerCase()}@dev `, pCol: '#98c379', text: `~/${META.author} (main*) $ bun run ${META.title}`, col: '#d1d5db' },
  { t0: 4.00,  t1: 4.50,  prefix: 'warn ', pCol: '#e5c07b', text: 'memory drift detected at line 03', col: '#9ca3af' },
  { t0: 19.70, t1: 20.25, prefix: 'info ', pCol: '#61afef', text: 'chorus hook committed cleanly', col: '#e5c07b' },
  { t0: 30.35, t1: 30.95, prefix: '✓ ',    pCol: '#98c379', text: `compiled by ${META.author} · 0 errors`, col: '#98c379' },
];

export const IMPACT_TIMES = [
  { t: 0.25, s: 0.85 },
  { t: 3.50, s: 1.15 },
  { t: 19.65, s: 1.25 },
  { t: 28.14, s: 1.30 },
];

export const ERROR_GLITCH_WINDOWS = [
  { t0: 3.52, t1: 3.74, strength: 0.90 },
  { t0: 19.60, t1: 19.76, strength: 0.72 },
];

export const RACK_FOCUS_WINDOWS = [
  { t0: 0.00, t1: 0.48, shift: 56.0, mode: 'intro' },
  { t0: 17.15, t1: 17.95, shift: 70.0 },
  { t0: 34.60, t1: 36.00, shift: 68.0, mode: 'outro' },
];

const tok = (text, color, t0, t1, opts = {}) => ({ text, color, t0, t1, ...opts });

export const LINES = [
  {
    num: '01',
    indent: 0,
    tokens: [
      tok('export ', 'kw', 0.00, 0.08),
      tok('async ', 'kw', 0.08, 0.14),
      tok('function ', 'kw', 0.14, 0.22),
      tok(META.fnName, 'fn', 0.22, 0.30),
      tok('(', 'brGold', 0.30, 0.31),
      tok('you', 'obj', 0.31, 0.34),
      tok(') ', 'brGold', 0.34, 0.35),
      tok('{', 'brViolet', 0.35, 0.37),
    ],
  },
  {
    num: '02',
    indent: 2,
    reflection: true,
    cursorColor: '#61afef',
    autocomplete: {
      tOpen: 1.65,
      tSelect: 1.92,
      tAccept: 2.12,
      anchorChar: 18,
      items: [
        { kind: 'm', label: 'aboutYou', sig: '(always: true)', color: '#e5c07b' },
        { kind: 'm', label: 'forget', sig: 'never', color: '#ff5370' },
      ],
    },
    tokens: [
      tok('doYouThinkI', 'fn', 0.40, 1.55, { hero: 0.90 }),
      tok('.', 'punct', 1.58, 1.64),
      tok('aboutYou', 'strGold', 2.12, 3.60, { hero: 1.30, snapIn: true }),
      tok('();', 'brGold', 3.65, 3.90),
    ],
  },
  {
    num: '03',
    indent: 0,
    tokens: [
      tok('}', 'brViolet', 34.20, 34.50),
    ],
  },
];

// After Effects Graph-Editor 3D Camera Choreography (`snapOut`, `whip`, `zolly`, `float`)
export const CAMERA_SHOTS = [
  { t: 0.00, dist: 790, yaw:  0.52, pitch: -0.22, roll:  0.14, fov: 46, trackX: 0.25, panBiasX: -24, panBiasY:  22, curve: 'snapOut' },
  { t: 0.60, dist: 310, yaw: -0.44, pitch:  0.14, roll: -0.13, fov: 39, trackX: 0.92, panBiasX:  10, panBiasY:   0, curve: 'float' },
  { t: 2.10, dist: 345, yaw:  0.44, pitch: -0.14, roll:  0.14, fov: 35, trackX: 0.90, panBiasX:  -6, panBiasY:   0, curve: 'zolly' },
  { t: 3.55, dist: 226, yaw:  0.34, pitch:  0.10, roll:  0.10, fov: 49, trackX: 0.96, panBiasX:  10, panBiasY:   0, curve: 'whip' },
  { t: 36.00, dist: 820, yaw: -0.30, pitch:  0.22, roll: -0.09, fov: 46, trackX: 0.25, panBiasX:  -8, panBiasY: -12, curve: 'float' },
];
