/**
 * [INPUT]: 依赖主题 CSS 变量（--brand/--brand-soft/--accent/--surface/--border/--danger/--text-muted）
 * [OUTPUT]: 导出 4 个暖纸编辑风矢量插画组件：ScanClarityGuide、EmptyMealIllustration、EmptyHistoryIllustration、ConsultWelcomeIllustration
 * [POS]: ui/components 的轻量内联插画集，自动适配深浅色模式与高分屏，不增加图片网络请求
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

/** 包装识别清晰度对比示意：左为平整正对推荐拍法，右为倾斜反光易失败示例。 */
export function ScanClarityGuide() {
  return (
    <div className="nl-scan-guide" aria-label="拍摄清晰度参考：平整正对避免反光">
      <figure className="nl-scan-guide__item nl-scan-guide__item--good">
        <svg viewBox="0 0 180 112" className="nl-scan-guide__svg" aria-hidden="true">
          {/* 柔和暖底 */}
          <rect x="0" y="0" width="180" height="112" rx="12" fill="var(--brand-soft)" />
          {/* 平整包装卡 */}
          <rect
            x="40"
            y="18"
            width="100"
            height="76"
            rx="8"
            fill="var(--surface)"
            stroke="var(--border)"
            strokeWidth="1.5"
          />
          {/* 清晰营养表结构线 */}
          <rect x="52" y="29" width="44" height="6" rx="3" fill="var(--brand)" opacity="0.85" />
          <line x1="52" y1="43" x2="128" y2="43" stroke="var(--brand)" strokeWidth="1.5" opacity="0.35" />
          <rect x="52" y="50" width="32" height="4" rx="2" fill="var(--text-muted)" opacity="0.65" />
          <rect x="108" y="50" width="20" height="4" rx="2" fill="var(--text-muted)" opacity="0.55" />
          <rect x="52" y="61" width="40" height="4" rx="2" fill="var(--text-muted)" opacity="0.65" />
          <rect x="104" y="61" width="24" height="4" rx="2" fill="var(--text-muted)" opacity="0.55" />
          <rect x="52" y="72" width="28" height="4" rx="2" fill="var(--text-muted)" opacity="0.65" />
          <rect x="110" y="72" width="18" height="4" rx="2" fill="var(--text-muted)" opacity="0.55" />
          <rect x="52" y="82" width="36" height="4" rx="2" fill="var(--text-muted)" opacity="0.5" />
          <rect x="106" y="82" width="22" height="4" rx="2" fill="var(--text-muted)" opacity="0.45" />
          {/* 四角绿取景对焦框 */}
          <path d="M31 28 V14 H45" fill="none" stroke="var(--brand)" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
          <path d="M135 14 H149 V28" fill="none" stroke="var(--brand)" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
          <path d="M31 84 V98 H45" fill="none" stroke="var(--brand)" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
          <path d="M135 98 H149 V84" fill="none" stroke="var(--brand)" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
          {/* 右上角通过徽章 */}
          <circle cx="156" cy="20" r="10" fill="var(--brand)" />
          <path
            d="M151.5 20 L154.7 23.2 L160.8 16.8"
            fill="none"
            stroke="#ffffff"
            strokeWidth="2.2"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
        <figcaption className="nl-scan-guide__cap nl-scan-guide__cap--good">
          平整正对 · 字迹清晰
        </figcaption>
      </figure>

      <figure className="nl-scan-guide__item nl-scan-guide__item--bad">
        <svg viewBox="0 0 180 112" className="nl-scan-guide__svg" aria-hidden="true">
          <rect x="0" y="0" width="180" height="112" rx="12" fill="var(--danger-soft, var(--warning-soft))" />
          {/* 倾斜皱褶包装 */}
          <g transform="rotate(-11 90 58)">
            <rect
              x="46"
              y="26"
              width="86"
              height="60"
              rx="7"
              fill="var(--surface)"
              stroke="var(--border)"
              strokeWidth="1.5"
              opacity="0.92"
            />
            {/* 模糊偏小的文字条 */}
            <rect x="56" y="36" width="32" height="4" rx="2" fill="var(--text-muted)" opacity="0.28" />
            <rect x="56" y="46" width="54" height="3" rx="1.5" fill="var(--text-muted)" opacity="0.22" />
            <rect x="56" y="54" width="48" height="3" rx="1.5" fill="var(--text-muted)" opacity="0.2" />
            <rect x="56" y="62" width="52" height="3" rx="1.5" fill="var(--text-muted)" opacity="0.18" />
            <rect x="56" y="70" width="42" height="3" rx="1.5" fill="var(--text-muted)" opacity="0.18" />
            {/* 刺眼反光斜带 */}
            <polygon points="74,26 104,26 84,86 54,86" fill="#ffffff" opacity="0.72" />
            {/* 局部阴影角 */}
            <polygon points="108,26 132,26 132,86 96,86" fill="var(--text)" opacity="0.1" />
          </g>
          {/* 反光星芒 */}
          <path
            d="M84 36 L86 42 L92 44 L86 46 L84 52 L82 46 L76 44 L82 42 Z"
            fill="var(--warning)"
            opacity="0.85"
          />
          {/* 右上角警示徽章 */}
          <circle cx="156" cy="20" r="10" fill="var(--danger, var(--warning))" />
          <path
            d="M152 16 L160 24 M160 16 L152 24"
            fill="none"
            stroke="#ffffff"
            strokeWidth="2.2"
            strokeLinecap="round"
          />
        </svg>
        <figcaption className="nl-scan-guide__cap nl-scan-guide__cap--bad">
          避免反光 · 倾斜过远
        </figcaption>
      </figure>
    </div>
  )
}

