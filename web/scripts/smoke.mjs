/* [INPUT]: 依赖 Node 22+（内置 fetch/WebSocket）、本机 Chrome 与已启动的 `pnpm preview` 静态站点 */
/* [OUTPUT]: 运行 390×844 移动视口的逐页 CDP 冒烟检查并输出 JSON 报告；失败时以非零码退出 */
/* [POS]: web/scripts 下的本地浏览器冒烟脚本；验证 AppShell 路由、页面挂载、PWA manifest 与 Service Worker */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

// 本地浏览器冒烟：
//   终端 A：cd web && pnpm build && pnpm preview --port 4180
//   终端 B：cd web && pnpm smoke
// 可用环境变量覆盖：NL_BASE_URL、NL_CHROME、NL_CDP_PORT。
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import net from 'node:net'
import os from 'node:os'
import path from 'node:path'

const BASE_URL = process.env.NL_BASE_URL ?? 'http://127.0.0.1:4180/'
const CHROME = process.env.NL_CHROME ?? '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
// 未指定端口时每次选一个空闲端口，避免连到上一轮未退出的 headless Chrome。
const freePort = () =>
  new Promise((resolve, reject) => {
    const server = net.createServer()
    server.once('error', reject)
    server.listen(0, '127.0.0.1', () => {
      const address = server.address()
      server.close(() => resolve(typeof address === 'object' && address ? address.port : 0))
    })
  })
const requestedPort = Number(process.env.NL_CDP_PORT ?? 0)
const CDP_PORT = requestedPort > 0 ? requestedPort : await freePort()
const CDP = `http://127.0.0.1:${CDP_PORT}`
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))
const bodyTextOrEmpty = async () => (typeof bodyText === 'function' ? bodyText() : '')

const report = { steps: [], errors: [] }
let chrome = null
let profileDir = null
let ws = null
let describeEvents = () => ''

function fail(message) {
  throw new Error(message)
}

async function waitFor(pred, label, tries = 48) {
  for (let i = 0; i < tries; i += 1) {
    try {
      if (await pred()) return
    } catch {
      // 页面切换瞬间 evaluate 可能失败，下一轮再试。
    }
    await sleep(250)
  }
  const body = await bodyTextOrEmpty()
  let pageState = ''
  try {
    pageState = await evaluate("JSON.stringify({href: location.href, root: (document.getElementById('root')?.innerHTML || '').length})")
  } catch {
    // 页面可能正在导航。
  }
  try {
    const shot = await send('Page.captureScreenshot', { format: 'png' })
    fs.writeFileSync('/tmp/nl-smoke-fail.png', Buffer.from(shot.data, 'base64'))
  } catch {
    // 截图失败时不影响错误报告。
  }
  fail(`timeout waiting for ${label}; body=${JSON.stringify(body.replace(/\s+/g, ' ').slice(0, 300))}; page=${pageState}; events=${describeEvents()}`)
}

async function waitForCdp() {
  for (let i = 0; i < 60; i += 1) {
    try {
      const res = await fetch(`${CDP}/json/version`)
      if (res.ok) return
    } catch {
      // 继续等待 Chrome 启动。
    }
    await sleep(250)
  }
  fail(`Chrome CDP 未就绪：${CHROME}（可用 NL_CHROME 指定路径）`)
}

async function assertCdpPortFree() {
  let occupied = false
  try {
    occupied = (await fetch(`${CDP}/json/version`)).ok
  } catch {
    // 连不上即空闲。
  }
  if (occupied) {
    fail(`CDP 端口 ${CDP_PORT} 已被占用（可能是上一次未退出的 headless Chrome）。请先结束该进程或用 NL_CDP_PORT 换一个端口。`)
  }
}

async function stopChrome() {
  if (!chrome) return
  const child = chrome
  chrome = null
  const exited = new Promise((resolve) => child.once('exit', resolve))
  try {
    child.kill('SIGTERM')
  } catch {
    // 进程可能已退出。
  }
  const graceful = await Promise.race([exited.then(() => true), sleep(1500).then(() => false)])
  if (!graceful) {
    try {
      child.kill('SIGKILL')
    } catch {
      // 忽略。
    }
    await Promise.race([exited, sleep(1000)])
  }
}

