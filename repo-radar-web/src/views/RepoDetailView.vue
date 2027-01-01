<template>
  <div class="score-page detail-page">
    <router-link class="back-link" :to="{ name: 'feed' }">← 返回今日观察</router-link>

    <!-- 仓库头部：GitHub 原文信息 + 当期评分，让人先确认“这是什么项目、值多少分” -->
    <header class="page-title detail-title">
      <h1>
        <!-- 详情页头像给到 40：这一页是"单个项目"的主场，头像是它最便宜的辨识标志 -->
        <RepoAvatar v-if="repo.repoFullName" :full-name="repo.repoFullName" :size="40" />
        <span class="detail-name">{{ repo.repoFullName || '加载中…' }}</span>
        <!-- 用 GitHub 官方 mark 图标替代 "GitHub" 文字：胶囊本来就在标题右侧，图标比三个字母更省地方、也更像原生入口。
           去掉文字后必须补 aria-label/title，否则读屏和悬浮提示都没有信息（图标本身不可读） -->
      <a
        v-if="repo.repoHtmlUrl"
        class="gh-link"
        :href="repo.repoHtmlUrl"
        target="_blank"
        rel="noreferrer"
        aria-label="在 GitHub 打开该仓库"
        title="在 GitHub 打开该仓库"
      >
        <svg class="gh-mark" viewBox="0 0 16 16" width="16" height="16" aria-hidden="true" focusable="false">
          <path
            fill="currentColor"
            d="M8 0C3.58 0 0 3.58 0 8c0 3.54 2.29 6.53 5.47 7.59.4.07.55-.17.55-.38 0-.19-.01-.82-.01-1.49-2.01.37-2.53-.49-2.69-.94-.09-.23-.48-.94-.82-1.13-.28-.15-.68-.52-.01-.53.63-.01 1.08.58 1.23.82.72 1.21 1.87.87 2.33.66.07-.52.28-.87.51-1.07-1.78-.2-3.64-.89-3.64-3.95 0-.87.31-1.59.82-2.15-.08-.2-.36-1.02.08-2.12 0 0 .67-.21 2.2.82.64-.18 1.32-.27 2-.27.68 0 1.36.09 2 .27 1.53-1.04 2.2-.82 2.2-.82.44 1.1.16 1.92.08 2.12.51.56.82 1.27.82 2.15 0 3.07-1.87 3.75-3.65 3.95.29.25.54.73.54 1.48 0 1.07-.01 1.93-.01 2.2 0 .21.15.46.55.38A8.013 8.013 0 0 0 16 8c0-4.42-3.58-8-8-8Z"
          />
        </svg>
        <span class="gh-arrow" aria-hidden="true">↗</span>
      </a>
      </h1>
      <p>
        <template v-if="repo.language">{{ repo.language }}</template>
        <span class="dot">·</span>★ {{ fmt(repo.starCount) }}<span class="dot">·</span>Fork {{ fmt(repo.forkCount) }}
        <template v-if="repo.licenseKey"><span class="dot">·</span>{{ repo.licenseKey }}</template>
        <template v-if="repo.pushedAt"><span class="dot">·</span>推送于 {{ repo.pushedAt.slice(0, 10) }}</template>
      </p>
    </header>

    <section class="card toolbar detail-toolbar">
      <div class="toolbar-left">
        <span v-if="repo.scoreDate" class="pill">{{ repo.scoreDate }}</span>
        <span v-if="repo.totalScore != null" class="pill pill--hl">总分 {{ num(repo.totalScore) }}</span>
        <span class="pill">案例 {{ cases.length }}</span>
      </div>
      <div class="toolbar-right">
        <span v-if="repo.description" class="detail-desc">{{ repo.description }}</span>
      </div>
    </section>

    <!--
      星标趋势：数据来自 rr_repo_daily_snapshot（M1 每次采集按日 upsert 的那张表），
      GitHub 本身不提供"星标历史"接口，所以这条线是"我们自己的每日快照"攒出来的。
      快照不足 2 个点时画不了线，直接说清楚而不是画个空框。
    -->
    <section v-if="starTrend.length" class="card star-card">
      <div class="star-head">
        <span class="star-kicker">星标趋势</span>
        <span v-if="starDelta !== null" class="star-delta">
          +{{ fmt(starDelta) }} ★<span class="star-span"> / {{ starSpanDays }} 天</span>
        </span>
        <span v-if="repo.starIncrement7d" class="star-week">近 7 日 +{{ fmt(repo.starIncrement7d) }}</span>
        <span class="star-now">当前 {{ fmt(repo.starCount) }}</span>
      </div>

      <div v-if="starPoints.length > 1" class="star-canvas">
        <svg :viewBox="`0 0 ${CHART_W} ${CHART_H}`" class="star-svg" role="img"
             :aria-label="`星标趋势：${starTrend[0].date} 到 ${starTrend[starTrend.length - 1].date}，从 ${fmt(starTrend[0].starCount)} 涨到 ${fmt(starTrend[starTrend.length - 1].starCount)}`">
          <defs>
            <linearGradient :id="gradId" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="#2db6d6" stop-opacity="0.26" />
              <stop offset="100%" stop-color="#2db6d6" stop-opacity="0" />
            </linearGradient>
          </defs>

          <!-- 基线：没有这条线，面积图会像悬在空中 -->
          <line :x1="PAD_L" :y1="CHART_H - PAD_B" :x2="CHART_W - PAD_R" :y2="CHART_H - PAD_B"
                stroke="rgba(130,102,84,.16)" stroke-width="1" />

          <path :d="areaPath" :fill="`url(#${gradId})`" />
          <path :d="linePath" fill="none" stroke="#1a90b2" stroke-width="2.4"
                stroke-linecap="round" stroke-linejoin="round" />

          <g v-for="p in starPoints" :key="p.date">
            <circle :cx="p.x" :cy="p.y" r="3.6" fill="#fff" stroke="#1a90b2" stroke-width="2.2" />
            <text :x="p.x" :y="CHART_H - 8" class="star-x" text-anchor="middle">{{ p.date.slice(5) }}</text>
            <title>{{ p.date }}：{{ fmt(p.starCount) }} ★<template v-if="p.increment1d"> · 当日 +{{ fmt(p.increment1d) }}</template></title>
          </g>

          <!-- 只在首尾标数值：中间每个点都标会挤成一团，读者要的是"起点→现在" -->
          <text :x="starPoints[0].x" :y="starPoints[0].y - 10" class="star-y" text-anchor="start">{{ fmt(starPoints[0].starCount) }}</text>
          <text :x="starPoints[starPoints.length - 1].x" :y="starPoints[starPoints.length - 1].y - 10"
                class="star-y star-y--end" text-anchor="end">{{ fmt(starPoints[starPoints.length - 1].starCount) }}</text>
        </svg>
      </div>

      <p v-else class="star-hint">这个仓库只有 {{ starTrend.length }} 个快照点，攒到两期以上才会画线</p>
    </section>

    <!-- 我的反馈（M7）：四个按钮，点一次记录，再点一次取消；反馈按"用户 × 仓库 × 类型"存 -->
    <section class="card feedback-bar">
      <span class="fb-title">我的标记</span>
      <button
        v-for="t in feedbackTypes"
        :key="t.key"
        class="fb-btn"
        :class="{ 'fb-btn--on': fb.types.includes(t.key) }"
        @click="mark(t.key)"
      >{{ t.label }}<span
        v-if="t.key === 'READ' && fb.readAuto && fb.types.includes('READ')"
        class="fb-auto"
      >自动</span></button>
      <span v-if="!fb.types.length" class="fb-empty">还没标记过</span>
    </section>

    <!-- 观察卡正文 -->
    <div class="group-label">
      <span class="group-name">观察卡</span>
      <span class="group-count">{{ repo.scoreDate || '' }}</span>
    </div>

    <section v-if="article" class="card article-card">
      <h2 class="article-title">{{ article.title }}</h2>
      <p class="one-line">{{ article.oneLineIntro }}</p>

      <div class="kv">
        <div class="kv-item">
          <span class="kv-k">阅读深度</span>
          <span class="kv-v">{{ article.learningLevelLabel || article.learningLevel }}</span>
        </div>
        <div class="kv-item">
          <span class="kv-k">适合人群</span>
          <span class="kv-v">{{ article.suitableLevelLabel || article.suitableLevel }}</span>
        </div>
        <div class="kv-item">
          <span class="kv-k">预计投入</span>
          <span class="kv-v">{{ article.estimatedTime || '—' }}</span>
        </div>
      </div>

      <!-- 速读三条：和首页卡片同源同序，详情页放在亮点之前，作为"先看结论"的一段 -->
      <ol v-if="article.quickRead && article.quickRead.length" class="quick-read">
        <li v-for="(line, i) in article.quickRead" :key="i">
          <em class="quick-read-i" aria-hidden="true">{{ String(i + 1).padStart(2, '0') }}</em>
          <span>{{ line }}</span>
        </li>
      </ol>

      <ul v-if="article.highlights && article.highlights.length" class="highlights">
        <li v-for="(h, i) in article.highlights" :key="i">{{ h }}</li>
      </ul>

      <p v-if="article.prerequisites" class="prereq">
        <span class="kv-k">前置知识</span>{{ article.prerequisites }}
      </p>
    </section>

    <section v-else class="card list-card">
      <div class="list-empty">这个仓库在这一期没有观察卡</div>
    </section>

    <!-- 排障案例：每条案例都可下钻到证据原文 -->
    <div class="group-label">
      <span class="group-name">排障案例</span>
      <span class="group-count">{{ cases.length }} 条</span>
    </div>

    <template v-if="cases.length">
      <section v-for="c in cases" :key="c.id" class="card case-card">
        <div class="case-head">
          <span class="level" :class="levelClass(c.confidenceLevel)">{{ c.confidenceLevelLabel }}</span>
          <span class="case-status">{{ c.fixStatusLabel }}</span>
          <span class="case-type">{{ c.problemTypeLabel }}</span>
          <span class="case-ev">{{ c.evidenceCount }} 条证据</span>
        </div>

        <h3 class="case-title">
          <a v-if="c.issueTitle" :href="issueUrl(c)" target="_blank" rel="noreferrer">{{ c.caseTitle }} ↗</a>
          <template v-else>{{ c.caseTitle }}</template>
        </h3>

        <div v-if="c.problemSummary" class="case-block">
          <span class="block-k">问题</span>
          <p class="block-v">{{ c.problemSummary }}</p>
        </div>
        <div v-if="c.rootCause" class="case-block">
          <span class="block-k">根因</span>
          <p class="block-v">{{ c.rootCause }}</p>
        </div>
        <div v-if="c.fixSummary" class="case-block">
          <span class="block-k">修复</span>
          <p class="block-v">{{ c.fixSummary }}</p>
        </div>

        <div v-if="c.evidences && c.evidences.length" class="evidences">
          <a
            v-for="e in c.evidences"
            :key="e.id"
            class="evidence"
            :href="e.sourceUrl || '#'"
            target="_blank"
            rel="noreferrer"
          >
            <span class="ev-type">{{ e.evidenceType }}</span>
            <span class="ev-quote">{{ e.quoteText }}</span>
          </a>
        </div>
      </section>
    </template>

    <section v-else class="card list-card">
      <div class="list-empty">这个仓库暂时没有排障案例</div>
    </section>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getRepoDetail } from '../api/feed'
