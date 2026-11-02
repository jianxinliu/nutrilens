/**
 * gen_icon_arch.mjs — 建筑制图 / 尺规作图法启动图标
 * =====================================================
 * 设计方法严格遵循建筑制图（尺规作图，compass & straightedge）而非"目测摆放"：
 *
 *   ① 模数网格：512 画布取 16×16 模数网格（每格 32），所有关键点都落在网格/构造交点。
 *   ② 基准圆（镜片外廓）：圆心 O 为画布中心；半径 R 由外廓余量反推。
 *   ③ 内接正三角形三等分：在基准圆内作正三角形（顶点 -90°,30°,150°），
 *      顶点即把圆周三等分（三段 120° 圆弧）——对应"蛋白质/碳水/脂肪供能比"三段结构。
 *   ④ 尖拱叶（Vesica Piscis）：以 O 左右各移 r/2 为圆心、半径 r 作两圆（哥特尖拱的经典作图法），
 *      两圆相交的透镜形即"叶片/镜片"母题。宽 = r，高 = (√3/2)·2r = √3·r。
 *   ⑤ 45° 手柄：沿正方形对角线方向（45°）由外廓外延，长度取模数整数倍；端头用圆规作半圆。
 *
 * 颜色沿用 App 语义：三段弧 绿(#22C55E)/琥珀(#F59E0B)/红(#EF4444) = 合理/注意/超标。
 *
 * 输出：
 *   - icon_arch.svg / icon_arch.png          512 圆角方底成品预览
 *   - icon_arch_round.svg / _round.png       512 圆形底预览
 *   - icon_arch_blueprint.svg / .png         1024 制图构造蓝图（含辅助线、标注、作图步骤）
 *   - 覆盖 res 下各 mipmap 目录的 ic_launcher / ic_launcher_round / ic_launcher_foreground
 *
 * 运行：TMPDIR=.tmp MAGICK_TEMPORARY_PATH=.tmp node gen_icon_arch.mjs
 */
import { execFileSync } from 'node:child_process';
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const RES = resolve(HERE, '../../android/app/src/main/res');
const OUT = HERE;

// ---------- 以基准圆半径 R = 1 为单位的几何参数（尺规构造比例）----------
const U = {
  ringStroke: 0.15,     // 三段环线宽
  leafR: 0.56,          // vesica 两圆半径（=叶宽）
  leafStroke: 0.085,    // 叶轮廓线宽
  handleStroke: 0.17,   // 手柄线宽
  handleStart: 1.0 + 0.15 / 2 + 0.02, // 手柄起点半径：外廓外缘再留 0.02
  handleLen: 0.46,      // 手柄长度（径向）
  gapDeg: 3.5,          // 三段弧之间的角间隙（°）
  colors: { teal: '#0F766E', green: '#22C55E', amber: '#F59E0B', red: '#EF4444', white: '#FFFFFF' },
};
U.handleEnd = U.handleStart + U.handleLen;
// 最外缘（到圆心）以 R 为单位：手柄末端 + 半线宽
U.extent = U.handleEnd + U.handleStroke / 2;
// 叶片半高（R 为单位）
U.leafH = (Math.sqrt(3) / 2) * U.leafR;

const fmt = (n) => Math.round(n * 100) / 100;
const deg = (d) => (d * Math.PI) / 180;

/** 极坐标点（相对圆心，R 单位 → 像素） */
const polar = (cx, cy, r, aDeg, S) => [cx + r * S * Math.cos(deg(aDeg)), cy + r * S * Math.sin(deg(aDeg))];

function arcPath(cx, cy, rPx, a1, a2) {
  const [x1, y1] = [cx + rPx * Math.cos(deg(a1)), cy + rPx * Math.sin(deg(a1))];
  const [x2, y2] = [cx + rPx * Math.cos(deg(a2)), cy + rPx * Math.sin(deg(a2))];
  const large = ((a2 - a1 + 360) % 360) > 180 ? 1 : 0;
  return `M ${fmt(x1)} ${fmt(y1)} A ${fmt(rPx)} ${fmt(rPx)} 0 ${large} 1 ${fmt(x2)} ${fmt(y2)}`;
}

/** 叶（vesica piscis）路径，圆心 (cx,cy)，S 像素/R */
function leafPath(cx, cy, S) {
  const r = U.leafR * S;
  const h = U.leafH * S;
  // 右弧：圆心在左(-r/2,0)；左弧：圆心在右(+r/2,0)
  return `M ${fmt(cx)} ${fmt(cy - h)} ` +
    `A ${fmt(r)} ${fmt(r)} 0 0 1 ${fmt(cx)} ${fmt(cy + h)} ` +
    `A ${fmt(r)} ${fmt(r)} 0 0 1 ${fmt(cx)} ${fmt(cy - h)} Z`;
}

