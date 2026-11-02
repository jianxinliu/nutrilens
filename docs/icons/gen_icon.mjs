/**
 * gen_icon.mjs — 几何构造启动图标（放大镜 + 三段供能比环）。
 *
 * 设计不是"拍脑袋"，全部由下面的几何参数推导：
 *   画布 512，采用 8px 网格（512/8 = 64 格）。
 *   主体为"放大镜"：一个圆（镜片）+ 一条 45° 手柄（几何上的切线延伸）。
 *   镜片内是一个三等分环（120°×3），对应蛋白质/碳水/脂肪的供能比结构——
 *   这是本 App 的核心概念（供能比是否合理）的可视化。
 * 颜色：镜片白，三段环 绿(#22C55E)/琥珀(#F59E0B)/红(#EF4444)，
 *   分别对应"合理 / 注意 / 超标"，与引擎的 severity 一致。
 *
 * 运行：node gen_icon.mjs   （需要 ImageMagick 的 convert）
 */
import { execFileSync } from 'node:child_process';
import { mkdirSync, writeFileSync, rmSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const ROOT = resolve(HERE, '../../../..'); // nutriscan/android/app/src/main/res 的上两级
const RES = resolve(HERE, '../../android/app/src/main/res');
const OUT = HERE;

// ---- 几何参数（基准坐标系，镜片半径 R=150）----
const G = {
  R: 150,          // 镜片半径
  ringStroke: 26,  // 镜片描边
  triR: 86,        // 内三段环半径（= 0.573 R）
  triStroke: 22,   // 内环描边
  handleLen: 170,  // 手柄长度（x/y 分量各 170 → 45°）
  handleStroke: 34,
  gapDeg: 4,       // 段间夹角
  teal: '#0F766E',
  green: '#22C55E',
  amber: '#F59E0B',
  red: '#EF4444',
  white: '#FFFFFF',
};

const P = (cx, cy, r, deg) => {
  const a = (deg * Math.PI) / 180;
  return [cx + r * Math.cos(a), cy + r * Math.sin(a)];
};
const fmt = (n) => Math.round(n * 100) / 100;

function arcPath(cx, cy, r, a1, a2) {
  const [x1, y1] = P(cx, cy, r, a1);
  const [x2, y2] = P(cx, cy, r, a2);
  const large = ((a2 - a1 + 360) % 360) > 180 ? 1 : 0;
  return `M ${fmt(x1)} ${fmt(y1)} A ${fmt(r)} ${fmt(r)} 0 ${large} 1 ${fmt(x2)} ${fmt(y2)}`;
}

/** 生成"glyph"（镜片 + 手柄 + 三段环）的 SVG 片段，坐标系为 size×size，中心(cx,cy)，整体缩放 k。 */
function glyph(cx, cy, k) {
  const R = G.R * k;
  const rs = G.ringStroke * k;
  const triR = G.triR * k;
  const ts = G.triStroke * k;
  const hl = G.handleLen * k; // 手柄在 x、y 上的分量
  const hs = G.handleStroke * k;
  const g = G.gapDeg;
  // 手柄：从镜片外缘 45° 处出发延伸到 (cx+hl, cy+hl)
  const [hx1, hy1] = P(cx, cy, R * Math.cos(Math.PI / 4) * Math.SQRT2, 45); // 45° 方向、距离 R*... 
  // 更简单：沿 45° 单位向量
  const ux = Math.SQRT1_2, uy = Math.SQRT1_2;
  const sx = cx + R * ux, sy = cy + R * uy;
  const ex = cx + hl, ey = cy + hl;

  const seg = (a1, a2, color) =>
    `<path d="${arcPath(cx, cy, triR, a1, a2)}" fill="none" stroke="${color}" stroke-width="${fmt(ts)}" stroke-linecap="round"/>`;

  return `
  <g>
    <line x1="${fmt(sx)}" y1="${fmt(sy)}" x2="${fmt(ex)}" y2="${fmt(ey)}"
          stroke="${G.white}" stroke-width="${fmt(hs)}" stroke-linecap="round"/>
    <circle cx="${fmt(cx)}" cy="${fmt(cy)}" r="${fmt(R)}"
            fill="none" stroke="${G.white}" stroke-width="${fmt(rs)}"/>
    ${seg(-90 + g, 30 - g, G.green)}
    ${seg(30 + g, 150 - g, G.amber)}
    ${seg(150 + g, 270 - g, G.red)}
  </g>`;
}

function svg({ size, bg, cx, cy, k }) {
  let bgEl = '';
  if (bg === 'rounded') {
    bgEl = `<rect x="0" y="0" width="${size}" height="${size}" rx="${Math.round(size * 0.22)}" fill="${G.teal}"/>`;
  } else if (bg === 'circle') {
    bgEl = `<circle cx="${size / 2}" cy="${size / 2}" r="${size / 2}" fill="${G.teal}"/>`;
  }
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 ${size} ${size}">
  ${bgEl}
  ${glyph(cx, cy, k)}
</svg>`;
}

// ---- 渲染 ----
function render(svgText, name, px) {
  const tmp = join('.tmp', name + '.svg');
  mkdirSync(join(process.cwd(), '.tmp'), { recursive: true });
  writeFileSync(tmp, svgText);
  const out = join(OUT, `${name}.png`);
  // 以 2x 密度渲染再缩放，得到更好的抗锯齿
  execFileSync('convert', ['-background', 'none', '-density', '192', tmp, '-resize', `${px}x${px}`, out], {
    stdio: 'inherit',
  });
  return out;
}

function renderTo(svgText, svgName, px, targetPath) {
  mkdirSync(dirname(targetPath), { recursive: true });
  const tmp = join(process.cwd(), '.tmp', svgName + '.svg');
  mkdirSync(join(process.cwd(), '.tmp'), { recursive: true });
  writeFileSync(tmp, svgText);
  execFileSync('convert', ['-background', 'none', '-density', '192', tmp, '-resize', `${px}x${px}`, targetPath], {
    stdio: 'inherit',
  });
}

// 1) 512 主预览（圆角方底，满幅 glyph）
const fullCenter = 240, fullK = 1.0;
const previewSvg = svg({ size: 512, bg: 'rounded', cx: fullCenter, cy: fullCenter, k: fullK });
writeFileSync(join(OUT, 'icon_lens_geo.svg'), previewSvg);
render(previewSvg, 'icon_lens_geo', 512);
// 圆形变体预览
const roundPreview = svg({ size: 512, bg: 'circle', cx: fullCenter, cy: fullCenter, k: fullK });
writeFileSync(join(OUT, 'icon_lens_geo_round.svg'), roundPreview);
render(roundPreview, 'icon_lens_geo_round', 512);

// 2) 旧版（API<26）mipmap PNG：ic_launcher（圆角方）与 ic_launcher_round（圆）
const legacy = [
  ['mipmap-mdpi', 48],
  ['mipmap-hdpi', 72],
  ['mipmap-xhdpi', 96],
  ['mipmap-xxhdpi', 144],
  ['mipmap-xxxhdpi', 192],
];
for (const [dir, px] of legacy) {
  const svgSq = svg({ size: 512, bg: 'rounded', cx: fullCenter, cy: fullCenter, k: fullK });
  renderTo(svgSq, 'ic_launcher', px, join(RES, dir, 'ic_launcher.png'));
  const svgRd = svg({ size: 512, bg: 'circle', cx: fullCenter, cy: fullCenter, k: fullK });
  renderTo(svgRd, 'ic_launcher_round', px, join(RES, dir, 'ic_launcher_round.png'));
}

// 3) 自适应图标前景（API>=26）：透明底、glyph 收进 66dp 安全区
//    目标：glyph 最外缘半径 ≈ 31（相对 108 画布的安全半径 33，留 2 边距）
//    基准最外缘半径 = handle 末端距离(240.4) + handleStroke/2(17) = 257.4
const SAFE = 108;
const targetR = 31;
const fgK = targetR / (Math.hypot(G.handleLen, G.handleLen) + G.handleStroke / 2);
const fgCenter = SAFE / 2;
const fgSvg = svg({ size: SAFE, bg: 'none', cx: fgCenter, cy: fgCenter, k: fgK });
writeFileSync(join(OUT, 'ic_launcher_foreground.svg'), fgSvg);
const fgDensities = [
  ['mipmap-mdpi', 108],
  ['mipmap-hdpi', 162],
  ['mipmap-xhdpi', 216],
  ['mipmap-xxhdpi', 324],
  ['mipmap-xxxhdpi', 432],
];
for (const [dir, px] of fgDensities) {
  // 以 108 为逻辑尺寸放大到 px
  const s = (px / SAFE);
  const scaled = svg({ size: SAFE * s, bg: 'none', cx: fgCenter * s, cy: fgCenter * s, k: fgK * s });
  renderTo(scaled, 'ic_launcher_foreground', px, join(RES, dir, 'ic_launcher_foreground.png'));
}

console.log('icon generation done →', OUT, 'and', RES);