/** 饮食页空态插画：暖陶饭碗、木筷、小碟青菜与热茶轻烟。 */
export function EmptyMealIllustration() {
  return (
    <svg viewBox="0 0 160 112" width="136" height="95" className="nl-editorial-illus" aria-hidden="true">
      {/* 柔和有机背景色块 */}
      <ellipse cx="80" cy="64" rx="58" ry="38" fill="var(--brand-soft)" opacity="0.85" />
      <circle cx="122" cy="36" r="18" fill="var(--accent-soft)" opacity="0.8" />
      {/* 柔和热气 */}
      <path d="M58 34 C55 27 62 22 59 15" fill="none" stroke="var(--brand)" strokeWidth="2" strokeLinecap="round" opacity="0.45" />
      <path d="M72 30 C69 23 76 18 73 11" fill="none" stroke="var(--brand)" strokeWidth="2" strokeLinecap="round" opacity="0.55" />
      <path d="M86 35 C83 28 90 23 87 16" fill="none" stroke="var(--brand)" strokeWidth="2" strokeLinecap="round" opacity="0.4" />
      {/* 主饭碗 */}
      <path
        d="M36 58 H108 C108 78 93 90 72 90 C51 90 36 78 36 58 Z"
        fill="var(--surface)"
        stroke="var(--brand)"
        strokeWidth="2.2"
        strokeLinejoin="round"
      />
      <ellipse cx="72" cy="58" rx="36" ry="9" fill="var(--surface-high)" stroke="var(--brand)" strokeWidth="2" />
      {/* 碗里米饭与一点绿叶 */}
      <path d="M46 57 C52 44 92 44 98 57" fill="var(--surface)" stroke="var(--border)" strokeWidth="1.4" />
      <path d="M68 51 C73 43 84 44 85 52 C79 56 71 55 68 51 Z" fill="var(--brand)" opacity="0.75" />
      <path d="M56 54 C60 47 68 48 69 54 C64 57 59 56 56 54 Z" fill="var(--success)" opacity="0.65" />
      {/* 碗底足 */}
      <path d="M56 90 L59 95 H85 L88 90" fill="none" stroke="var(--brand)" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
      {/* 右侧暖茶杯 */}
      <rect
        x="114"
        y="61"
        width="24"
        height="27"
        rx="6"
        fill="var(--surface)"
        stroke="var(--accent)"
        strokeWidth="2"
      />
      <ellipse cx="126" cy="63" rx="10" ry="3.2" fill="var(--accent-soft)" />
      {/* 筷子 */}
      <line x1="28" y1="98" x2="112" y2="94" stroke="var(--accent)" strokeWidth="2.6" strokeLinecap="round" />
      <line x1="30" y1="103" x2="112" y2="99" stroke="var(--accent)" strokeWidth="2.2" strokeLinecap="round" opacity="0.75" />
    </svg>
  )
}