/** 成品 glyph（不含背景）。坐标单位=R 的 S 倍 */
function glyph(cx, cy, S) {
  const R = S;
  const rs = U.ringStroke * S;
  const hs = U.handleStroke * S;
  const ls = U.leafStroke * S;
  const g = U.gapDeg;
  // 手柄：45° 方向
  const [sx, sy] = polar(cx, cy, U.handleStart, 45, S);
  const [ex, ey] = polar(cx, cy, U.handleEnd, 45, S);
  const seg = (a1, a2, color) =>
    `<path d="${arcPath(cx, cy, R, a1 + g, a2 - g)}" fill="none" stroke="${color}" stroke-width="${fmt(rs)}" stroke-linecap="round"/>`;
  return `
  <g>
    <line x1="${fmt(sx)}" y1="${fmt(sy)}" x2="${fmt(ex)}" y2="${fmt(ey)}" stroke="${U.colors.white}" stroke-width="${fmt(hs)}" stroke-linecap="round"/>
    ${seg(-90, 30, U.colors.green)}
    ${seg(30, 150, U.colors.amber)}
    ${seg(150, 270, U.colors.red)}
    <path d="${leafPath(cx, cy, S)}" fill="none" stroke="${U.colors.white}" stroke-width="${fmt(ls)}" stroke-linejoin="round"/>
  </g>`;
}

function bgEl(size, kind) {
  if (kind === 'rounded') return `<rect x="0" y="0" width="${size}" height="${size}" rx="${fmt(size * 0.22)}" fill="${U.colors.teal}"/>`;
  if (kind === 'circle') return `<circle cx="${size / 2}" cy="${size / 2}" r="${size / 2}" fill="${U.colors.teal}"/>`;
  return '';
}

/** 计算使 glyph 恰好留 margin 的 S（像素/R） */
function fitScale(size, margin) {
  return (size / 2 - margin) / U.extent;
}

function iconSvg({ size, bg, margin = 0.075 }) {
  const S = fitScale(size, size * margin);
  const c = size / 2;
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 ${size} ${size}">
  ${bgEl(size, bg)}${glyph(c, c, S)}
</svg>`;
}

// ---------- 制图蓝图（construction sheet, 1024）----------
function blueprint(size = 1024) {
  const c = size / 2;
  const margin = size * 0.1;
  const S = fitScale(size, margin);
  const R = S;
  const grid = Array.from({ length: 17 }, (_, i) => {
    const p = fmt((size / 16) * i);
    return `<line x1="${p}" y1="0" x2="${p}" y2="${size}" stroke="#E2E8F0" stroke-width="1"/>` +
      `<line x1="0" y1="${p}" x2="${size}" y2="${p}" stroke="#E2E8F0" stroke-width="1"/>`;
  }).join('');
  // 内接正三角形三顶点 (-90,30,150)
  const tri = [-90, 30, 150].map((a) => polar(c, c, 1, a, S));
  const triPath = `M ${fmt(tri[0][0])} ${fmt(tri[0][1])} L ${fmt(tri[1][0])} ${fmt(tri[1][1])} L ${fmt(tri[2][0])} ${fmt(tri[2][1])} Z`;
  // vesica 构造双圆
  const rvPx = U.leafR * S;
  const cL = c - (U.leafR / 2) * S;
  const cR = c + (U.leafR / 2) * S;
  // 手柄 45° 对角线（贯穿圆心到末端）
  const [hx, hy] = polar(c, c, U.handleEnd, 45, S);
  const label = (x, y, t, anchor = 'start') =>
    `<text x="${fmt(x)}" y="${fmt(y)}" font-family="Consolas,'DejaVu Sans Mono',monospace" font-size="${fmt(size * 0.017)}" fill="#1E3A8A" text-anchor="${anchor}">${t}</text>`;
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 ${size} ${size}">
  <rect x="0" y="0" width="${size}" height="${size}" fill="#FFFFFF"/>
  ${grid}
  <text x="${fmt(size * 0.03)}" y="${fmt(size * 0.045)}" font-family="monospace" font-size="${fmt(size * 0.024)}" fill="#0F172A" font-weight="bold">食鉴 / NutriLens — 图标尺规作图纸（16×16 模数网格）</text>
  <!-- ① 基准圆 -->
  <circle cx="${c}" cy="${c}" r="${R}" fill="none" stroke="#2563EB" stroke-width="2"/>
  <!-- ② 内接正三角形（三等分）-->
  <path d="${triPath}" fill="none" stroke="#7C3AED" stroke-width="1.6" stroke-dasharray="7 5"/>
  <!-- ③ vesica 双圆 -->
  <circle cx="${fmt(cL)}" cy="${c}" r="${fmt(rvPx)}" fill="none" stroke="#DB2777" stroke-width="1.4" stroke-dasharray="4 4"/>
  <circle cx="${fmt(cR)}" cy="${c}" r="${fmt(rvPx)}" fill="none" stroke="#DB2777" stroke-width="1.4" stroke-dasharray="4 4"/>
  <path d="${leafPath(c, c, S)}" fill="none" stroke="#DB2777" stroke-width="2"/>
  <!-- ④ 45° 手柄轴 -->
  <line x1="${c}" y1="${c}" x2="${fmt(hx)}" y2="${fmt(hy)}" stroke="#059669" stroke-width="1.6" stroke-dasharray="10 4 2 4"/>
  <circle cx="${c}" cy="${c}" r="3" fill="#0F172A"/>
  <!-- 三段弧位置（淡色示意）-->
  <path d="${arcPath(c, c, R, -90 + U.gapDeg, 30 - U.gapDeg)}" fill="none" stroke="#22C55E" stroke-width="${fmt(U.ringStroke * S)}" opacity="0.25" stroke-linecap="round"/>
  <path d="${arcPath(c, c, R, 30 + U.gapDeg, 150 - U.gapDeg)}" fill="none" stroke="#F59E0B" stroke-width="${fmt(U.ringStroke * S)}" opacity="0.25" stroke-linecap="round"/>
  <path d="${arcPath(c, c, R, 150 + U.gapDeg, 270 - U.gapDeg)}" fill="none" stroke="#EF4444" stroke-width="${fmt(U.ringStroke * S)}" opacity="0.25" stroke-linecap="round"/>
  <!-- 标注 -->
  ${label(c + 6, c - R - 10, '① 基准圆 R')}
  ${label(tri[1][0] + 8, tri[1][1] + 26, '② 内接正三角形→120°×3')}
  ${label(cR + 8, c - rvPx - 8, '③ vesica 双圆 (r)')}
  ${label(hx + 10, hy + 10, '④ 45° 手柄')}
  ${label(size * 0.03, size * 0.93, `R=${fmt(R)}px  MODULE=${fmt(size / 16)}px  ring=0.15R  leaf r=0.56R  handle=0.46R`)}
</svg>`;
}

