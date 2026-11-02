#!/usr/bin/env node
/**
 * gen_icon_v3.mjs — 尺规几何图标 v3（四种方案）
 * 全部尺寸由基准半径 R 推算，关键点落在 16 模数网格上；渲染用 rsvg-convert
 * 以 4x 超采样（2048）再降采样到 512，避免 ImageMagick 内置 SVG 渲染的锯齿/粗糙感。
 *
 * 运行：TMPDIR=.tmp MAGICK_TEMPORARY_PATH=.tmp node gen_icon_v3.mjs
 */
import { execFileSync } from 'node:child_process';
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const OUT = join(HERE, 'v3');
mkdirSync(OUT, { recursive: true });
const TMP = join(HERE, '.tmp');
mkdirSync(TMP, { recursive: true });

const TEAL = '#0F766E';
const TEAL_DK = '#0B5A54';
const GREEN = '#22C55E';
const AMBER = '#F59E0B';
const RED = '#EF4444';
const WHITE = '#FFFFFF';

const f = (n) => Math.round(n * 100) / 100;
const deg = (d) => (d * Math.PI) / 180;

function defs(id) {
  return `<defs>
    <linearGradient id="bg${id}" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="${TEAL}"/>
      <stop offset="1" stop-color="${TEAL_DK}"/>
    </linearGradient>
  </defs>`;
}

function bgRect(id, rx = 112) {
  return `<rect x="0" y="0" width="512" height="512" rx="${rx}" fill="url(#bg${id})"/>`;
}
function bgCircle(id) {
  return `<circle cx="256" cy="256" r="256" fill="url(#bg${id})"/>`;
}

/** 叶（vesica piscis），中心 (cx,cy)，宽 w，高 √3 w */
function leaf(cx, cy, w, fill, stroke = 'none', sw = 0) {
  const r = w;
  const h = (Math.sqrt(3) / 2) * w;
  return `<path d="M ${f(cx)} ${f(cy - h)} A ${f(r)} ${f(r)} 0 0 1 ${f(cx)} ${f(cy + h)} A ${f(r)} ${f(r)} 0 0 1 ${f(cx)} ${f(cy - h)} Z" fill="${fill}" stroke="${stroke}" stroke-width="${sw}"/>`;
}

/** 弧线段 */
function arc(cx, cy, r, a1, a2, stroke, sw) {
  const x1 = cx + r * Math.cos(deg(a1));
  const y1 = cy + r * Math.sin(deg(a1));
  const x2 = cx + r * Math.cos(deg(a2));
  const y2 = cy + r * Math.sin(deg(a2));
  const large = ((a2 - a1 + 360) % 360) > 180 ? 1 : 0;
  return `<path d="M ${f(x1)} ${f(y1)} A ${f(r)} ${f(r)} 0 ${large} 1 ${f(x2)} ${f(y2)}" fill="none" stroke="${stroke}" stroke-width="${sw}" stroke-linecap="round"/>`;
}

/** 手柄：从环外沿 45° 向外 */
function handle(cx, cy, rIn, rOut, sw, color) {
  const a = 45;
  const x1 = cx + rIn * Math.cos(deg(a));
  const y1 = cy + rIn * Math.sin(deg(a));
  const x2 = cx + rOut * Math.cos(deg(a));
  const y2 = cy + rOut * Math.sin(deg(a));
  return `<line x1="${f(x1)}" y1="${f(y1)}" x2="${f(x2)}" y2="${f(y2)}" stroke="${color}" stroke-width="${sw}" stroke-linecap="round"/>`;
}

// ---------------- 方案 A：极简 · 透镜 + 叶 ----------------
function iconA(id) {
  const cx = 250, cy = 250, R = 150;
  return `${defs(id)}${bgRect(id)}
  <g>
    <circle cx="${cx}" cy="${cy}" r="${R}" fill="none" stroke="${WHITE}" stroke-width="26"/>
    ${handle(cx, cy, R - 22, R + 66, 30, WHITE)}
    ${leaf(cx, cy, 116, WHITE)}
  </g>`;
}

// ---------------- 方案 B：三段供能比环 + 叶 ----------------
function iconB(id) {
  const cx = 256, cy = 256, R = 150, sw = 26, gap = 5;
  const segs = [
    [-90 + gap / 2, 30 - gap / 2, GREEN],
    [30 + gap / 2, 150 - gap / 2, AMBER],
    [150 + gap / 2, 270 - gap / 2, RED],
  ];
  return `${defs(id)}${bgRect(id)}
  <g>
    ${segs.map(([a, b, c]) => arc(cx, cy, R, a, b, c, sw)).join('\n    ')}
    ${leaf(cx, cy, 112, WHITE)}
  </g>`;
}