import { autoReadFeedback, getFeedbackState, toggleFeedback } from '../api/feedback'
import RepoAvatar from '../components/RepoAvatar.vue'

const route = useRoute()

const repo = ref({})
const article = computed(() => repo.value.article || null)
const cases = computed(() => repo.value.cases || [])

// 反馈按钮的固定四档，顺序与后端白名单一致（后端也是这个顺序）
const feedbackTypes = [
  { key: 'READ', label: '读过' },
  { key: 'FAVORITE', label: '收藏' },
  { key: 'READ_LATER', label: '稍后读' },
  { key: 'NOT_INTERESTED', label: '不感兴趣' },
]
const fb = ref({ types: [] })

const num = (v) => (v == null ? '-' : Number(v).toFixed(2))
// 星数动辄二十万，加千分位才看得清量级；直接 toLocaleString 在部分环境会给中文分隔符，索性自己写
const fmt = (v) => (v == null ? '-' : Number(v).toLocaleString('en-US'))

/*
  星标折线的坐标换算。三个要点：
  1) 横轴按"真实日期"定位，不按下标等距 —— 快照有 12-24 直接跳到 12-30 的空档，
     按下标等距会把"1 天涨 774"和"6 天涨 3,014"画成同样陡，等于说谎；
  2) 纵轴按 min/max 缩放并留 12% 顶空，否则二十万量级的线会贴着上下边框；
  3) 只有 1 个点时不算路径（除零），由模板走"攒不够点"的兜底文案。
*/
const CHART_W = 660
const CHART_H = 150
const PAD_L = 8
const PAD_R = 8
const PAD_B = 22
const gradId = `star-grad-${Math.floor(Math.random() * 100000)}`

