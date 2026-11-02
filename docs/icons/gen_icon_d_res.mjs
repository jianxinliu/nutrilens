#!/usr/bin/env node
/**
 * gen_icon_d_res.mjs — 「方案 D：制图蓝图线稿」输出 Android 各密度图标资源。
 *
 * 几何（基准 512，圆心 256,256）：
 *   R=150；外圆线宽 11；45° 手柄从 R−10 到 R+62，线宽 13；
 *   叶 vesica 宽 112 线稿 10；内部三段弧 r=R−34=116，线宽 8（绿/琥珀/红）。
 *   辅助线：虚线构造圆 r=R+18=168 与 r=R−16=134；十字轴线 ±200。
 * 深色底：竖向渐变 #0B3B37 → #072C29；线稿白色，辅助线浅青 #6EE7D4。
 */
import { execFileSync } from 'node:child_process';
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const RES = resolve(HERE, '../../android/app/src/main/res');
const TMP = join(HERE, '.tmp');
mkdirSync(TMP, { recursive: true });

const GREEN = '#22C55E';
const AMBER = '#F59E0B';
const RED = '#EF4444';
const WHITE = '#FFFFFF';
const GUIDE = '#6EE7D4';

const f = (n) => Math.round(n * 100) / 100;
const deg = (d) => (d * Math.PI) / 180;

function leaf(cx, cy, w, fill, stroke = 'none', sw = 0) {
  const r = w;
  const h = (Math.sqrt(3) / 2) * w;
  return `<path d="M ${f(cx)} ${f(cy - h)} A ${f(r)} ${f(r)} 0 0 1 ${f(cx)} ${f(cy + h)} A ${f(r)} ${f(r)} 0 0 1 ${f(cx)} ${f(cy - h)} Z" fill="${fill}" stroke="${stroke}" stroke-width="${sw}"/>`;
}
function arc(cx, cy, r, a1, a2, stroke, sw) {
  const x1 = cx + r * Math.cos(deg(a1)), y1 = cy + r * Math.sin(deg(a1));
  const x2 = cx + r * Math.cos(deg(a2)), y2 = cy + r * Math.sin(deg(a2));
  const large = ((a2 - a1 + 360) % 360) > 180 ? 1 : 0;
  return `<path d="M ${f(x1)} ${f(y1)} A ${f(r)} ${f(r)} 0 ${large} 1 ${f(x2)} ${f(y2)}" fill="none" stroke="${stroke}" stroke-width="${sw}" stroke-linecap="round"/>`;
}
function handle(cx, cy, rIn, rOut, sw, color) {
  const a = 45;
  return `<line x1="${f(cx + rIn * Math.cos(deg(a)))}" y1="${f(cy + rIn * Math.sin(deg(a)))}" x2="${f(cx + rOut * Math.cos(deg(a)))}" y2="${f(cy + rOut * Math.sin(deg(a)))}" stroke="${color}" stroke-width="${sw}" stroke-linecap="round"/>`;
}

/** 方案 D 线稿（不含底色） */
function glyphD(cx = 256, cy = 256, R = 150) {
  const dash = 'stroke-dasharray="2 10"';
  return `<g fill="none" stroke="${GUIDE}" stroke-width="3" opacity="0.55">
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

function svgFull(round = false) {
  const bg = round
    ? `<circle cx="256" cy="256" r="256" fill="url(#g)"/>`
    : `<rect x="0" y="0" width="512" height="512" rx="112" fill="url(#g)"/>`;
  return `<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512">
  <defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#0B3B37"/><stop offset="1" stop-color="#072C29"/>
  </linearGradient></defs>
  ${bg}
  ${glyphD()}
</svg>`;
}

// 自适应前景：432×432，内容最大半径 212（手柄末端）缩到安全区半径 132px
function svgForeground() {
  const k = 132 / 212;
  return `<svg xmlns="http://www.w3.org/2000/svg" width="432" height="432" viewBox="0 0 432 432">
  <g transform="translate(216,216) scale(${f(k)}) translate(-256,-256)">
    ${glyphD()}
  </g>
</svg>`;
}

writeFileSync(join(TMP, 'd_full.svg'), svgFull(false));
writeFileSync(join(TMP, 'd_round.svg'), svgFull(true));
writeFileSync(join(TMP, 'd_fg.svg'), svgForeground());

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
  execFileSync('rsvg-convert', ['-w', String(legacy), '-h', String(legacy), '-o', join(dir, 'ic_launcher.png'), join(TMP, 'd_full.svg')], { env });
  execFileSync('rsvg-convert', ['-w', String(legacy), '-h', String(legacy), '-o', join(dir, 'ic_launcher_round.png'), join(TMP, 'd_round.svg')], { env });
  execFileSync('rsvg-convert', ['-w', String(fore), '-h', String(fore), '-o', join(dir, 'ic_launcher_foreground.png'), join(TMP, 'd_fg.svg')], { env });
  console.log('density', d);
}
console.log('DONE');
