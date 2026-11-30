#!/usr/bin/env node
// ============================================================================
// FORENSIC REFERENCE VIDEO DISSECTOR (Zero npm deps — requires ffmpeg/ffprobe)
// Extracts exact technical metadata, scene cut timestamps, overview contact
// sheet, full-res hero keyframes, and 5-frame transition burst strips so an AI
// agent can measure real pixels, easing & motion blur instead of guessing!
//
// Usage:
//   node analyze_reference.mjs --input reference.mp4 --outdir ./ref_audit
// ============================================================================

import fs from 'node:fs/promises';
import path from 'node:path';
import { spawnSync } from 'node:child_process';

function parseArgs(argv) {
  const args = {};
  for (let i = 0; i < argv.length; i++) {
    if (argv[i].startsWith('--')) {
      const k = argv[i].slice(2);
      const v = argv[i + 1] && !argv[i + 1].startsWith('--') ? argv[++i] : 'true';
      args[k] = v;
    }
  }
  return args;
}

const args = parseArgs(process.argv.slice(2));
if (!args.input) {
  console.error('Usage: node analyze_reference.mjs --input <reference.mp4> [--outdir ./ref_audit] [--max-scenes 10] [--scene-thresh 0.28]');
  process.exit(1);
}

const inputPath = path.resolve(args.input);
const outDir = path.resolve(args.outdir || './ref_audit');
const maxScenes = Number(args['max-scenes'] || 10);
const sceneThresh = Number(args['scene-thresh'] || 0.28);

const keyDir = path.join(outDir, 'keyframes');
const transDir = path.join(outDir, 'transitions');
await fs.mkdir(keyDir, { recursive: true });
await fs.mkdir(transDir, { recursive: true });

// 1. Probe exact technical stream metadata
const probeRes = spawnSync('ffprobe', [
  '-v', 'error', '-show_format', '-show_streams', '-of', 'json', inputPath,
], { encoding: 'utf8', windowsHide: true });
if (probeRes.status !== 0) {
  console.error('ffprobe failed:', probeRes.stderr);
  process.exit(1);
}
const probe = JSON.parse(probeRes.stdout);
const v = probe.streams.find((s) => s.codec_type === 'video');
const a = probe.streams.find((s) => s.codec_type === 'audio');
const duration = Number(probe.format.duration || v?.duration || 0);
const [rNum, rDen] = String(v?.avg_frame_rate || '30/1').split('/').map(Number);
const fps = rDen ? rNum / rDen : 30;

// 2. Detect scene cuts via ffmpeg select/showinfo
const cutRes = spawnSync('ffmpeg', [
  '-hide_banner', '-i', inputPath,
  '-vf', `select='gt(scene,${sceneThresh})',showinfo`,
  '-f', 'null', '-',
], { encoding: 'utf8', windowsHide: true, maxBuffer: 32 * 1024 * 1024 });

const cutTimes = [];
const rePts = /pts_time:([0-9.]+)/g;
let m;
while ((m = rePts.exec(cutRes.stderr || '')) !== null) {
  const ts = Number(m[1]);
  if (!cutTimes.length || ts - cutTimes[cutTimes.length - 1] > 0.45) {
    cutTimes.push(Number(ts.toFixed(3)));
  }
}

// Build evenly-spaced fallback anchors if video is one continuous take
const anchors = [];
if (cutTimes.length >= 2) {
  const bounds = [0, ...cutTimes, duration];
  for (let i = 0; i < bounds.length - 1; i++) {
    const mid = Number(((bounds[i] + bounds[i + 1]) * 0.5).toFixed(3));
    anchors.push({ scene: i + 1, start: bounds[i], end: bounds[i + 1], sampleAt: mid });
  }
} else {
  const n = Math.min(maxScenes, Math.max(4, Math.round(duration / 4)));
  for (let i = 0; i < n; i++) {
    const t0 = (i / n) * duration;
    const t1 = ((i + 1) / n) * duration;
    anchors.push({ scene: i + 1, start: Number(t0.toFixed(3)), end: Number(t1.toFixed(3)), sampleAt: Number(((t0 + t1) * 0.5).toFixed(3)) });
  }
}

