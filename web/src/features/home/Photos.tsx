/**
 * [INPUT]: 依赖 AppIcon 与 useImageUrl
 * [OUTPUT]: 导出 PhotoThumb，渲染记录缩略图；图片未就绪或缺失时显示占位
 * [POS]: 首页最近记录与记录页共用的缩略图组件
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { AppIcon } from '../../ui/components/BrandIcons'
import { useImageUrl } from './useImageUrl'

export function PhotoThumb({ path, className = '' }: { path: string | null; className?: string }) {
  const url = useImageUrl(path)
  if (!url) {
    return (
      <span className={`home-thumb home-thumb--placeholder ${className}`} aria-hidden="true">
        <AppIcon name="image" size={18} />
      </span>
    )
  }
  return (
    <span className={`home-thumb ${className}`}>
      <img className="home-thumb__img" src={url} alt="" loading="lazy" decoding="async" />
    </span>
  )
}
