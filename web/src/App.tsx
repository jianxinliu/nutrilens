import { useState } from 'react'

const TABS = [
  { key: 'home', title: '首页', icon: '⌂' },
  { key: 'history', title: '记录', icon: '◷' },
  { key: 'meal', title: '饮食', icon: '✿' },
  { key: 'consult', title: '咨询', icon: '✦' },
  { key: 'profile', title: '我的', icon: '☺' }
] as const

type TabKey = (typeof TABS)[number]['key']

export default function App() {
  const [tab, setTab] = useState<TabKey>('home')
  const active = TABS.find((item) => item.key === tab) ?? TABS[0]

  return (
    <div className="app-shell">
      <main className="app-main">
        <header className="app-header">
          <p className="eyebrow">食鉴 · 饮食手账</p>
          <h1>{active.title}</h1>
        </header>

        <section className="placeholder-card">
          <div className="placeholder-orb" aria-hidden="true" />
          <h2>移动端 Web 版正在搭建</h2>
          <p>引擎、数据层与页面将按 Android 版本逐一移植，数据保存在本机浏览器。</p>
        </section>
      </main>

      <nav className="tabbar" aria-label="主导航">
        {TABS.map((item) => (
          <button
            key={item.key}
            type="button"
            className={item.key === tab ? 'tab tab-active' : 'tab'}
            aria-current={item.key === tab ? 'page' : undefined}
            onClick={() => setTab(item.key)}
          >
            <span className="tab-icon" aria-hidden="true">{item.icon}</span>
            <span>{item.title}</span>
          </button>
        ))}
      </nav>
    </div>
  )
}
