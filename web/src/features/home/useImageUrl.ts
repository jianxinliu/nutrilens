/**
 * [INPUT]: 依赖 react 的 useEffect/useState 与 AppContext 的 useApp
 * [OUTPUT]: 导出 useImageUrl，把本地图片路径解析为可渲染的 URL
 * [POS]: 页面图片缩略图的公共 hook；路径为空或解析失败时返回 null，由调用方显示占位
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useState } from 'react'
import { useApp } from '../../ui/app/AppContext'
import type { HomeApp } from './types'

export function useImageUrl(path: string | null | undefined): string | null {
  const app = useApp<HomeApp>()
  const [url, setUrl] = useState<string | null>(null)

  useEffect(() => {
    let alive = true
    setUrl(null)
    if (!path) return () => { alive = false }
    app
      .imageUrl(path)
      .then((resolved) => {
        if (alive) setUrl(resolved)
      })
      .catch(() => {
        // 图片缺失或读取失败时保持占位图，不影响记录本身的展示与操作。
        if (alive) setUrl(null)
      })
    return () => {
      alive = false
    }
  }, [app, path])

  return url
}