// ---------------- 方案 C：白底徽章 + 彩环 + 叶 ----------------
function iconC(id) {
  const cx = 256, cy = 256, R = 168, sw = 14, gap = 4;
  const segs = [
    [-90 + gap / 2, 30 - gap / 2, GREEN],
    [30 + gap / 2, 150 - gap / 2, AMBER],
    [150 + gap / 2, 270 - gap / 2, RED],
  ];
  return `${defs(id)}${bgRect(id)}
  <g>
    <circle cx="${cx}" cy="${cy}" r="${R}" fill="${WHITE}"/>
    <circle cx="${cx}" cy="${cy}" r="${R - 1}" fill="none" stroke="${TEAL}" stroke-width="2" opacity="0.15"/>
    ${segs.map(([a, b, c]) => arc(cx, cy, R - 18, a, b, c, sw)).join('\n    ')}
    ${leaf(cx, cy, 104, TEAL)}
  </g>`;
}

// ---------------- 方案 D：制图蓝图（单色线稿） ----------------
function iconD(id) {
  const cx = 256, cy = 256, R = 150;
  const dash = 'stroke-dasharray="2 10"';
  return `<defs>
    <linearGradient id="bg${id}" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="#0B3B37"/><stop offset="1" stop-color="#072C29"/>
    </linearGradient>
  </defs>${bgRect(id)}
  <g fill="none" stroke="#6EE7D4" stroke-width="3" opacity="0.55">
    <circle cx="${cx}" cy="${cy}" r="${R + 18}" ${dash}/>
    <circle cx="${cx}" cy="${cy}" r="${R - 16}" ${dash}/>
    <line x1="${cx - 200}" y1="${cy}" x2="${cx + 200}" y2="${cy}" ${dash}/>
    <line x1="${cx}" y1="${cy - 200}" x2="${cx}" y2="${cy + 200}" ${dash}/>
  </g>
  <g fill="none" stroke="${WHITE}" stroke-linecap="round">
    <circle cx="${cx}" cy="${cy}" r="${R}" stroke-width="11"/>
    ${handle(cx, cy, R - 10, R + 62, 13, WHITE)}
    ${leaf(cx, cy, 112, 'none', WHITE, 10)}
    ${arc(cx, cy, R - 34, -88, -2, GREEN, 8)}
    ${arc(cx, cy, R - 34, 32, 118, AMBER, 8)}
    ${arc(cx, cy, R - 34, 152, 238, RED, 8)}
  </g>`;
}

const variants = [
  ['A_lens_min', iconA],
  ['B_ring_leaf', iconB],
  ['C_badge_leaf', iconC],
  ['D_blueprint', iconD],
];

for (const [name, fn] of variants) {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512">${fn(1)}</svg>`;
  writeFileSync(join(OUT, `icon_${name}.svg`), svg);
  const big = join(TMP, `${name}_2048.png`);
  // 圆角方底
  execFileSync('rsvg-convert', ['-w', '2048', '-h', '2048', '-o', big, join(OUT, `icon_${name}.svg`)], {
    env: { ...process.env, TMPDIR: TMP, MAGICK_TEMPORARY_PATH: TMP },
  });
  execFileSync('convert', [big, '-resize', '512x512', join(OUT, `icon_${name}.png`)], {
    env: { ...process.env, TMPDIR: TMP, MAGICK_TEMPORARY_PATH: TMP },
  });
  // 圆形底版本（用于圆形启动器预览）
  const svgRound = `<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512"><defs><clipPath id="c"><circle cx="256" cy="256" r="256"/></clipPath></defs><g clip-path="url(#c)">${fn(1)}</g></svg>`;
  writeFileSync(join(OUT, `icon_${name}_round.svg`), svgRound);
  execFileSync('rsvg-convert', ['-w', '2048', '-h', '2048', '-o', join(TMP, `${name}_r2048.png`), join(OUT, `icon_${name}_round.svg`)], {
    env: { ...process.env, TMPDIR: TMP, MAGICK_TEMPORARY_PATH: TMP },
  });
  execFileSync('convert', [join(TMP, `${name}_r2048.png`), '-resize', '512x512', join(OUT, `icon_${name}_round.png`)], {
    env: { ...process.env, TMPDIR: TMP, MAGICK_TEMPORARY_PATH: TMP },
  });
  console.log('rendered', name);
}
console.log('DONE');
