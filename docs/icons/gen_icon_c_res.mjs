#!/usr/bin/env node
/**
 * gen_icon_c_res.mjs — 把「方案 C：白底徽章 + 三段彩环 + 叶」输出为 Android 各密度图标资源。
 *
 * 方案 C 几何（基准 512 画布，圆心 256,256）：
 *   外白圆半径 R=168；三段彩环画在 r=R-18=150，线宽 14，三等分 120°（间隙 4°）；
 *   中心叶为 vesica piscis，宽 104，高 √3·104。
 *
 * 自适应图标：背景层用纯色 #0F766E（values/colors.xml）；前景层为本脚本生成的
 * 透明底 432×432 画布（108dp@xxxhdpi），白色徽章缩到直径 64dp（安全区 66dp 内）。
 */
import { execFileSync } from 'node:child_process';
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const RES = resolve(HERE, '../../android/app/src/main/res');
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

function leaf(cx, cy, w, fill, stroke = 'none', sw = 0) {
  const r = w;
  const h = (Math.sqrt(3) / 2) * w;
  return `<path d="M ${f(cx)} ${f(cy - h)} A ${f(r)} ${f(r)} 0 0 1 ${f(cx)} ${f(cy + h)} A ${f(r)} ${f(r)} 0 0 1 ${f(cx)} ${f(cy - h)} Z" fill="${fill}" stroke="${stroke}" stroke-width="${sw}"/>`;
}

function arc(cx, cy, r, a1, a2, stroke, sw) {
  const x1 = cx + r * Math.cos(deg(a1));
  const y1 = cy + r * Math.sin(deg(a1));
  const x2 = cx + r * Math.cos(deg(a2));
  const y2 = cy + r * Math.sin(deg(a2));
  const large = ((a2 - a1 + 360) % 360) > 180 ? 1 : 0;
  return `<path d="M ${f(x1)} ${f(y1)} A ${f(r)} ${f(r)} 0 ${large} 1 ${f(x2)} ${f(y2)}" fill="none" stroke="${stroke}" stroke-width="${sw}" stroke-linecap="round"/>`;
}

/** 方案 C 的“白徽章”主体（不含背景），坐标基准 512 */
function badgeC() {
  const cx = 256, cy = 256, R = 168, sw = 14, gap = 4;
  const segs = [
    [-90 + gap / 2, 30 - gap / 2, GREEN],
    [30 + gap / 2, 150 - gap / 2, AMBER],
    [150 + gap / 2, 270 - gap / 2, RED],
  ];
  return `<circle cx="${cx}" cy="${cy}" r="${R}" fill="${WHITE}"/>
  <circle cx="${cx}" cy="${cy}" r="${R - 1}" fill="none" stroke="${TEAL}" stroke-width="2" opacity="0.15"/>
  ${segs.map(([a, b, c]) => arc(cx, cy, R - 18, a, b, c, sw)).join('\n  ')}
  ${leaf(cx, cy, 104, TEAL)}`;
}

function svgFull(round = false) {
  const bg = round
    ? `<circle cx="256" cy="256" r="256" fill="url(#g)"/>`
    : `<rect x="0" y="0" width="512" height="512" rx="112" fill="url(#g)"/>`;
  return `<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512">
  <defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="${TEAL}"/><stop offset="1" stop-color="${TEAL_DK}"/>
  </linearGradient></defs>
  ${bg}
  ${badgeC()}
</svg>`;
}

// 自适应前景：432×432 画布，中心 216；白徽章直径缩到 128px(=64dp@2x? 432/108=4, 32dp半径=128px)
function svgForeground() {
  const k = 128 / 168; // 白圆半径 168 → 128
  return `<svg xmlns="http://www.w3.org/2000/svg" width="432" height="432" viewBox="0 0 432 432">
  <g transform="translate(216,216) scale(${f(k)}) translate(-256,-256)">
    ${badgeC()}
  </g>
</svg>`;
}

const full = svgFull(false);
const round = svgFull(true);
const fg = svgForeground();
for (const [name, content] of [['full', full], ['round', round], ['fg', fg]]) {
  writeFileSync(join(TMP, `c_${name}.svg`), content);
}

const DENS = [
  ['mdpi', 48, 108],
  ['hdpi', 72, 162],
  ['xhdpi', 96, 216],
  ['xxhdpi', 144, 324],
  ['xxxhdpi', 192, 432],
];

const env = { ...process.env, TMPDIR: TMP, MAGICK_TEMPORARY_PATH: TMP };
for (const [d, legacy, fore] of DENS) {
  const dir = join(RES, `mipmap-${d}`);
  mkdirSync(dir, { recursive: true });
  execFileSync('rsvg-convert', ['-w', String(legacy), '-h', String(legacy), '-o', join(dir, 'ic_launcher.png'), join(TMP, 'c_full.svg')], { env });
  execFileSync('rsvg-convert', ['-w', String(legacy), '-h', String(legacy), '-o', join(dir, 'ic_launcher_round.png'), join(TMP, 'c_round.svg')], { env });
  execFileSync('rsvg-convert', ['-w', String(fore), '-h', String(fore), '-o', join(dir, 'ic_launcher_foreground.png'), join(TMP, 'c_fg.svg')], { env });
  console.log('density', d, 'legacy', legacy, 'foreground', fore);
}
console.log('DONE');
