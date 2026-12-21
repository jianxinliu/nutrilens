/* [INPUT]: 依赖 Node 22+（内置 fetch/WebSocket）、本机 Chrome 与已启动的 `pnpm preview` 静态站点 */
/* [OUTPUT]: 运行 390×844 移动视口的逐页 CDP 冒烟检查并输出 JSON 报告；失败时以非零码退出 */
/* [POS]: web/scripts 下的本地浏览器冒烟脚本；验证 AppShell 路由、页面挂载、PWA manifest 与 Service Worker */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

// 本地浏览器冒烟：
//   终端 A：cd web && pnpm build && pnpm preview --port 4180
//   终端 B：cd web && pnpm smoke
// 可用环境变量覆盖：NL_BASE_URL、NL_CHROME、NL_CDP_PORT、NL_CHROME_FLAGS（自签 HTTPS 下传 --ignore-certificate-errors）。
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import net from 'node:net'
import os from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const BASE_URL = process.env.NL_BASE_URL ?? 'http://127.0.0.1:4180/'
const CHROME_FLAGS = (process.env.NL_CHROME_FLAGS ?? '').trim().split(/\s+/).filter(Boolean)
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
let downloadDir = null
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
  downloadDir = fs.mkdtempSync(path.join(os.tmpdir(), 'nl-smoke-dl-'))
  chrome = spawn(
    CHROME,
    [
      '--headless=new',
      '--disable-gpu',
      '--no-first-run',
      '--no-default-browser-check',
      '--disable-extensions',
      ...CHROME_FLAGS,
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
      const timer = setTimeout(() => {
        if (!pending.has(id)) return
        pending.delete(id)
        reject(new Error(`CDP ${method} 超时（45 秒）`))
      }, 45000)
      pending.set(id, {
        resolve: (value) => { clearTimeout(timer); resolve(value) },
        reject: (error) => { clearTimeout(timer); reject(error) },
      })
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
        .filter((e) => e.getClientRects().length > 0 && !e.disabled && !e.closest('[aria-hidden="true"]'));
      const matches = els.filter((e) => ${exact ? `norm(e) === ${JSON.stringify(text)}` : `norm(e).includes(${JSON.stringify(text)})`});
      // 取命中项中位于最上层、该点实际可点的那个：弹层打开时，底下的同名记录行仍然可见，不应被点到。
      const onTop = (e) => {
        const r = e.getBoundingClientRect();
        const x = r.left + r.width / 2;
        const y = r.top + r.height / 2;
        if (x < 0 || y < 0 || x > window.innerWidth || y > window.innerHeight) return false;
        const hit = document.elementFromPoint(x, y);
        return !!hit && (hit === e || e.contains(hit));
      };
      const el = matches.find(onTop) ?? matches[0];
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
    // 该版本 Chrome 无头模式把 CDP 的 Escape 同时当成浏览器帮助快捷键，额外打开 chrome://settings/help 并抢走前台；
    // 前台页被切到后台后后续触摸/按键都不再派发，这里关掉帮助页并把应用页拉回前台。
    try {
      const pages = await (await fetch(`${CDP}/json/list`)).json()
      for (const page of pages) {
        if (page.type === 'page' && page.url.startsWith('chrome://settings')) {
          await fetch(`${CDP}/json/close/${page.id}`)
        }
      }
    } catch {
      // 关不掉时由后续断言或超时暴露。
    }
    await send('Page.bringToFront')
    await sleep(150)
  }
  const clickTab = async (tab, expect) => {
    await clickOrFail(tab, true)
    await waitFor(async () => (await bodyText()).includes(expect), `tab ${tab} → ${expect}`)
    await sleep(400)
  }
  const touchTap = async (x, y) => {
    await send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y }] })
    await sleep(45)
    await send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
  }
  const swipeHistoryRow = async () => {
    const point = await evaluate(`(() => {
      const row = document.querySelector('.history-row')
      if (!row) return null
      row.scrollIntoView({ block: 'center' })
      const r = row.getBoundingClientRect()
      return { x: r.left + r.width * 0.7, y: r.top + r.height / 2 }
    })()`)
    if (!point) fail('记录页缺少可操作的记录行')
    await sleep(80)
    await send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x: point.x, y: point.y }] })
    for (let i = 1; i <= 6; i += 1) {
      await send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: point.x - i * 22, y: point.y }] })
      await sleep(20)
    }
    await send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
    await sleep(300)
  }
  const fillTextarea = async (placeholderPart, text) => {
    const ok = await evaluate(`(() => {
      const ta = [...document.querySelectorAll('textarea, input[type="text"]')].find((e) => {
        const r = e.getClientRects().length > 0 && (e.getAttribute('placeholder') || '').includes(${JSON.stringify(placeholderPart)});
        return r;
      });
      if (!ta) return false;
      const proto = ta.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
      const setter = Object.getOwnPropertyDescriptor(proto, 'value').set;
      setter.call(ta, ${JSON.stringify(text)});
      ta.dispatchEvent(new Event('input', { bubbles: true }));
      return true;
    })()`)
    if (!ok) fail(`找不到输入框「${placeholderPart}」`)
  }
  const waitForZip = async (dir, tries = 40) => {
    for (let i = 0; i < tries; i += 1) {
      const names = fs.readdirSync(dir)
      const zip = names.find((name) => name.endsWith('.zip'))
      // 只等这个 zip 写完：Chrome 会把无关的组件下载也落进同一目录，不能见 .crdownload 就停。
      const partial = zip !== undefined && names.includes(`${zip}.crdownload`)
      if (zip && !partial) {
        const file = path.join(dir, zip)
        const size = fs.statSync(file).size
        if (size > 0) return { path: file, name: zip, size }
      }
      await sleep(500)
    }
    fail('等待备份 zip 下载超时')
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

  const seedProductHistory = async () => {
    const ok = await evaluate(`(async () => {
      const open = () => new Promise((resolve, reject) => {
        const req = indexedDB.open('nutrilens');
        req.onsuccess = () => resolve(req.result);
        req.onerror = () => reject(req.error);
      });
      const db = await open();
      try {
        return await new Promise((resolve, reject) => {
          const tx = db.transaction('snapshots', 'readwrite');
          const store = tx.objectStore('snapshots');
          const get = store.get('main');
          get.onerror = () => reject(get.error);
          get.onsuccess = () => {
            const snap = get.result;
            if (!snap || !snap.tables || !Array.isArray(snap.tables.history)) { reject(new Error('快照缺失')); return; }
            const rawText = JSON.stringify({
              product: { name: '每日坚果混合装', manufacturer: '食鉴示例', standardCode: '', netContent: '25克', shelfLife: '', storage: '' },
              nutritionText: ['营养成分表', '项目 每100g NRV%', '能量 2140kJ 26%', '蛋白质 18.0g 30%', '脂肪 42.0g 70%', '饱和脂肪 6.0g 30%', '碳水化合物 30.0g 10%', '钠 320mg 16%'].join(String.fromCharCode(10)),
              ingredientsRaw: '核桃仁、扁桃仁、腰果、蔓越莓干',
              review: ''
            });
            snap.tables.history.push({ id: snap.sequences.history, createdAt: Date.now() - 60000, title: '每日坚果混合装', rawText, verdictLevel: 'warn', verdictTitle: '适量就好', verdictSummary: '示例商品记录', energyKJ: 2140, sodiumMg: 320, sugarG: 0, imagePath: null, kind: 'product', subtitle: '', isSample: false, source: 'text' });
            snap.sequences.history = snap.sequences.history + 1;
            snap.savedAt = Date.now();
            store.put(snap, 'main');
            tx.oncomplete = () => resolve(true);
            tx.onerror = () => reject(tx.error);
            tx.onabort = () => reject(tx.error || new Error('事务中止'));
          };
        });
      } finally { db.close(); }
    })()`)
    if (ok !== true) fail('写入识别记录失败')
  }

  try {
    await send('Page.enable')
    await send('Runtime.enable')
    try {
      await send('Browser.setDownloadBehavior', {
        behavior: 'allow',
        downloadPath: downloadDir,
        eventsEnabled: true,
      })
    } catch {
      await send('Page.setDownloadBehavior', { behavior: 'allow', downloadPath: downloadDir })
    }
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

    // 初次进入饮食页：还没有记录 → 空态引导
    await clickTab('饮食', '记录第一餐')
    await clickTab('首页', '今日膳食结构')

    // 记录 → 示例记录结果页 → 返回
    await clickTab('记录', '扫描档案')
    // 记录页触摸手势：左滑露出「记一餐 / 删除」并走确认；长按菜单抬手后不误关
    await swipeHistoryRow()
    const swipeState = await evaluate("(() => { const row = document.querySelector('.history-row'); const meal = document.querySelector('.history-swipe__action--meal'); return { open: !!document.querySelector('.history-swipe--open'), transform: row ? getComputedStyle(row).transform : '', mealVisible: !!meal && meal.getClientRects().length > 0 } })()")
    if (!swipeState.open || !swipeState.transform.includes('-128') || !swipeState.mealVisible) fail(`记录页左滑未露出操作：${JSON.stringify(swipeState)}`)
    const deletePos = await evaluate("(() => { const b = document.querySelector('.history-swipe__action--delete').getBoundingClientRect(); return { x: b.left + b.width / 2, y: b.top + b.height / 2 } })()")
    await touchTap(deletePos.x, deletePos.y)
    await waitFor(async () => (await bodyText()).includes('删除这条记录？'), '左滑删除确认')
    await clickOrFail('取消')
    await waitFor(async () => !(await bodyText()).includes('删除这条记录？'), '删除确认取消')
    await sleep(150)
    const longPressPoint = await evaluate("(() => { const row = document.querySelector('.history-row'); const r = row.getBoundingClientRect(); return { x: r.left + r.width * 0.45, y: r.top + r.height / 2 } })()")
    await send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x: longPressPoint.x, y: longPressPoint.y }] })
    await sleep(700)
    await send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
    await sleep(300)
    if (!(await evaluate("!!document.querySelector('.history-actions')"))) fail('记录页长按菜单在抬手后被关闭')
    await touchTap(12, 120)
    await waitFor(async () => !(await evaluate("!!document.querySelector('.history-actions')")), '记录页长按菜单关闭')
    // 长按触发后会话会吞掉下一次点击 600ms，等过窗口再点行（真实用户不会连点）。
    await sleep(650)
    await clickOrFail('每日坚果混合装')
    await waitFor(async () => (await bodyText()).includes('重点关注'), '营养成分结果页')
    await sleep(450)
    report.steps.push({ page: '营养结果', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 140) })
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('扫描档案'), '结果页返回记录')
    // 配料表示例记录 → 配料结果页
    await clickOrFail('香辣味薯片（配料表）')
    await waitFor(async () => (await bodyText()).includes('打开食品添加剂百科'), '配料结果页')
    await sleep(450)
    report.steps.push({ page: '配料结果', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 140) })
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('扫描档案'), '配料结果返回记录')
    await clickTab('首页', '今日膳食结构')

    // 无 AI 记餐闭环：注入一条 product 识别记录（仅测试 profile）→ 从识别记录加入 → 确认页 → 保存 → 饮食日页
    await seedProductHistory()
    await send('Page.reload')
    await waitFor(async () => {
      const text = await bodyText()
      return text.includes('今日膳食结构') && !text.includes('正在打开')
    }, '写入识别记录后重新加载')
    await sleep(500)
    // 商品记录 → 商品结果页（未配置 AI 时解读报配置提示，不发网络请求）
    await clickTab('记录', '扫描档案')
    await clickOrFail('每日坚果混合装')
    await waitFor(async () => (await bodyText()).includes('综合判断 · 值不值得买'), '商品结果页')
    await waitFor(async () => (await bodyText()).includes('请先在「我的 → AI 设置」配置模型'), '商品解读未配置提示')
    await sleep(450)
    report.steps.push({ page: '商品结果', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 140) })
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('扫描档案'), '商品结果返回记录')
    await clickTab('首页', '今日膳食结构')
    await clickOrFail('记录一餐')
    await waitFor(async () => (await bodyText()).includes('从识别记录加入'), '记餐菜单')
    await clickOrFail('从识别记录加入')
    await waitFor(async () => (await bodyText()).includes('加入已识别的食品'), '已识别食品列表')
    await sleep(300)
    await clickOrFail('每日坚果混合装')
    await waitFor(async () => (await bodyText()).includes('保存这一餐'), '餐食确认页', 80)
    await sleep(500)
    report.steps.push({ page: '餐食确认', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 160) })
    await clickOrFail('保存这一餐')
    await waitFor(async () => {
      const text = await bodyText()
      return text.includes('今日饮食手账') && !text.includes('保存这一餐')
    }, '保存餐食后到饮食页', 80)
    await sleep(600)
    const savedMealText = (await bodyText()).replace(/\n+/g, ' / ')
    if (!savedMealText.includes('每日坚果混合装')) fail('保存的餐食没有出现在今日时间线')
    report.steps.push({ page: '保存餐食 → 今日饮食', ok: true, preview: savedMealText.slice(0, 160) })

    // 我的：设置与参考页
    await clickTab('我的', '数据与记忆')
    await openSubPage('我的记忆', '记忆功能', '数据与记忆')
    await openSubPage('身体指标', '记一次', '数据与记忆')
    await openSubPage('AI 费用与用量', '估算费用', '数据与记忆')
    await openSubPage('外观', '界面风格', '数据与记忆')
    await openSubPage('关于食鉴', '食鉴 NutriLens', '数据与记忆')
    await clickOrFail('关于食鉴')
    await waitFor(async () => (await bodyText()).includes('食鉴 NutriLens'), '关于食鉴 → 食鉴 NutriLens')
    const installSteps = await evaluate("document.querySelectorAll('.st-install__steps li').length")
    if (installSteps < 2) fail(`关于页缺少主屏安装引导步骤：${JSON.stringify(installSteps)}`)
    report.steps.push({ page: '主屏安装引导', ok: true, preview: `安装步骤 ${installSteps} 条` })
    const aboutBack = await click('返回')
    if (!aboutBack.ok) fail('关于食鉴 页找不到返回按钮')
    await waitFor(async () => (await bodyText()).includes('数据与记忆'), '关于食鉴 → 返回 数据与记忆')
    await sleep(300)
    await openSubPage('AI 设置', '服务商、模型与回答方式', '数据与记忆')

    // 备份：导出 zip 到临时下载目录，再用隐藏 file input 选回导入
    await clickOrFail('导出备份')
    await waitFor(async () => (await bodyText()).includes('全量导出'), '备份导出弹层')
    await sleep(300)
    await clickOrFail('全量导出')
    const exported = await waitForZip(downloadDir)
    if (exported.size < 200) fail(`备份 zip 过小：${exported.size} 字节`)
    await sleep(500)
    const inputHandle = await send('Runtime.evaluate', {
      expression: `document.querySelector('input[type="file"][accept*="zip"]')`,
      returnByValue: false,
    })
    const inputObjectId = inputHandle.result?.objectId
    if (!inputObjectId) fail('找不到备份导入的 file input')
    await send('DOM.setFileInputFiles', { files: [exported.path], objectId: inputObjectId })
    await waitFor(async () => {
      const text = await bodyText()
      return text.includes('已导入：') || text.includes('导入失败')
    }, '备份导入结果', 80)
    const backupText = await bodyText()
    if (backupText.includes('导入失败')) fail(`备份导入失败：${backupText.replace(/\n+/g, ' / ').slice(0, 200)}`)
    const importLine = backupText.split('\n').find((line) => line.includes('已导入：')) ?? '已导入'
    report.backup = { fileName: exported.name, bytes: exported.size, imported: true }
    report.steps.push({ page: '备份导出/导入', ok: true, preview: `zip ${exported.size} 字节 · ${importLine.slice(0, 90)}` })
    await sleep(600)

    // 从首页记一杯水后，日页、周报与流派出现
    await clickTab('首页', '今日膳食结构')
    await clickOrFail('喝一杯')
    await sleep(700)
    await clickTab('饮食', '今日饮食手账')
    // 无记录时入口叫「打开周报」，有记录后变成「查看近 7 天」
    const weekEntry = (await click('打开周报')).ok ? '打开周报' : '查看近 7 天'
    await openSubPage(weekEntry, '近 7 天周报', '今日饮食手账')
    await clickOrFail('饮食模式')
    await waitFor(async () => (await bodyText()).includes('选择模式'), '饮食模式页')
    await sleep(400)
    report.steps.push({ page: '饮食模式', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 140) })
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('今日饮食手账'), '饮食模式返回日页')

    // 首页记餐菜单：文字记餐在未配置 AI 时把错误留在弹窗内、不跳页
    await clickTab('首页', '今日膳食结构')
    await clickOrFail('记录一餐')
    await waitFor(async () => (await bodyText()).includes('从识别记录加入'), '记餐菜单')
    await clickOrFail('文字记录')
    await waitFor(async () => (await bodyText()).includes('文字记录这一餐'), '文字记餐弹窗')
    await fillTextarea('描述食物与大致份量', '一碗米饭')
    await sleep(200)
    await clickOrFail('开始识别')
    await waitFor(async () => (await bodyText()).includes('识别需要 AI 看图'), '文字记餐未配置提示')
    await sleep(300)
    const textMealBody = await bodyText()
    if (!textMealBody.includes('文字记录这一餐')) fail('未配置 AI 时文字记餐弹窗不应关闭')
    if (textMealBody.includes('核对这一餐')) fail('未配置 AI 时不应进入确认页')
    report.steps.push({ page: '文字记餐未配置提示', ok: true, preview: textMealBody.includes('请先到') ? '弹窗内提示去 AI 设置' : textMealBody.slice(0, 100) })
    await clickOrFail('取消')
    await waitFor(async () => !(await bodyText()).includes('文字记录这一餐'), '文字记餐弹窗关闭')
    await pressEscape()
    await waitFor(async () => !(await bodyText()).includes('从识别记录加入'), '记餐菜单关闭')

    // 识别包装页（未配置 AI 也可进入，看配置提示与手动入口）→ 手动输入 → 返回
    await clickTab('首页', '今日膳食结构')
    await clickOrFail('拍照识别包装')
    await waitFor(async () => {
      const text = await bodyText()
      return text.includes('识别包装') && text.includes('手动输入标签文字')
    }, '扫描页')
    await sleep(400)
    report.steps.push({ page: '扫描待机', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 140) })
    await clickOrFail('手动输入标签文字')
    await waitFor(async () => (await bodyText()).includes('手动输入营养成分'), '手动输入页')
    await sleep(400)
    report.steps.push({ page: '手动输入', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 140) })
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('识别包装'), '手动输入返回扫描页')
    // 示例配料走本地解析，生成一条真实配料记录（供后续已配置 AI 时打开 AI 解读）
    await clickOrFail('解析示例配料')
    await waitFor(async () => (await bodyText()).includes('打开食品添加剂百科'), '配料示例结果页')
    await sleep(450)
    report.steps.push({ page: '配料结果（示例解析）', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 140) })
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('识别包装'), '配料示例结果返回扫描页')
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('今日膳食结构'), '扫描页返回首页')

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
    // 刷新或 PWA 被系统重载后回到上次停留的 tab；此处停在「我的 → 外观」，恢复后应落在「我的」。
    await waitFor(async () => {
      const text = await bodyText()
      return text.includes('数据与记忆') && !text.includes('正在打开')
    }, '外观设置刷新后回到「我的」', 96)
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

    // 回首页，后续几次刷新（SW 接管、离线、配置 AI）都会恢复到这个 tab
    await clickTab('首页', '今日膳食结构')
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

    // 临时填入占位 AI 配置（不落真实 Key、不发请求）：拍餐入口才打开
    await evaluate(`(() => {
      localStorage.setItem('ai_provider', 'deepseek');
      localStorage.setItem('ai_base_url', 'https://api.deepseek.com/v1');
      localStorage.setItem('ai_model', 'deepseek-flash');
      localStorage.setItem('ai_api_key', 'sk-smoke-placeholder');
      localStorage.setItem('ai_recognition', 'true');
      return true;
    })()`)
    await send('Page.reload')
    await waitFor(homeReady, '填入占位 AI 配置后加载', 96)
    await clickOrFail('记录一餐')
    await waitFor(async () => (await bodyText()).includes('拍照记录'), '记餐菜单（已配置 AI）')
    await clickOrFail('拍照记录')
    await waitFor(async () => (await bodyText()).includes('拍下这一餐'), '拍餐页')
    await sleep(400)
    report.steps.push({ page: '拍餐页', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 140) })
    // 相册选图：真实 file input 走一遍，验证缩略图出现且「完成识别」可用
    const pickHandle = await send('Runtime.evaluate', {
      expression: `document.querySelector('input[type="file"][aria-label="从相册选择这一餐"]')`,
      returnByValue: false,
    })
    const pickObjectId = pickHandle.result?.objectId
    if (!pickObjectId) fail('拍餐页找不到相册 file input')
    await send('DOM.setFileInputFiles', {
      files: [fileURLToPath(new URL('../public/samples/label_milk.jpg', import.meta.url))],
      objectId: pickObjectId,
    })
    await waitFor(async () => (await evaluate(`document.querySelectorAll('.nl-draft__item').length`)) > 0, '拍餐页选图预览')
    const pickState = await evaluate(`JSON.stringify((() => {
      const items = document.querySelectorAll('.nl-draft__item').length
      const btn = [...document.querySelectorAll('button')].find((b) => (b.textContent || '').includes('完成识别'))
      return { items, enabled: btn ? !btn.disabled : false, label: btn ? btn.textContent.trim() : '' }
    })())`)
    const picked = JSON.parse(pickState)
    if (picked.items < 1 || !picked.enabled) fail(`拍餐页选图后状态异常：${pickState}`)
    report.steps.push({ page: '拍餐相册选图', ok: true, preview: `${picked.label} · 缩略图 ${picked.items}` })
    await clickOrFail('返回')
    await waitFor(homeReady, '拍餐页返回首页', 96)

    // 拦掉 AI 请求后从记录页打开真实配料记录 → 生成 AI 解读：验证 Screen.AI 与失败提示，不真正联网
    await send('Network.setBlockedURLs', { urls: ['*://api.deepseek.com/*'] })
    await clickTab('记录', '扫描档案')
    await clickOrFail('配料表 ·')
    await waitFor(async () => (await bodyText()).includes('生成 AI 解读'), '配料结果页（已配置 AI）')
    await clickOrFail('生成 AI 解读')
    await waitFor(async () => (await bodyText()).includes('AI 配料表解读'), 'AI 解读页')
    await waitFor(async () => {
      const text = await bodyText()
      return text.includes('AI 请求失败') || text.includes('Failed to fetch') || text.includes('请求失败')
    }, 'AI 解读失败提示')
    await sleep(400)
    report.steps.push({ page: 'AI 解读（请求被拦截）', ok: true, preview: (await bodyText()).replace(/\n+/g, ' / ').slice(0, 140) })
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('生成 AI 解读'), 'AI 解读返回配料结果')
    await clickOrFail('返回')
    await waitFor(async () => (await bodyText()).includes('扫描档案'), '配料结果返回记录')
    await send('Network.setBlockedURLs', { urls: [] })

    // 可选：本地模拟 AI（NL_MOCK_AI_URL）验证浏览器端真实 fetch + SSE 流式咨询；不配置时跳过
    const mockAiUrl = (process.env.NL_MOCK_AI_URL ?? '').trim()
    if (mockAiUrl !== '') {
      // 上面停在「记录」tab；先回首页，下面换配置后的刷新才会恢复在首页。
      await clickTab('首页', '今日膳食结构')
      await evaluate(`(() => {
        localStorage.setItem('ai_provider', 'deepseek');
        localStorage.setItem('ai_base_url', ${JSON.stringify(mockAiUrl)});
        localStorage.setItem('ai_model', 'mock-model');
        localStorage.setItem('ai_api_key', 'sk-smoke-placeholder');
        localStorage.setItem('ai_recognition', 'true');
        return true;
      })()`)
      await send('Page.reload')
      await waitFor(homeReady, '切换到本地模拟 AI 后加载', 96)
      await clickTab('咨询', '随时聊聊怎么吃')
      await waitFor(async () => (await bodyText()).includes('随时聊聊怎么吃'), '咨询空态（模拟 AI 已配置）', 96)
      await waitFor(
        async () => await evaluate(`Boolean(document.querySelector('textarea[aria-label="输入咨询内容"]'))`),
        '咨询输入框',
        48,
      )
      await fillTextarea('问问饮食与营养的问题', '晚饭怎么吃更均衡？')
      await clickOrFail('发送')
      await waitFor(async () => (await bodyText()).includes('LOCAL_MOCK_REPLY_OK'), '本地模拟 AI 流式回答', 200)
      await sleep(700)
      const streamedText = await bodyText()
      report.steps.push({
        page: '本地模拟 AI 流式咨询',
        ok: streamedText.includes('LOCAL_MOCK_REPLY_OK'),
        preview: streamedText.replace(/\n+/g, ' / ').slice(-160),
      })
      await waitFor(async () => (await bodyText()).includes('怎么看配料表？'), '模拟回答的追问卡片', 48)
    }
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
      report.offlineReload === true &&
      report.backup?.imported === true
  }
}

function summarize() {
  const lines = report.steps.map((step) => `  ✓ ${step.page}`)
  if (report.steps.length === 0 && report.errors.length === 0) lines.push('  （未完成任何检查）')
  lines.push(`  manifest: ${JSON.stringify(report.manifest)}`)
  lines.push(`  serviceWorker 注册数: ${report.serviceWorker}`)
  lines.push(`  离线刷新仍可用: ${report.offlineReload === true}`)
  lines.push(`  备份导出/导入: ${report.backup ? `${report.backup.fileName}（${report.backup.bytes} 字节）` : '未完成'}`)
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
  if (downloadDir) {
    try {
      fs.rmSync(downloadDir, { recursive: true, force: true })
    } catch {
      // 临时目录留给系统清理。
    }
  }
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