const pickedScenes = anchors.slice(0, maxScenes);

// 3. Extract macro contact sheet (4x3 grid of 12 timestamps across full video)
const contactPath = path.join(outDir, 'contact_sheet.jpg');
const sheetFps = Math.max(0.05, 12 / Math.max(1, duration));
spawnSync('ffmpeg', [
  '-y', '-hide_banner', '-loglevel', 'error',
  '-i', inputPath,
  '-vf', `fps=${sheetFps.toFixed(5)},scale=320:-2,tile=4x3`,
  '-frames:v', '1', '-q:v', '3',
  contactPath,
], { windowsHide: true });

// 4. Extract crisp hero keyframes for each detected scene
const extractedKeyframes = [];
for (const sc of pickedScenes) {
  const fname = `scene_${String(sc.scene).padStart(2, '0')}_t${sc.sampleAt.toFixed(2)}s.png`;
  const fpath = path.join(keyDir, fname);
  spawnSync('ffmpeg', [
    '-y', '-hide_banner', '-loglevel', 'error',
    '-ss', String(sc.sampleAt), '-i', inputPath,
    '-frames:v', '1',
    fpath,
  ], { windowsHide: true });
  extractedKeyframes.push({ ...sc, file: fpath });
}

// 5. Extract 5-frame horizontal transition burst strips around up to 4 cuts (to measure motion blur & easing!)
const extractedTransitions = [];
const sampleCuts = cutTimes.slice(0, 4);
const dtFrame = 1 / Math.max(15, fps);
for (let i = 0; i < sampleCuts.length; i++) {
  const ct = sampleCuts[i];
  const tStart = Math.max(0, ct - dtFrame * 2.5);
  const fpath = path.join(transDir, `trans_${String(i + 1).padStart(2, '0')}_t${ct.toFixed(2)}s.jpg`);
  spawnSync('ffmpeg', [
    '-y', '-hide_banner', '-loglevel', 'error',
    '-ss', tStart.toFixed(4), '-i', inputPath,
    '-vf', 'scale=270:-2,tile=5x1',
    '-frames:v', '1', '-q:v', '3',
    fpath,
  ], { windowsHide: true });
  extractedTransitions.push({ cutTime: ct, file: fpath });
}

const avgShotSec = cutTimes.length > 0 ? Number((duration / (cutTimes.length + 1)).toFixed(2)) : Number(duration.toFixed(2));
const summary = {
  input: inputPath,
  video: {
    width: v?.width,
    height: v?.height,
    aspect: v?.width && v?.height ? `${v.width}:${v.height}` : 'unknown',
    fps: Number(fps.toFixed(2)),
    codec: v?.codec_name,
    pixFmt: v?.pix_fmt,
    colorSpace: v?.color_space || 'unspecified',
    durationSec: Number(duration.toFixed(3)),
  },
  audio: a ? { codec: a.codec_name, sampleRate: Number(a.sample_rate), channels: a.channels } : null,
  pacing: {
    detectedCutCount: cutTimes.length,
    avgShotDurationSec: avgShotSec,
    cutTimes,
  },
  outputs: {
    contactSheet: contactPath,
    keyframes: extractedKeyframes,
    transitionStrips: extractedTransitions,
  },
};

const reportPath = path.join(outDir, 'reference_probe.json');
await fs.writeFile(reportPath, JSON.stringify(summary, null, 2));
console.log('=== REFERENCE FORENSIC ANALYSIS COMPLETE ===');
console.log(JSON.stringify({
  reportPath,
  resolution: `${summary.video.width}x${summary.video.height}`,
  fps: summary.video.fps,
  durationSec: summary.video.durationSec,
  detectedCuts: cutTimes.length,
  avgShotDurationSec: avgShotSec,
  contactSheet: contactPath,
  keyframesCount: extractedKeyframes.length,
  transitionStripsCount: extractedTransitions.length,
}, null, 2));
