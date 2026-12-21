/* [INPUT]: 依赖 Node 22+、本机 openssl 与已构建的 `web/dist/` 目录 */
/* [OUTPUT]: 以 root CA + 服务器证书提供本地 HTTPS 静态站点，并在并行 HTTP 端口上提供 CA 下载与 iPhone 安装说明 */
/* [POS]: web/scripts 下的自用 HTTPS 预览服务器；让 iPhone 主屏 Web App 与 Service Worker 获得可信安全上下文 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

// 本地 HTTPS 预览（自用，不发布）：
//   cd web && pnpm build && pnpm serve:https
// 证书生成在 web/.certs/（已 gitignore）；iPhone 首次需安装并完全信任 ca.crt。
// 环境变量：NL_HTTPS_PORT（默认 4443）、NL_HTTP_PORT（默认 4080）、NL_CERT_DIR、NL_OPENSSL。
import { spawnSync } from 'node:child_process'
import fs from 'node:fs'
import http from 'node:http'
import https from 'node:https'
import os from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const DIST = path.join(ROOT, 'dist')
const CERT_DIR = process.env.NL_CERT_DIR ? path.resolve(process.env.NL_CERT_DIR) : path.join(ROOT, '.certs')
const HTTPS_PORT = Number(process.env.NL_HTTPS_PORT ?? 4443)
const HTTP_PORT = Number(process.env.NL_HTTP_PORT ?? 4080)
const OPENSSL = process.env.NL_OPENSSL ?? '/usr/bin/openssl'

const CA_DAYS = 3650
const SERVER_DAYS = 365
const CA_LABEL = 'NutriLens Local CA'

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.gif': 'image/gif',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2',
  '.txt': 'text/plain; charset=utf-8',
  '.map': 'application/json; charset=utf-8',
}

function lanAddresses() {
  const found = []
  for (const [name, list] of Object.entries(os.networkInterfaces())) {
    // 只取真实局域网网卡：跳过回环、虚拟网桥、VPN/代理 TUN 与无线直连
    if (/^(lo|utun|bridge|awdl|llw|anpi|gif|stf|ap\d)/.test(name)) continue
    for (const item of list ?? []) {
      if (item.family !== 'IPv4' || item.internal) continue
      const [a, b] = item.address.split('.').map(Number)
      if (a === 169 && b === 254) continue
      if (a === 198 && (b === 18 || b === 19)) continue
      if (item.address.endsWith('.0')) continue
      found.push({ name, address: item.address })
    }
  }
  found.sort((x, y) => {
    const xw = x.name === 'en0' ? 0 : 1
    const yw = y.name === 'en0' ? 0 : 1
    return xw - yw || x.address.localeCompare(y.address, 'en', { numeric: true })
  })
  const seen = new Set()
  return found.filter((item) => (seen.has(item.address) ? false : (seen.add(item.address), true)))
}

function runOpenSSL(args, cwd) {
  const result = spawnSync(OPENSSL, args, { cwd, encoding: 'utf8' })
  if (result.error) throw new Error(`无法运行 openssl（${OPENSSL}）：${result.error.message}`)
  if (result.status !== 0) {
    throw new Error(`openssl ${args[0]} 失败：${(result.stderr || result.stdout || '').trim()}`)
  }
}

function ensureCertificates() {
  if (!fs.existsSync(OPENSSL)) {
    throw new Error(`找不到 openssl：${OPENSSL}（用 NL_OPENSSL 指定路径）`)
  }
  const addresses = lanAddresses()
  const ips = addresses.map((item) => item.address)
  const sanEntries = ['DNS:localhost', 'IP:127.0.0.1', ...ips.map((ip) => `IP:${ip}`)]
  const san = sanEntries.join(',')
  fs.mkdirSync(CERT_DIR, { recursive: true, mode: 0o700 })

  const caKey = path.join(CERT_DIR, 'ca.key')
  const caPem = path.join(CERT_DIR, 'ca.pem')
  const serverKey = path.join(CERT_DIR, 'server.key')
  const serverPem = path.join(CERT_DIR, 'server.pem')
  const serverExt = path.join(CERT_DIR, 'server.ext')
  const metaPath = path.join(CERT_DIR, 'meta.json')

  if (!fs.existsSync(caKey) || !fs.existsSync(caPem)) {
    runOpenSSL(
      [
        'req',
        '-x509',
        '-newkey',
        'rsa:2048',
        '-sha256',
        '-days',
        String(CA_DAYS),
        '-nodes',
        '-keyout',
        'ca.key',
        '-out',
        'ca.pem',
        '-subj',
        `/CN=${CA_LABEL}`,
        '-addext',
        'basicConstraints=critical,CA:TRUE',
        '-addext',
        'keyUsage=critical,keyCertSign,cRLSign',
        '-addext',
        'subjectKeyIdentifier=hash',
      ],
      CERT_DIR,
    )
    fs.chmodSync(caKey, 0o600)
    console.log(`已生成本地根证书（首次使用需要在 iPhone 上安装并完全信任）：${caPem}`)
  }

  let previousSan = ''
  try {
    previousSan = JSON.parse(fs.readFileSync(metaPath, 'utf8')).san ?? ''
  } catch {
    /* 首次运行或元数据损坏：重签服务器证书即可 */
  }
  if (previousSan === san && fs.existsSync(serverKey) && fs.existsSync(serverPem)) {
    return { caPem, serverKey, serverPem, addresses, ips, san, serverRegenerated: false }
  }

  fs.writeFileSync(
    serverExt,
    [
      'basicConstraints=critical,CA:FALSE',
      'keyUsage=critical,digitalSignature,keyEncipherment',
      'extendedKeyUsage=serverAuth',
      `subjectAltName=${san}`,
      '',
    ].join('\n'),
  )
  runOpenSSL(
    [
      'req',
      '-new',
      '-newkey',
      'rsa:2048',
      '-sha256',
      '-nodes',
      '-keyout',
      'server.key',
      '-out',
      'server.csr',
      '-subj',
      '/CN=NutriLens Local',
    ],
    CERT_DIR,
  )
  runOpenSSL(
    [
      'x509',
      '-req',
      '-in',
      'server.csr',
      '-CA',
      'ca.pem',
      '-CAkey',
      'ca.key',
      '-CAcreateserial',
      '-out',
      'server.pem',
      '-days',
      String(SERVER_DAYS),
      '-sha256',
      '-extfile',
      'server.ext',
    ],
    CERT_DIR,
  )
  fs.chmodSync(serverKey, 0o600)
  fs.rmSync(path.join(CERT_DIR, 'server.csr'), { force: true })
  fs.writeFileSync(metaPath, `${JSON.stringify({ san, ips, generatedAt: new Date().toISOString() }, null, 2)}\n`)
  console.log(`已签发/重签本地 HTTPS 服务器证书（SAN：${sanEntries.join('、')}）`)
  return { caPem, serverKey, serverPem, addresses, ips, san, serverRegenerated: true }
}

