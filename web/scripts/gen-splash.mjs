/* [INPUT]: 本机 Google Chrome（可用 NL_CHROME 覆盖）与 web/index.html 的启动画面配色、品牌标记；Node 22+ 内置 fetch/WebSocket
 * [OUTPUT]: 生成 web/public/splash/ 下各 iPhone 尺寸的浅色/深色启动图，并把 apple-touch-startup-image 链接块写回 web/index.html 的标记区间
 * [POS]: web/scripts/gen-splash.mjs 的离线资产生成脚本；启动图与 index.html 内联启动画面（.nl-splash）保持同一视觉
 * [PROTOCOL]: 变更尺寸列表或启动画面样式时运行 `node scripts/gen-splash.mjs`，然后检查 web/public/splash/ 与 web/index.html
 */
import { spawn } from 'node:child_process'
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import path from 'node:path'
import net from 'node:net'
import { fileURLToPath } from 'node:url'

const WEB_DIR = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const CHROME = process.env.NL_CHROME ?? '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const SPLASH_DIR = path.join(WEB_DIR, 'public', 'splash')
const INDEX_HTML = path.join(WEB_DIR, 'index.html')
const START_MARK = '<!-- apple-touch-startup-image -->'
const END_MARK = '<!-- /apple-touch-startup-image -->'

/** CSS 像素尺寸与像素倍率；输出文件名按物理像素命名。 */
const DEVICES = [
  { width: 375, height: 667, dpr: 2 }, // iPhone SE 2/3
  { width: 375, height: 812, dpr: 3 }, // iPhone X/XS/11 Pro/12/13 mini
  { width: 390, height: 844, dpr: 3 }, // iPhone 12/13/14/15/16e
  { width: 393, height: 852, dpr: 3 }, // iPhone 14 Pro/15/16/17
  { width: 402, height: 874, dpr: 3 }, // iPhone 16 Pro/17 Pro
  { width: 414, height: 736, dpr: 3 }, // iPhone 8 Plus
  { width: 414, height: 896, dpr: 2 }, // iPhone XR/11
  { width: 414, height: 896, dpr: 3 }, // iPhone XS Max/11 Pro Max
  { width: 420, height: 912, dpr: 3 }, // iPhone Air
  { width: 428, height: 926, dpr: 3 }, // iPhone 12/13 Pro Max/14 Plus
  { width: 430, height: 932, dpr: 3 }, // iPhone 14/15/16 Plus
  { width: 440, height: 956, dpr: 3 } // iPhone 16/17 Pro Max
]

const THEMES = {
  light: { canvas: '#fbf9f6', text: '#1a1613', muted: '#5e554c', brand: '#3a8a64' },
  dark: { canvas: '#141210', text: '#f3ede5', muted: '#aba196', brand: '#79b896' }
}

function splashHtml(theme) {
  return `<!doctype html>
<html lang="zh-CN" style="background:${theme.canvas}">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, viewport-fit=cover" />
<style>
  html, body { margin: 0; height: 100%; background: ${theme.canvas}; }
  .nl-splash {
    box-sizing: border-box;
    height: 100vh;
    display: flex; flex-direction: column; align-items: center; justify-content: center;
    gap: 12px;
    padding: 32px 28px calc(32px + env(safe-area-inset-bottom, 0px));
    background: ${theme.canvas}; color: ${theme.text};
    text-align: center;
    font-family: -apple-system, BlinkMacSystemFont, 'SF Pro Text', 'PingFang SC', 'Hiragino Sans GB', sans-serif;
  }
  .nl-splash__mark { width: 44px; height: 44px; color: ${theme.brand}; }
  .nl-splash__title {
    margin: 6px 0 0;
    font-family: 'Songti SC', 'Noto Serif SC', 'Source Han Serif SC', Georgia, serif;
    font-size: 26px; font-weight: 700; line-height: 1.2;
  }
  .nl-splash__text { margin: 0; max-width: 32ch; color: ${theme.muted}; font-size: 14px; line-height: 1.6; }
</style>
</head>
<body>
  <div class="nl-splash" role="status">
    <svg class="nl-splash__mark" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d="M5.2 18.8C3.6 13 6.2 6.2 13.2 4.4c2.4-.6 4.8-.5 6.4 0 .5 1.6.6 4 0 6.4-1.8 7-8.6 9.6-14.4 8Z" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
      <path d="M4 20 7.2 16.8" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
      <circle cx="12.6" cy="11.6" r="3.4" stroke="currentColor" stroke-width="1.55" />
      <circle cx="16.2" cy="8" r="1.15" fill="currentColor" />
    </svg>
    <p class="nl-splash__title">食鉴</p>
    <p class="nl-splash__text">正在打开你的饮食手账…</p>
  </div>
</body>
</html>`
}

