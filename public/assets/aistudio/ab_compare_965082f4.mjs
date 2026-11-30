#!/usr/bin/env node
// ============================================================================
// SIDE-BY-SIDE [REFERENCE | GENERATED] VISUAL PARITY COMPARATOR
// Stitches a reference frame on the LEFT and your generated frame on the RIGHT
// at matched vertical height so an AI agent or editor can audit visual parity.
//
// Usage:
//   node ab_compare.mjs --ref ./ref.png --gen ./gen.png --out ./ab_compare.jpg
// ============================================================================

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
if (!args.ref || !args.gen) {
  console.error('Usage: node ab_compare.mjs --ref <ref.png> --gen <gen.png> [--out ./ab_compare.jpg] [--height 960]');
  process.exit(1);
}

const refPath = path.resolve(args.ref);
const genPath = path.resolve(args.gen);
const outPath = path.resolve(args.out || './ab_compare.jpg');
const h = Number(args.height || 960);

const filter = [
  `[0:v]scale=-2:${h},pad=iw+12:${h}:0:0:color=#222834[left]`,
  `[1:v]scale=-2:${h}[right]`,
  `[left][right]hstack=inputs=2`,
].join(';');

const res = spawnSync('ffmpeg', [
  '-y', '-hide_banner', '-loglevel', 'error',
  '-i', refPath,
  '-i', genPath,
  '-filter_complex', filter,
  '-frames:v', '1', '-q:v', '2',
  outPath,
], { encoding: 'utf8', windowsHide: true });

if (res.status !== 0) {
  console.error('FFmpeg hstack failed:', res.stderr);
  process.exit(res.status || 1);
}
console.log('Saved side-by-side A/B parity sheet:', outPath);