function contentTypeFor(file) {
  return MIME[path.extname(file).toLowerCase()] ?? 'application/octet-stream'
}

function serveDist(req, res) {
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    res.writeHead(405, { Allow: 'GET, HEAD', 'Content-Type': 'text/plain; charset=utf-8' })
    res.end('Method Not Allowed')
    return
  }
  let pathname = '/'
  try {
    pathname = decodeURIComponent(new URL(req.url ?? '/', 'http://local').pathname)
  } catch {
    res.writeHead(400, { 'Content-Type': 'text/plain; charset=utf-8' })
    res.end('Bad Request')
    return
  }
  let target = path.normalize(path.join(DIST, pathname))
  if (target !== DIST && !target.startsWith(DIST + path.sep)) {
    res.writeHead(403, { 'Content-Type': 'text/plain; charset=utf-8' })
    res.end('Forbidden')
    return
  }
  let stat = null
  try {
    stat = fs.statSync(target)
  } catch {
    stat = null
  }
  if (!stat || !stat.isFile()) {
    // SPA 路由回退：无扩展名的路径交给 index.html；其余 404
    if (path.extname(pathname) !== '') {
      res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' })
      res.end('Not Found')
      return
    }
    target = path.join(DIST, 'index.html')
    try {
      stat = fs.statSync(target)
    } catch {
      res.writeHead(500, { 'Content-Type': 'text/plain; charset=utf-8' })
      res.end('dist/index.html 缺失，请先运行 pnpm build')
      return
    }
  }
  const relative = path.relative(DIST, target).split(path.sep).join('/')
  const cache = relative.startsWith('assets/') ? 'public, max-age=31536000, immutable' : 'no-cache'
  res.writeHead(200, {
    'Content-Type': contentTypeFor(target),
    'Content-Length': stat.size,
    'Cache-Control': cache,
    'X-Content-Type-Options': 'nosniff',
  })
  if (req.method === 'HEAD') {
    res.end()
    return
  }
  fs.createReadStream(target).pipe(res)
}