// ---------- 渲染 ----------
function render(svgText, name, px, target) {
  const tmp = join('.tmp', name + '.svg');
  mkdirSync(join(process.cwd(), '.tmp'), { recursive: true });
  writeFileSync(tmp, svgText);
  const out = target || join(OUT, `${name}.png`);
  mkdirSync(dirname(out), { recursive: true });
  execFileSync('convert', ['-background', 'none', '-density', '220', tmp, '-resize', `${px}x${px}`, out], { stdio: 'inherit' });
  return out;
}

// 1) 成品预览
const prev = iconSvg({ size: 512, bg: 'rounded' });
writeFileSync(join(OUT, 'icon_arch.svg'), prev);
render(prev, 'icon_arch', 512);
const prevR = iconSvg({ size: 512, bg: 'circle' });
writeFileSync(join(OUT, 'icon_arch_round.svg'), prevR);
render(prevR, 'icon_arch_round', 512);

// 2) 制图蓝图
const bp = blueprint(1024);
writeFileSync(join(OUT, 'icon_arch_blueprint.svg'), bp);
render(bp, 'icon_arch_blueprint', 1024);

// 3) 覆盖工程 mipmap（旧版 API<26）与自适应前景
const legacy = [['mipmap-mdpi', 48], ['mipmap-hdpi', 72], ['mipmap-xhdpi', 96], ['mipmap-xxhdpi', 144], ['mipmap-xxxhdpi', 192]];
for (const [dir, px] of legacy) {
  render(iconSvg({ size: 512, bg: 'rounded' }), 'ic_launcher', px, join(RES, dir, 'ic_launcher.png'));
  render(iconSvg({ size: 512, bg: 'circle' }), 'ic_launcher_round', px, join(RES, dir, 'ic_launcher_round.png'));
}
// 自适应前景：透明底，glyph 收进 66dp 安全区（108dp 画布的半径 33）
const SAFE = 108, targetR = 33;
const fgS = targetR / U.extent; // 使最外缘恰好 33
const fgSvg = (px) => {
  const s = px / SAFE;
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${px}" height="${px}" viewBox="0 0 ${px} ${px}">${glyph(px / 2, px / 2, fgS * s)}</svg>`;
};
const fgDens = [['mipmap-mdpi', 108], ['mipmap-hdpi', 162], ['mipmap-xhdpi', 216], ['mipmap-xxhdpi', 324], ['mipmap-xxxhdpi', 432]];
for (const [dir, px] of fgDens) {
  render(fgSvg(px), 'ic_launcher_foreground', px, join(RES, dir, 'ic_launcher_foreground.png'));
}

console.log('architectural icon generated →', OUT, 'and', RES);