function freePort() {
  return new Promise((resolve, reject) => {
    const srv = net.createServer()
    srv.listen(0, '127.0.0.1', () => {
      const { port } = srv.address()
      srv.close(() => resolve(port))
    })
    srv.on('error', reject)
  })
}

async function waitHttp(url) {
  for (let i = 0; i < 80; i++) {
    try {
      const res = await fetch(url)
      if (res.ok) return
    } catch {}
    await new Promise((r) => setTimeout(r, 200))
  }
  throw new Error('Chrome CDP 未就绪：' + url)
}

async function main() {
  mkdirSync(SPLASH_DIR, { recursive: true })
  const cdpPort = await freePort()
  const profile = mkdtempSync(path.join(tmpdir(), 'nl-splash-'))
  const chrome = spawn(
    CHROME,
    [
      '--headless=new',
      '--disable-gpu',
      '--no-first-run',
      '--disable-extensions',
      `--user-data-dir=${profile}`,
      `--remote-debugging-port=${cdpPort}`,
      'about:blank'
    ],
    { stdio: 'ignore' }
  )
  try {
    await waitHttp(`http://127.0.0.1:${cdpPort}/json/version`)
    const target = await (
      await fetch(`http://127.0.0.1:${cdpPort}/json/new?about:blank`, { method: 'PUT' })
    ).json()
    const ws = new WebSocket(target.webSocketDebuggerUrl)
    await new Promise((resolve, reject) => {
      ws.onopen = resolve
      ws.onerror = reject
    })
    let seq = 0
    const pending = new Map()
    ws.onmessage = (ev) => {
      const msg = JSON.parse(ev.data)
      if (!msg.id) return
      const p = pending.get(msg.id)
      pending.delete(msg.id)
      if (p) p(msg)
    }
    const send = (method, params = {}) =>
      new Promise((resolve, reject) => {
        const id = ++seq
        pending.set(id, (msg) => (msg.error ? reject(new Error(JSON.stringify(msg.error))) : resolve(msg.result)))
        ws.send(JSON.stringify({ id, method, params }))
      })
    await send('Page.enable')
    const { frameTree } = await send('Page.getFrameTree')
    const frameId = frameTree.frame.id

    const links = []
    for (const device of DEVICES) {
      const pxWidth = device.width * device.dpr
      const pxHeight = device.height * device.dpr
      for (const [themeName, theme] of Object.entries(THEMES)) {
        await send('Emulation.setDeviceMetricsOverride', {
          width: device.width,
          height: device.height,
          deviceScaleFactor: device.dpr,
          mobile: true
        })
        await send('Page.setDocumentContent', { frameId, html: splashHtml(theme) })
        // 让字体与布局完成一帧后再截屏。
        await send('Runtime.evaluate', {
          expression: 'new Promise((r) => requestAnimationFrame(() => requestAnimationFrame(r)))',
          awaitPromise: true
        })
        const shot = await send('Page.captureScreenshot', { format: 'png' })
        const bytes = Buffer.from(shot.data, 'base64')
        const suffix = themeName === 'dark' ? '-dark' : ''
        const fileName = `splash-${pxWidth}x${pxHeight}${suffix}.png`
        writeFileSync(path.join(SPLASH_DIR, fileName), bytes)
        const media = `${themeName === 'dark' ? '(prefers-color-scheme: dark) and ' : ''}(device-width: ${device.width}px) and (device-height: ${device.height}px) and (-webkit-device-pixel-ratio: ${device.dpr}) and (orientation: portrait)`
        links.push(`    <link rel="apple-touch-startup-image" href="/splash/${fileName}" media="${media}" />`)
        console.log(`${fileName} ${bytes.length} bytes (${device.width}x${device.height}@${device.dpr})`)
      }
    }
    ws.close()

    const html = readFileSync(INDEX_HTML, 'utf8')
    const start = html.indexOf(START_MARK)
    const end = html.indexOf(END_MARK)
    if (start < 0 || end < 0 || end < start) {
      throw new Error(`index.html 缺少启动图标记区间：${START_MARK} … ${END_MARK}`)
    }
    const next = `${html.slice(0, start + START_MARK.length)}\n${links.join('\n')}\n    ${html.slice(end)}`
    writeFileSync(INDEX_HTML, next)
    console.log(`index.html 已写入 ${links.length} 条 apple-touch-startup-image`)
  } finally {
    chrome.kill('SIGTERM')
    await new Promise((r) => setTimeout(r, 300))
    rmSync(profile, { recursive: true, force: true })
  }
}

main().catch((err) => {
  console.error(err)
  process.exitCode = 1
})