function installPage(ips, caPem) {
  const escape = (text) => text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
  const links = (ips.length > 0 ? ips : ['127.0.0.1'])
    .map((ip) => `<li><code>https://${escape(ip)}:${HTTPS_PORT}/</code></li>`)
    .join('')
  return `<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>食鉴 · iPhone 主屏安装</title>
<style>
  :root { color-scheme: light; }
  body { margin: 0; padding: 28px 20px 48px; font: 16px/1.65 -apple-system, "PingFang SC", sans-serif; color: #231f1c; background: #faf7f2; }
  h1 { font-size: 26px; margin: 0 0 6px; }
  p { margin: 8px 0; }
  ol { padding-left: 22px; }
  li { margin: 10px 0; }
  code { background: #efe9df; padding: 2px 6px; border-radius: 6px; word-break: break-all; }
  a { color: #2f6b4f; font-weight: 600; }
  .ca { display: inline-block; margin: 18px 0; padding: 14px 20px; border-radius: 14px; background: #2f6b4f; color: #fff; text-decoration: none; }
  .note { margin-top: 24px; padding: 14px 16px; border-radius: 12px; background: #f6e7db; }
</style>
</head>
<body>
<h1>把食鉴装到 iPhone 主屏</h1>
<p>这台 Mac 正在局域网提供自用 HTTPS。首次安装需要一键信任本地根证书，之后可浏览器直接访问并「添加到主屏幕」，从主屏打开可离线使用。</p>
<p><a class="ca" href="/ca.crt">下载本地根证书</a></p>
<ol>
  <li>用 iPhone 的 Safari 打开本页，点上方按钮下载描述文件，按提示允许；</li>
  <li>设置 → 通用 → VPN 与设备管理（或「已下载描述文件」）→ 安装 <strong>${escape(CA_LABEL)}</strong>；</li>
  <li>设置 → 通用 → 关于本机 → 证书信任设置 → 打开 <strong>${escape(CA_LABEL)}</strong> 的「完全信任」；</li>
  <li>回 Safari 打开下面的 HTTPS 地址 → 分享菜单 → 添加到主屏幕；</li>
  <li>以后从主屏图标打开，数据只存在 iPhone 本地（IndexedDB + localStorage）。</li>
</ol>
<p>HTTPS 地址（需与这台 Mac 在同一 WiFi）：</p>
<ul>${links}</ul>
<div class="note">
  根证书只在本机自用：不要外传 <code>web/.certs/ca.key</code>；不用时可在 iPhone 上删除该描述文件。<br>
  Mac 需要保持本服务器运行；IP 变更会自动重签服务器证书，不需要重新信任根证书。<br>
  换到新的 HTTPS 地址（域名或端口）后浏览器本地数据不互通，先在「我的 → 备份与恢复」导出 zip，新地址再导入。
</div>
</body>
</html>
`
}