/** 扫描记录空态插画：食品包装、放大镜与植物小叶片。 */
export function EmptyHistoryIllustration() {
  return (
    <svg viewBox="0 0 160 112" width="136" height="95" className="nl-editorial-illus" aria-hidden="true">
      <ellipse cx="80" cy="60" rx="58" ry="38" fill="var(--brand-soft)" opacity="0.8" />
      <circle cx="42" cy="40" r="16" fill="var(--accent-soft)" opacity="0.8" />
      {/* 食品包装盒 */}
      <rect
        x="42"
        y="22"
        width="58"
        height="72"
        rx="10"
        fill="var(--surface)"
        stroke="var(--brand)"
        strokeWidth="2.2"
      />
      {/* 包装顶折边 */}
      <line x1="42" y1="34" x2="100" y2="34" stroke="var(--border)" strokeWidth="1.6" />
      {/* 营养成分表抽象条 */}
      <rect x="52" y="42" width="28" height="5" rx="2.5" fill="var(--brand)" opacity="0.8" />
      <rect x="52" y="53" width="38" height="3.5" rx="1.75" fill="var(--text-muted)" opacity="0.45" />
      <rect x="52" y="62" width="32" height="3.5" rx="1.75" fill="var(--text-muted)" opacity="0.4" />
      <rect x="52" y="71" width="36" height="3.5" rx="1.75" fill="var(--text-muted)" opacity="0.35" />
      <rect x="52" y="80" width="24" height="3.5" rx="1.75" fill="var(--text-muted)" opacity="0.3" />
      {/* 放大镜（食鉴意象） */}
      <circle
        cx="104"
        cy="60"
        r="21"
        fill="var(--surface)"
        fillOpacity="0.92"
        stroke="var(--brand)"
        strokeWidth="2.8"
      />
      <circle cx="104" cy="60" r="14" fill="var(--brand-soft)" />
      {/* 镜片内绿叶 */}
      <path d="M97 65 C98 55 107 51 113 52 C111 61 105 66 97 65 Z" fill="var(--brand)" opacity="0.85" />
      <path d="M97 65 C101 60 106 57 111 54" fill="none" stroke="var(--surface)" strokeWidth="1.5" strokeLinecap="round" />
      {/* 放大镜手柄 */}
      <line x1="119" y1="75" x2="132" y2="88" stroke="var(--accent)" strokeWidth="4.5" strokeLinecap="round" />
    </svg>
  )
}

/** AI 营养顾问欢迎插画：打开的饮食手账、植物叶片与暖茶。 */
export function ConsultWelcomeIllustration() {
  return (
    <svg viewBox="0 0 160 112" width="132" height="92" className="nl-editorial-illus" aria-hidden="true">
      {/* 晨光背景弧 */}
      <circle cx="80" cy="58" r="44" fill="var(--brand-soft)" opacity="0.88" />
      <circle cx="114" cy="34" r="15" fill="var(--accent-soft)" opacity="0.85" />
      {/* 打开的营养手账 */}
      <path
        d="M28 40 C42 36 62 36 78 44 V90 C62 82 42 82 28 86 Z"
        fill="var(--surface)"
        stroke="var(--brand)"
        strokeWidth="2.1"
        strokeLinejoin="round"
      />
      <path
        d="M128 40 C114 36 94 36 78 44 V90 C94 82 114 82 128 86 Z"
        fill="var(--surface)"
        stroke="var(--brand)"
        strokeWidth="2.1"
        strokeLinejoin="round"
      />
      {/* 左页文字线条 */}
      <line x1="38" y1="53" x2="66" y2="55" stroke="var(--brand)" strokeWidth="2.2" strokeLinecap="round" opacity="0.7" />
      <line x1="38" y1="63" x2="64" y2="65" stroke="var(--text-muted)" strokeWidth="1.8" strokeLinecap="round" opacity="0.45" />
      <line x1="38" y1="72" x2="58" y2="73" stroke="var(--text-muted)" strokeWidth="1.8" strokeLinecap="round" opacity="0.4" />
      {/* 右页小餐盘圈 + 线条 */}
      <circle cx="102" cy="56" r="8" fill="var(--accent-soft)" stroke="var(--accent)" strokeWidth="1.6" />
      <line x1="90" y1="72" x2="116" y2="70" stroke="var(--text-muted)" strokeWidth="1.8" strokeLinecap="round" opacity="0.45" />
      {/* 顶部植物新芽 */}
      <path d="M78 42 C78 28 84 19 95 16 C94 27 88 35 78 38" fill="var(--brand)" opacity="0.88" />
      <path d="M78 36 C74 26 67 21 58 20 C60 29 67 35 78 36" fill="var(--success)" opacity="0.75" />
      <line x1="78" y1="43" x2="78" y2="27" stroke="var(--brand)" strokeWidth="1.8" strokeLinecap="round" />
    </svg>
  )
}