async function run() {
  await assertCdpPortFree()
  const probe = await fetch(BASE_URL)
  if (!probe.ok) fail(`预览站点不可访问：${BASE_URL}（先运行 pnpm build && pnpm preview --port 4180）`)

  if (!fs.existsSync(CHROME)) fail(`找不到 Chrome：${CHROME}（用 NL_CHROME 指定路径）`)

  profileDir = fs.mkdtempSync(path.join(os.tmpdir(), 'nl-smoke-'))
  chrome = spawn(
    CHROME,
    [
      '--headless=new',
      '--disable-gpu',
      '--no-first-run',
      '--no-default-browser-check',
      '--disable-extensions',
      `--user-data-dir=${profileDir}`,
      `--remote-debugging-port=${CDP_PORT}`,
      '--window-size=390,844',
      'about:blank',
    ],
    { stdio: 'ignore' },
  )
  await waitForCdp()

  const target = await (await fetch(`${CDP}/json/new?${encodeURIComponent(BASE_URL)}`, { method: 'PUT' })).json()
  ws = new WebSocket(target.webSocketDebuggerUrl)
  await new Promise((resolve, reject) => {
    ws.onopen = resolve
    ws.onerror = reject
  })

  let seq = 0
  const pending = new Map()
  const events = []
  let offlineMode = false
  ws.onmessage = (message) => {
    const data = JSON.parse(message.data)
    if (data.id) {
      const call = pending.get(data.id)
      pending.delete(data.id)
      if (data.error) call.reject(new Error(JSON.stringify(data.error)))
      else call.resolve(data.result)
    } else {
      if (offlineMode && (data.method === 'Runtime.consoleAPICalled' || data.method === 'Log.entryAdded')) return
      events.push(data)
    }
  }
  describeEvents = () =>
    events
      .filter((e) => e.method === 'Runtime.exceptionThrown' || e.method === 'Runtime.consoleAPICalled' || e.method === 'Page.frameNavigated' || e.method === 'Page.javascriptDialogOpening' || e.method === 'Inspector.targetCrashed')
      .slice(-6)
      .map((e) => {
        if (e.method === 'Runtime.exceptionThrown') return 'EXC:' + (e.params.exceptionDetails.exception?.description ?? e.params.exceptionDetails.text ?? '').slice(0, 300)
        if (e.method === 'Runtime.consoleAPICalled') return 'CONSOLE:' + e.params.args.map((a) => a.value ?? a.description ?? '').join(' ').slice(0, 300)
        return 'NAV:' + (e.params.frame?.url ?? '')
      })
      .join(' | ')
  const send = (method, params = {}) =>
    new Promise((resolve, reject) => {
      const id = (seq += 1)
      pending.set(id, { resolve, reject })
      ws.send(JSON.stringify({ id, method, params }))
    })
  const evaluate = async (expression) => {
    const result = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true })
    if (result.exceptionDetails) {
      fail(`页面脚本异常：${result.exceptionDetails.exception?.description ?? result.exceptionDetails.text}`)
    }
    return result.result.value
  }
  const bodyText = async () => (await evaluate("(document.body && document.body.innerText) || ''")) || ''
  const click = async (text, exact = false) =>
    evaluate(`(() => {
      const norm = (e) => ((e.getAttribute('aria-label') || '') + ' ' + (e.textContent || '')).replace(/\\s+/g, ' ').trim();
      const els = [...document.querySelectorAll('button, a, [role="button"], [role="tab"], [role="radio"]')]
        .filter((e) => e.getClientRects().length > 0 && !e.disabled);
      const el = els.find((e) => ${exact ? `norm(e) === ${JSON.stringify(text)}` : `norm(e).includes(${JSON.stringify(text)})`});
      if (!el) return { ok: false, candidates: els.map(norm).slice(0, 30) };
      el.scrollIntoView({ block: 'center' });
      el.click();
      return { ok: true, label: norm(el).slice(0, 40) };
    })()`)
  const clickOrFail = async (text, exact = false) => {
    const result = await click(text, exact)
    if (!result.ok) fail(`找不到可点击控件「${text}」：${JSON.stringify(result.candidates)}`)
    return result
  }
  const pressEscape = async () => {
    for (const type of ['keyDown', 'keyUp']) {
      await send('Input.dispatchKeyEvent', {
        type,
        key: 'Escape',
        code: 'Escape',
        windowsVirtualKeyCode: 27,
        nativeVirtualKeyCode: 27,
      })
    }
  }
  const clickTab = async (tab, expect) => {
    await clickOrFail(tab, true)
    await waitFor(async () => (await bodyText()).includes(expect), `tab ${tab} → ${expect}`)
    await sleep(400)
  }
  const openSubPage = async (label, expect, backExpect) => {
    await clickOrFail(label)
    await waitFor(async () => (await bodyText()).includes(expect), `${label} → ${expect}`)
    await sleep(450)
    const text = (await bodyText()).replace(/\n+/g, ' / ')
    report.steps.push({ page: label, ok: true, preview: text.slice(0, 140) })
    const back = await click('返回')
    if (!back.ok) fail(`${label} 页找不到返回按钮`)
    await waitFor(async () => (await bodyText()).includes(backExpect), `${label} → 返回 ${backExpect}`)
    await sleep(300)
  }

  try {
    await send('Page.enable')
    await send('Runtime.enable')
    await send('Log.enable')
    await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 2, mobile: true })
    await send('Emulation.setTouchEmulationEnabled', { enabled: true })

    await waitFor(async () => {
      const text = await bodyText()
      return text.includes('食鉴') && !text.includes('正在打开')
    }, '首页加载')
    await sleep(500)

    // 首页 → 速查；三个参考页入口
    await clickOrFail('速查')
    await waitFor(async () => (await bodyText()).includes('全局速查'), '全局速查')
    await pressEscape()
    await waitFor(async () => !(await bodyText()).includes('全局速查'), '全局速查关闭')
    await openSubPage('添加剂', '添加剂百科', '今日膳食结构')
    await openSubPage('GB 标准', '食品标准百科', '今日膳食结构')
    await openSubPage('升糖 GI', '食物升糖指数', '今日膳食结构')

    // 记录 → 示例记录结果页 → 返回
    await clickTab('记录', '扫描档案')
    await clickOrFail('每日坚果混合装')
    await waitFor(async () => (await bodyText()).includes('重点关注'), '营养成分结果页')
    await sleep(450)
    report.steps.push({ page: '营养结果', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 140) })
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('扫描档案'), '结果页返回记录')
    await clickTab('首页', '今日膳食结构')

    // 我的：设置与参考页
    await clickTab('我的', '数据与记忆')
    await openSubPage('我的记忆', '记忆功能', '数据与记忆')
    await openSubPage('身体指标', '记一次', '数据与记忆')
    await openSubPage('AI 费用与用量', '只统计本机发起的 AI 调用', '数据与记忆')
    await openSubPage('外观', '界面风格', '数据与记忆')
    await openSubPage('关于食鉴', '食鉴 NutriLens', '数据与记忆')
    await openSubPage('AI 设置', '服务商、模型与回答方式', '数据与记忆')

    // 饮食空态（新配置无餐食）+ 记一杯水后出现完整日页、周报与流派
    await clickTab('饮食', '记录第一餐')
    await clickTab('首页', '今日膳食结构')
    await clickOrFail('喝一杯')
    await sleep(700)
    await clickTab('饮食', '今日饮食手账')
    await openSubPage('打开周报', '近 7 天周报', '今日饮食手账')
    await clickOrFail('饮食模式')
    await waitFor(async () => (await bodyText()).includes('选择模式'), '饮食模式页')
    await sleep(400)
    report.steps.push({ page: '饮食模式', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 140) })
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('今日饮食手账'), '饮食模式返回日页')

    // 首页记餐菜单
    await clickTab('首页', '今日膳食结构')
    await clickOrFail('记录一餐')
    await waitFor(async () => (await bodyText()).includes('从识别记录加入'), '记餐菜单')
    await pressEscape()
    await waitFor(async () => !(await bodyText()).includes('从识别记录加入'), '记餐菜单关闭')

    // 咨询空态 → 去配置 AI → 返回
    await clickTab('咨询', '开始营养咨询')
    await openSubPage('去配置 AI', '服务商、模型与回答方式', '开始营养咨询')

    // 外观：切换风格/主题/字号 → 刷新后仍保持 → 恢复默认
    const homeReady = async () => {
      const text = await bodyText()
      return text.includes('今日膳食结构') && !text.includes('正在打开')
    }
    await clickTab('我的', '数据与记忆')
    await clickOrFail('外观')
    await waitFor(async () => (await bodyText()).includes('界面风格'), '外观页')
    await sleep(400)
    await clickOrFail('深色极光玻璃')
    await waitFor(async () => (await evaluate('document.documentElement.dataset.style')) === 'aurora', '风格切换 aurora')
    await clickOrFail('深色', true)
    await waitFor(async () => (await evaluate('document.documentElement.dataset.theme')) === 'dark', '主题切换 dark')
    await clickOrFail('大', true)
    const fontScaleExpr = "getComputedStyle(document.documentElement).getPropertyValue('--font-scale').trim()"
    await waitFor(async () => (await evaluate(fontScaleExpr)) === '1.12', '字号切换 1.12')
    await send('Page.reload')
    await waitFor(homeReady, '外观设置刷新后回到首页', 96)
    const kept = await evaluate(
      "JSON.stringify({style: document.documentElement.dataset.style, theme: document.documentElement.dataset.theme, font: getComputedStyle(document.documentElement).getPropertyValue('--font-scale').trim()})",
    )
    if (kept !== '{"style":"aurora","theme":"dark","font":"1.12"}') fail(`外观设置刷新后未保持：${kept}`)
    report.steps.push({ page: '外观（刷新后保持）', ok: true, preview: kept })
    await clickTab('我的', '数据与记忆')
    await clickOrFail('外观')
    await waitFor(async () => (await bodyText()).includes('界面风格'), '外观页（恢复默认）')
    await sleep(400)
    await clickOrFail('温润液态便当')
    await waitFor(async () => (await evaluate('document.documentElement.dataset.style')) === 'bento', '恢复默认风格')
    await clickOrFail('跟随系统', true)
    await clickOrFail('标准', true)
    await waitFor(async () => (await evaluate(fontScaleExpr)) === '1', '恢复默认字号')
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('数据与记忆'), '外观返回我的')

    report.manifest = await evaluate(`(async () => {
      const link = document.querySelector('link[rel="manifest"]');
      if (!link) return null;
      const m = await (await fetch(link.href)).json();
      return { name: m.name, display: m.display, start_url: m.start_url, icons: (m.icons || []).map((i) => i.sizes) };
    })()`)
    report.serviceWorker = await evaluate(
      'navigator.serviceWorker ? navigator.serviceWorker.getRegistrations().then((rs) => rs.length) : -1',
    )

    // 离线：在线刷新一次让 SW 接管，再断网刷新，应用外壳与本地数据仍可打开
    await send('Page.reload')
    await waitFor(homeReady, '在线刷新让 Service Worker 接管', 96)
    offlineMode = true
    await send('Network.enable')
    await send('Network.emulateNetworkConditions', {
      offline: true,
      latency: 0,
      downloadThroughput: 0,
      uploadThroughput: 0,
    })
    await send('Page.reload')
    await waitFor(homeReady, '离线刷新后应用仍加载', 96)
    report.offlineReload = await evaluate('Boolean(navigator.serviceWorker && navigator.serviceWorker.controller)')
    await send('Network.emulateNetworkConditions', {
      offline: false,
      latency: 0,
      downloadThroughput: -1,
      uploadThroughput: -1,
    })
    offlineMode = false
    await send('Page.reload')
    await waitFor(homeReady, '恢复网络后重新加载', 96)
    report.steps.push({ page: '离线刷新（Service Worker）', ok: report.offlineReload === true, preview: 'offline reload' })
  } finally {
    await sleep(250)
    for (const event of events) {
      if (
        event.method === 'Runtime.exceptionThrown'
      ) {
        report.errors.push({
          type: 'exception',
          text: (event.params.exceptionDetails.exception?.description ?? event.params.exceptionDetails.text ?? '').slice(0, 400),
        })
      }
      if (
        event.method === 'Runtime.consoleAPICalled' &&
        ['error', 'warning'].includes(event.params.type)
      ) {
        report.errors.push({
          type: `console:${event.params.type}`,
          text: event.params.args.map((arg) => arg.value ?? arg.description ?? '').join(' ').slice(0, 400),
        })
      }
      if (event.method === 'Log.entryAdded' && event.params.entry.level === 'error') {
        report.errors.push({ type: 'log', text: event.params.entry.text.slice(0, 400) })
      }
    }
    report.ok =
      report.errors.length === 0 &&
      report.manifest?.display === 'standalone' &&
      report.serviceWorker > 0 &&
      report.offlineReload === true
  }
}

function summarize() {
  const lines = report.steps.map((step) => `  ✓ ${step.page}`)
  if (report.steps.length === 0 && report.errors.length === 0) lines.push('  （未完成任何检查）')
  lines.push(`  manifest: ${JSON.stringify(report.manifest)}`)
  lines.push(`  serviceWorker 注册数: ${report.serviceWorker}`)
  lines.push(`  离线刷新仍可用: ${report.offlineReload === true}`)
  if (report.errors.length > 0) {
    lines.push(`  捕获到 ${report.errors.length} 条错误：`)
    for (const error of report.errors) lines.push(`  ✗ ${error.type}: ${error.text}`)
  }
  return lines.join('\n')
}

try {
  await run()
} catch (error) {
  report.fatal = String(error?.stack ?? error)
} finally {
  try {
    ws?.close()
  } catch {
    // 忽略关闭错误。
  }
  await stopChrome()
  if (profileDir) {
    try {
      fs.rmSync(profileDir, { recursive: true, force: true })
    } catch {
      // 临时目录留给系统清理。
    }
  }
}

console.log(summarize())
console.log(JSON.stringify(report))
process.exit(report.fatal || !report.ok ? 1 : 0)