function main() {
  if (!fs.existsSync(path.join(DIST, 'index.html'))) {
    console.error('找不到 web/dist/index.html，请先执行：pnpm build')
    process.exit(1)
  }
  if (!Number.isInteger(HTTPS_PORT) || HTTPS_PORT <= 0 || HTTPS_PORT > 65535 || !Number.isInteger(HTTP_PORT) || HTTP_PORT <= 0 || HTTP_PORT > 65535) {
    console.error('端口无效：NL_HTTPS_PORT / NL_HTTP_PORT 需为 1–65535 的整数')
    process.exit(1)
  }
  if (HTTPS_PORT === HTTP_PORT) {
    console.error('NL_HTTPS_PORT 与 NL_HTTP_PORT 不能相同')
    process.exit(1)
  }
  const { caPem, serverKey, serverPem, addresses, ips } = ensureCertificates()
  const caBuffer = fs.readFileSync(caPem)
  const page = installPage(ips, caPem)

  const httpsServer = https.createServer(
    { key: fs.readFileSync(serverKey), cert: fs.readFileSync(serverPem) },
    serveDist,
  )
  httpsServer.on('clientError', (_error, socket) => socket.destroy())

  const httpServer = http.createServer((req, res) => {
    let url
    try {
      url = new URL(req.url ?? '/', `http://${req.headers.host ?? 'localhost'}`)
    } catch {
      res.writeHead(400, { 'Content-Type': 'text/plain; charset=utf-8' })
      res.end('Bad Request')
      return
    }
    if (url.pathname === '/ca.crt' || url.pathname === '/ca.pem') {
      res.writeHead(200, {
        'Content-Type': 'application/x-x509-ca-cert',
        'Content-Disposition': 'attachment; filename="NutriLens-Local-CA.crt"',
        'Content-Length': caBuffer.length,
        'Cache-Control': 'no-store',
      })
      res.end(caBuffer)
      return
    }
    if (url.pathname === '/') {
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store' })
      res.end(page)
      return
    }
    res.writeHead(302, { Location: `https://${url.hostname}:${HTTPS_PORT}${url.pathname}${url.search}` })
    res.end()
  })

  const fail = (error) => {
    console.error(`启动失败：${error.message}`)
    process.exit(1)
  }
  httpsServer.on('error', fail)
  httpServer.on('error', fail)

  httpsServer.listen(HTTPS_PORT, '0.0.0.0', () => {
    const shown = ips.length > 0 ? ips : ['127.0.0.1']
    console.log('食鉴 Web 本地 HTTPS 已启动（自用，仅局域网）')
    if (addresses.length > 0) {
      for (const item of addresses) console.log(`  HTTPS 访问：https://${item.address}:${HTTPS_PORT}/  （${item.name}）`)
    } else {
      console.log(`  HTTPS 访问：https://127.0.0.1:${HTTPS_PORT}/  （未检测到局域网网卡）`)
    }
    console.log(`  电脑本机：https://127.0.0.1:${HTTPS_PORT}/`)
    console.log(`  安装说明与证书下载（iPhone 打开这个 HTTP 页）：http://${shown[0]}:${HTTP_PORT}/`)
    console.log(`  根证书文件：${caPem}（私钥 ca.key 仅留本机，不入库、不外传）`)
    console.log('  必须先在 iPhone 上安装并「完全信任」根证书，否则 Safari 会拦截且 Service Worker 不可用。')
    console.log('  按 Ctrl+C 停止。')
  })
  httpServer.listen(HTTP_PORT, '0.0.0.0')

  const stop = () => {
    httpsServer.close()
    httpServer.close()
    process.exit(0)
  }
  process.on('SIGINT', stop)
  process.on('SIGTERM', stop)
}

main()