const starTrend = computed(() => repo.value.starTrend || [])

const starPoints = computed(() => {
  const list = starTrend.value
  if (list.length < 2) return []
  const t0 = Date.parse(list[0].date)
  const t1 = Date.parse(list[list.length - 1].date)
  const span = Math.max(t1 - t0, 86400000)
  const vals = list.map((p) => Number(p.starCount))
  const min = Math.min(...vals)
  const max = Math.max(...vals)
  const gap = max - min || 1
  const top = min + gap * 1.12
  return list.map((p) => {
    const x = PAD_L + ((Date.parse(p.date) - t0) / span) * (CHART_W - PAD_L - PAD_R)
    const y = (CHART_H - PAD_B) - ((Number(p.starCount) - min) / (top - min)) * (CHART_H - PAD_B - 16)
    return { ...p, x, y }
  })
})

const linePath = computed(() =>
  starPoints.value.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' '),
)

const areaPath = computed(() => {
  const pts = starPoints.value
  if (!pts.length) return ''
  const base = CHART_H - PAD_B
  return `${linePath.value} L${pts[pts.length - 1].x.toFixed(1)} ${base} L${pts[0].x.toFixed(1)} ${base} Z`
})

// 首尾差值 + 跨了几天：比"涨了 48%"更好读，绝对值才是读者判断"值不值得现在看"的依据
const starDelta = computed(() => {
  const list = starTrend.value
  if (list.length < 2) return null
  return Number(list[list.length - 1].starCount) - Number(list[0].starCount)
})

