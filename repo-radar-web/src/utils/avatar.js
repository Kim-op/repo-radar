// 仓库头像：直接用 owner 的 GitHub 用户名去取官方 CDN 图（该地址对「用户名」和「数字 id」都有效），
// 这样后端不用额外存 avatar 字段，库里 90 条历史数据也能立刻有头像。
// 为什么不用 https://github.com/<owner>.png：那个是 302 跳转，比直连 CDN 多一跳，弱网下更容易裂图。
const AVATAR_CDN = 'https://avatars.githubusercontent.com/'

/** owner/repo → owner（拿不到就当整串是 owner） */
export function ownerOf(fullName) {
  const raw = String(fullName || '').trim()
  if (!raw) return ''
  const idx = raw.indexOf('/')
  return (idx > 0 ? raw.slice(0, idx) : raw).trim()
}

/**
 * 头像地址。
 * size 传的是「想要显示多少 CSS 像素」，这里按 2 倍取图，保证高分屏不糊。
 */
export function avatarUrl(fullName, size = 64) {
  const owner = ownerOf(fullName)
  if (!owner) return ''
  return `${AVATAR_CDN}${encodeURIComponent(owner)}?s=${Math.max(48, Math.round(size * 2))}`
}

// 图挂掉时（离线、代理不通、fullName 不是标准 owner/repo）退成首字母色牌。
// 色相只用站内的青蓝 / 洋红 / 暖黄 / 草绿 / 燕麦，禁紫。
const FALLBACKS = [
  ['#9be3f2', '#2db6d6'],
  ['#ffc9dd', '#d4266f'],
  ['#ffe3a3', '#d1920a'],
  ['#cfe9c6', '#6ba85f'],
  ['#ecdccd', '#b29c8a'],
]

/** 同一个仓库每次刷新都得到同一个兜底色（按名字哈希，不用随机） */
export function avatarFallback(fullName) {
  const key = ownerOf(fullName) || String(fullName || '')
  let h = 7
  for (let i = 0; i < key.length; i += 1) h = (h * 31 + key.charCodeAt(i)) % 997
  return FALLBACKS[h % FALLBACKS.length]
}