/** 首页「添加剂」百科卡插画：烧瓶、滴管气泡与天然叶脉，暖杏色编辑风。 */
export function WikiAdditiveArt() {
  return (
    <svg viewBox="0 0 76 68" className="home-wiki-art__svg" aria-hidden="true">
      <circle cx="44" cy="38" r="24" fill="var(--accent-soft)" opacity="0.95" />
      {/* 锥形小量瓶 */}
      <path
        d="M36 16 H48 M39 16 V26 L28 48 C26.6 50.8 28.6 54 31.8 54 H52.2 C55.4 54 57.4 50.8 56 48 L45 26 V16"
        fill="var(--surface)"
        stroke="var(--accent)"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      {/* 瓶内琥珀液面 */}
      <path
        d="M33.2 39 H50.8 L54.6 47.2 C55.5 49.2 54.1 51.6 51.9 51.6 H32.1 C29.9 51.6 28.5 49.2 29.4 47.2 Z"
        fill="var(--accent)"
        opacity="0.28"
      />
      {/* 气泡与安全刻度 */}
      <circle cx="38" cy="45" r="2.2" fill="var(--accent)" opacity="0.85" />
      <circle cx="45" cy="43" r="1.6" fill="var(--accent)" opacity="0.65" />
      <circle cx="42" cy="31" r="1.4" fill="var(--accent)" opacity="0.55" />
      {/* 小叶片呼应“天然 vs 合成” */}
      <path
        d="M52 24 C56 17 64 15 68 18 C65 25 58 28 52 24 Z"
        fill="var(--brand)"
        opacity="0.82"
      />
      <path d="M52 24 C56 22 60 20 64 18.5" fill="none" stroke="var(--surface)" strokeWidth="1.2" strokeLinecap="round" />
    </svg>
  )
}

/** 首页「GB 标准」百科卡插画：国标盾牌与条款清册，清新青蓝编辑风。 */
export function WikiStandardArt() {
  return (
    <svg viewBox="0 0 76 68" className="home-wiki-art__svg" aria-hidden="true">
      <circle cx="44" cy="36" r="24" fill="var(--info-soft)" opacity="0.95" />
      {/* 规程清册卡片 */}
      <rect
        x="22"
        y="16"
        width="34"
        height="40"
        rx="7"
        fill="var(--surface)"
        stroke="var(--info)"
        strokeWidth="1.9"
      />
      <rect x="28" y="23" width="16" height="4" rx="2" fill="var(--info)" opacity="0.78" />
      <rect x="28" y="31" width="22" height="3" rx="1.5" fill="var(--text-muted)" opacity="0.4" />
      <rect x="28" y="38" width="18" height="3" rx="1.5" fill="var(--text-muted)" opacity="0.34" />
      <rect x="28" y="45" width="14" height="3" rx="1.5" fill="var(--text-muted)" opacity="0.28" />
      {/* 右下角 GB 核验盾牌 */}
      <path
        d="M55 31 L65 34.5 V42.5 C65 49 60.5 54 55 56 C49.5 54 45 49 45 42.5 V34.5 Z"
        fill="var(--info)"
        stroke="var(--surface)"
        strokeWidth="2"
        strokeLinejoin="round"
      />
      <path
        d="M50.8 43.2 L53.7 46.1 L59.4 40.3"
        fill="none"
        stroke="#ffffff"
        strokeWidth="2.1"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  )
}

/** 首页主绿卡右上装饰线稿：取景框与植物叶片水印，低透明度不抢文案。 */
export function CaptureCardAccent() {
  return (
    <svg viewBox="0 0 120 120" className="home-bento__capture-art" aria-hidden="true">
      <path d="M22 40 V24 H38" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" opacity="0.28" />
      <path d="M82 24 H98 V40" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" opacity="0.28" />
      <path d="M22 80 V96 H38" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" opacity="0.28" />
      <path d="M82 96 H98 V80" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" opacity="0.28" />
      <rect x="36" y="38" width="48" height="44" rx="7" fill="currentColor" opacity="0.08" stroke="currentColor" strokeWidth="1.4" strokeOpacity="0.22" />
      <line x1="44" y1="50" x2="72" y2="50" stroke="currentColor" strokeWidth="2" strokeLinecap="round" opacity="0.26" />
      <line x1="44" y1="60" x2="76" y2="60" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" opacity="0.18" />
      <line x1="44" y1="69" x2="64" y2="69" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" opacity="0.18" />
      <path d="M74 28 C82 14 98 10 108 14 C104 26 92 34 74 28 Z" fill="currentColor" opacity="0.16" />
    </svg>
  )
}