const starSpanDays = computed(() => {
  const list = starTrend.value
  if (list.length < 2) return 0
  return Math.round((Date.parse(list[list.length - 1].date) - Date.parse(list[0].date)) / 86400000)
})

// 切换一条反馈：后端"有就删、没有就加"，前端只要把返回的 types 覆盖上去
const mark = async (key) => {
  fb.value = await toggleFeedback(
    Number(route.params.id),
    article.value ? article.value.articleId : null,
    key,
  )
  // 用户亲手点过「读过」（不管点成开还是关），都不再让自动判定插手：
  // 点成开 = 他自己确认了；点成关 = 后端已记 opt-out，这里也不必再发请求
  if (key === 'READ') stopWatch()
}

/* ---------------- 「读过」自动判定 ----------------
   点开 ≠ 读过。只有两类强信号才算：
   ① 可见状态下累计停留 ≥ 25s（切到后台就暂停计时，挂机不算）；
   ② 滚到底（≥90%）且已经待了 ≥8s（防止拖到底部凑数）。
   命中后调 /api/feedback/auto-read，那是幂等新增，不是 toggle——
   用 toggle 的话，同一仓库打开两次会"加一条、再删一条"互相抵消。 */
const READ_DWELL_MS = 25000
const READ_SCROLL_MS = 8000

let readTimer = null
let dwellMs = 0
let autoSent = false

const nearBottom = () => {
  const doc = document.documentElement
  const span = doc.scrollHeight - window.innerHeight
  if (span <= 0) return true // 一屏就装完：没有"往下滚"这回事，就当看完了
  return window.scrollY / span >= 0.9
}

const sendAutoRead = async () => {
  if (autoSent) return
  autoSent = true
  stopWatch()
  try {
    fb.value = await autoReadFeedback(
      Number(route.params.id),
      article.value ? article.value.articleId : null,
    )
  } catch (e) {
    // 网络抖一下不该让这次访问永远不记；重开计时，下一次命中再发
    autoSent = false
    startWatch()
    console.warn('自动标记读过失败', e)
  }
}

const onScroll = () => {
  if (dwellMs >= READ_SCROLL_MS && nearBottom()) sendAutoRead()
}

const startWatch = () => {
  if (readTimer) return
  readTimer = setInterval(() => {
    if (document.visibilityState !== 'visible') return
    dwellMs += 1000
    if (dwellMs >= READ_DWELL_MS || (dwellMs >= READ_SCROLL_MS && nearBottom())) sendAutoRead()
  }, 1000)
}

function stopWatch() {
  if (readTimer) {
    clearInterval(readTimer)
    readTimer = null
  }
  window.removeEventListener('scroll', onScroll)
}

// 证据等级四档配色：强→弱依次是青、天蓝、黄、灰
const levelClass = (lv) => {
  if (lv === 'STRONG') return 'level--strong'
  if (lv === 'MEDIUM') return 'level--medium'
  if (lv === 'WEAK') return 'level--weak'
  return 'level--none'
}

// 案例标题直接链到原始 Issue：读者想自己核证据时不用回详情页翻
const issueUrl = (c) =>
  `https://github.com/${repo.value.repoFullName}/issues/${c.issueNumber}`

onMounted(async () => {
  repo.value = await getRepoDetail(route.params.id, route.query.date)
  // 反馈状态单独拉：详情接口不关心"我标了什么"，两件事分开请求更清楚
  fb.value = await getFeedbackState(route.params.id)
  // 数据到位后再开始计时：进来先看骨架屏的那几秒不该算进"读过"
  startWatch()
  window.addEventListener('scroll', onScroll, { passive: true })
})

onBeforeUnmount(stopWatch)

</script>
