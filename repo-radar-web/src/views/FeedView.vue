<template>
  <div class="score-page dash">
    <!-- 页头：品牌定位（这是什么）+ 右侧主操作（对应参考图 My Bookings + Download report 的标题行）
         这里的一句话是"身份"，是首屏唯一的主标题，不是给数据配的装饰副标题；
         所以放大到 40px 当主体。标题下面不放任何解释句：规则、口径、证据类型都去页内看，
         首屏只留一句身份 + 一个主操作。 -->
    <header class="page-title dash-title dash-hero">
      <div class="dash-title-text">
        <span class="hero-kicker">RepoRadar · Daily OSS Observer</span>
        <h1>Read the <em>issues</em>, not the stars</h1>
      </div>
      <router-link class="dash-cta" to="/score">
        查看评分榜单
        <span class="cta-arrow" aria-hidden="true">→</span>
      </router-link>
    </header>

    <!--
      日期切换已移到右栏的「小日历」里（见下方 aside 顶部）。
      原来这里是一条通栏日期胶囊条 + 右侧「共 N 个项目 / 已发布」两个泡泡：
      ① 日期多起来会横向铺一串"一块一块"的方块，越占越宽，还不直观（看不出哪几天有刊期）；
      ② 右侧那两个数字和右栏「本期刊期」卡重复，删掉不丢信息。
      现在日期进日历、状态进刊期卡，这一条整块让给首屏内容。
    -->

    <!--
      仪表盘主体：左主栏（趋势图 + 本期入选卡片墙），右栏（历史常客 + 本期刊期卡）。
      参考图是「图表 + 列表 + 右侧推广卡」的工作台结构，配色仍全部取自本站令牌。
    -->
    <div class="dash-grid">
      <div class="dash-main">
        <!--
          本期速览：压成一条窄条。
          原来是一张大卡（三个大数字格 + 三条粗进度条，占掉 200+px 高），但内容只是"扫一眼就懂"的辅助数字，
          不值得占首屏。现在只剩"入选数 + 均分 + 三个维度"，横排成一行小字，整块 40 多像素高。
          候选数（47）已经去掉：那是流水线内部指标，读者看不到、也不关心，留在评分榜单页给调试用即可。
          日期不在这里重复（右栏小日历和刊期卡已经各写了一次）。

          【A/B 试点】带底色的三维度版本试过一次（section 加 is-tinted），三个彩色格子太抢眼、
          和下面的项目卡抢注意力，已按用户要求退回白底细线版。样式还留在 .stat-strip.is-tinted 作用域里，
          想再看一次就把 class 里的 is-tinted 加回去，不需要改别处。
        -->
        <section class="card stat-strip">
          <div class="ss-nums">
            <span class="ss-item ss-item--hl">
              <b>{{ avgTotalText }}</b>
              本期均分
            </span>
          </div>

          <div v-if="dims.some((d) => d.value != null)" class="ss-dims">
            <span
              v-for="d in dims"
              :key="d.key"
              class="ss-dim"
              :style="{ '--dim': d.color }"
            >
              <span class="ss-dim-name">{{ d.name }}</span>
              <span class="ss-track">
                <span class="ss-fill" :style="{ width: (d.value ?? 0) + '%', background: d.color }"></span>
              </span>
              <span class="ss-val">{{ d.value == null ? '-' : d.value.toFixed(1) }}</span>
            </span>
          </div>
          <span v-else class="ss-empty">这一天还没有评分明细，去「评分榜单」跑一次评分</span>
        </section>

        <template v-if="items.length">
          <div class="group-label">
            <span class="group-name">本期入选</span>
            <span class="group-count">{{ items.length }} 个</span>
          </div>

          <!--
            卡片墙：两列瀑布（长短不一，但顺序仍是 01→10）。
            做法是"左右交替入列"：头号卡通栏，剩下的第 2、4、6… 张进左列、第 3、5、7… 张进右列，
            两列各自竖向堆叠 → 高度自然错落、两列长度不等；读者按"左→右、左→右"扫，编号还是连续的。
            没有用 grid-template-rows: masonry，因为主流 Chrome 还不支持，靠交替入列才能出真瀑布。
          -->
          <section class="feed-mason">
            <router-link
              v-if="heroItem"
              class="feed-card feed-card--hero"
              :class="{ 'feed-card--l': true }"
              :to="detailTo(heroItem)"
            >
              <span class="fc-ghost" aria-hidden="true">{{ pad(heroItem.itemOrder) }}</span>

              <div class="fc-head">
                <span class="fc-rank">{{ pad(heroItem.itemOrder) }}</span>
                <span class="fc-flag">本期榜首</span>
                <span class="fc-score">{{ num(heroItem.totalScore) }}<em>分</em></span>
              </div>

              <!-- 项目名前面挂 owner 的 GitHub 头像：一眼看出"这是谁的项目"，比只读 owner/repo 一串字母快 -->
              <h3 class="fc-name">
                <RepoAvatar :full-name="heroItem.repoFullName" :size="34" />
                <span class="fc-name-text">{{ heroItem.repoFullName }}</span>
              </h3>

              <p class="fc-intro">{{ heroItem.oneLineIntro || '暂无一句话简介' }}</p>

              <!-- 速读三条：读者不点开就要能判断值不值得读。
                   老卡（WRITER_V1）没有这个字段，quickRead 是空数组，整块不渲染 ——
                   不补"暂无速读"之类的占位，避免把"没有数据"也说成一种状态 -->
              <ol v-if="heroItem.quickRead && heroItem.quickRead.length" class="fc-quick">
                <li v-for="(line, qi) in heroItem.quickRead" :key="qi">
                  <em class="fc-quick-i" aria-hidden="true">{{ String(qi + 1).padStart(2, '0') }}</em>
                  <span class="fc-quick-t">{{ line }}</span>
                </li>
              </ol>

              <div class="fc-tags">
                <span class="tag">{{ heroItem.learningLevelLabel || heroItem.learningLevel }}</span>
                <span class="tag">{{ heroItem.suitableLevelLabel || heroItem.suitableLevel }}</span>
                <span v-if="heroItem.estimatedTime" class="tag tag--time">{{ heroItem.estimatedTime }}</span>
                <span v-if="heroItem.caseCount" class="tag tag--cases">
                  {{ heroItem.caseCount }} 个排障案例<template v-if="heroItem.strongCaseCount"> · {{ heroItem.strongCaseCount }} 个证据充分</template>
                </span>
                <span v-else class="tag tag--none">暂无排障案例</span>
              </div>

              <div class="fc-foot">
                <span class="fc-star">★ {{ heroItem.starCount }}</span>
                <span class="fc-go">看详情<span class="chevron" aria-hidden="true"></span></span>
              </div>
            </router-link>

            <div v-for="(col, ci) in columns" :key="ci" class="feed-col">
              <router-link
                v-for="cell in col"
                :key="cell.it.articleId"
                class="feed-card"
                :class="'feed-card--' + cell.size"
                :to="detailTo(cell.it)"
              >
                <span class="fc-ghost" aria-hidden="true">{{ pad(cell.it.itemOrder) }}</span>

                <div class="fc-head">
                  <span class="fc-rank">{{ pad(cell.it.itemOrder) }}</span>
                  <span class="fc-score">{{ num(cell.it.totalScore) }}<em>分</em></span>
                </div>

                <h3 class="fc-name">
                  <RepoAvatar :full-name="cell.it.repoFullName" :size="26" />
                  <span class="fc-name-text">{{ cell.it.repoFullName }}</span>
                </h3>

                <p class="fc-intro">{{ cell.it.oneLineIntro || '暂无一句话简介' }}</p>

                <ol v-if="cell.it.quickRead && cell.it.quickRead.length" class="fc-quick">
                  <li v-for="(line, qi) in cell.it.quickRead" :key="qi">
                    <em class="fc-quick-i" aria-hidden="true">{{ String(qi + 1).padStart(2, '0') }}</em>
                    <span class="fc-quick-t">{{ line }}</span>
                  </li>
                </ol>

                <div class="fc-tags">
                  <span class="tag">{{ cell.it.learningLevelLabel || cell.it.learningLevel }}</span>
                  <span class="tag">{{ cell.it.suitableLevelLabel || cell.it.suitableLevel }}</span>
                  <span v-if="cell.it.estimatedTime" class="tag tag--time">{{ cell.it.estimatedTime }}</span>
                  <span v-if="cell.it.caseCount" class="tag tag--cases">
                    {{ cell.it.caseCount }} 个排障案例<template v-if="cell.it.strongCaseCount"> · {{ cell.it.strongCaseCount }} 个证据充分</template>
                  </span>
                  <span v-else class="tag tag--none">暂无排障案例</span>
                </div>

                <div class="fc-foot">
                  <span class="fc-star">★ {{ cell.it.starCount }}</span>
                  <span class="fc-go">看详情<span class="chevron" aria-hidden="true"></span></span>
                </div>
              </router-link>
            </div>
          </section>
        </template>

        <section v-else class="card list-card">
          <div class="list-empty">{{ issue.emptyReason || '加载中…' }}</div>
        </section>
      </div>

      <!-- 右栏：小日历（选刊期）+ 历史常客 TOP5 + 本期刊期信息卡 -->
      <aside class="dash-rail">
        <!--
          小日历替代了原来那条通栏日期胶囊条。
          日历的意义不只是"换个样子"：它把"哪几天有刊期"画成了一张图——
          有稿的日子带点、可选，没稿的日子灰掉不可点，读者一眼看到"这个月更新了几天"，
          而胶囊条只能从左到右一条条念出来。数据仍来自 /api/feed/dates（只有已发布的刊期）。
        -->
        <section class="card rail-card cal-card">
          <div class="cal-head">
            <button class="cal-nav" :disabled="!canPrev" @click="shiftMonth(-1)" aria-label="上个月">‹</button>
            <span class="cal-title">{{ calTitle }}</span>
            <button class="cal-nav" :disabled="!canNext" @click="shiftMonth(1)" aria-label="下个月">›</button>
          </div>

          <div class="cal-week">
            <span v-for="w in WEEK" :key="w">{{ w }}</span>
          </div>

          <div class="cal-days">
            <template v-for="c in cells" :key="c.key">
              <span v-if="!c.date" class="cal-day cal-day--blank"></span>
              <button
                v-else
                class="cal-day"
                :class="{ 'cal-day--on': c.selected, 'cal-day--live': c.available && !c.selected }"
                :disabled="!c.available"
                :aria-label="c.date"
                @click="pick(c.date)"
              >
                {{ c.day }}
              </button>
            </template>
          </div>
          <!-- 原来这里还有一行"带点的日子有刊期 · 共 N 期"：日历本身的底色已经把这件事说完了，
               再加一句解释等于用文字复述图形，删掉 -->
        </section>

        <section class="card rail-card">
          <div class="rail-head">
            <h3>历史常客</h3>
            <router-link class="rail-more" to="/score">完整榜单 ›</router-link>
          </div>

          <router-link
            v-for="(s, i) in topStats"
            :key="s.repoId"
            class="rail-row"
            :to="{ name: 'repo-detail', params: { id: s.repoId } }"
          >
            <span class="rail-rank">{{ i + 1 }}</span>
            <RepoAvatar :full-name="s.fullName" :size="20" />
            <span class="rail-name">{{ s.fullName }}</span>
            <span class="rail-count">{{ s.selectedCount }} 次</span>
          </router-link>

          <div v-if="!topStats.length" class="rail-empty">跑一次评分后，这里列出反复入选的仓库</div>
        </section>

        <section class="card rail-card rail-issue">
          <span class="rail-kicker">本期刊期</span>
          <div class="rail-date">
            {{ issue.date || '暂无刊期' }}
            <!-- 状态从原来日期条右侧那个"已发布"泡泡搬过来的，信息不丢 -->
            <span v-if="issue.publishStatus" class="rail-status">
              {{ issue.publishStatus === 'PUBLISHED' ? '已发布' : issue.publishStatus }}
            </span>
          </div>
          <p class="rail-desc">
            {{ issue.itemCount || 0 }} 个项目 · 累计 {{ totalCases }} 个排障案例
            <template v-if="strongCases"> · {{ strongCases }} 个证据充分</template>
          </p>
          <router-link class="rail-cta" to="/admin">去审核后台处理稿件</router-link>
        </section>
      </aside>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getDaily, getDates } from '../api/feed'
import RepoAvatar from '../components/RepoAvatar.vue'
import { getSelectStat, getDailyTrend, getRanking } from '../api/score'

const route = useRoute()
const router = useRouter()

const dates = ref([])
const issue = ref({ date: '', items: [], itemCount: 0, emptyReason: '' })
const items = ref([])
// 右栏历史常客、左栏趋势图：都是跨日期的只读数据，不随刊期切换重拉
const topStats = ref([])
const trend = ref([])

const num = (v) => (v == null ? '-' : Number(v).toFixed(2))
// 序号补两位：卡片上的 01/02 比 1/2 更像杂志目录，也不会因 9→10 抖动宽度
const pad = (v) => String(v ?? 0).padStart(2, '0')
// 卡片跳转统一走这里：日期跟着当前刊期走，避免两处写法漂移
const detailTo = (it) => ({ name: 'repo-detail', params: { id: it.repoId }, query: { date: issue.value.date } })

// 头号卡单独渲染（通栏、字号更大），剩下的进两列瀑布
const heroItem = computed(() => items.value[0] || null)

// 窄屏（单列）时两列瀑布没有意义，直接把全部剩余卡片塞进一列，保证顺序不乱
const narrow = ref(false)
const mq = window.matchMedia('(max-width: 700px)')
const onMq = (e) => {
  narrow.value = e.matches
}
narrow.value = mq.matches
mq.addEventListener('change', onMq)
onUnmounted(() => mq.removeEventListener('change', onMq))

/*
  瀑布分列：只按"列表下标"分，不按 itemOrder（后端排序字段脏了也不会带乱排布）。
  - 列：偶数下标进左列、奇数进右列 → 左右交替
  - 高低：l/m/s 按 3 循环，配合下面 CSS 的 min-height 与简介行数（4/3/2 行）
  这样两列既等宽又不同高，读起来是 01、02、03… 连续的，但视觉长短错落。
*/
const SIZE_CYCLE = ['l', 'm', 's']
const columns = computed(() => {
  const rest = items.value.slice(1)
  if (narrow.value) return [rest.map((it, i) => ({ it, size: SIZE_CYCLE[i % 3] }))]
  const cols = [[], []]
  rest.forEach((it, i) => {
    cols[i % 2].push({ it, size: SIZE_CYCLE[i % 3] })
  })
  return cols
})

// 最近一天的评分统计：候选/入选/均分三个数字都来自 /api/score/daily-trend
const latestTrend = computed(() => (trend.value.length ? trend.value[trend.value.length - 1] : null))
const avgTotalText = computed(() =>
  latestTrend.value?.avgTotal == null ? '-' : Number(latestTrend.value.avgTotal).toFixed(2)
)

// 三维度均分：只统计当期"入选"的那些行，落选项目不参与，
// 否则一堆 60~70 分的落选项会把均值拉低，看不出入选项目的真实水平
const ranking = ref([])
const avgOf = (rows, key) => {
  const vals = rows.map((r) => Number(r[key])).filter((v) => Number.isFinite(v))
  if (!vals.length) return null
  return vals.reduce((a, b) => a + b, 0) / vals.length
}
const dims = computed(() => {
  const rows = (ranking.value || []).filter((r) => Number(r.selected) === 1)
  return [
    { key: 'heat', name: '热度', value: avgOf(rows, 'heatScore'), color: 'var(--cyan)' },
    { key: 'health', name: '健康', value: avgOf(rows, 'healthScore'), color: 'var(--yellow)' },
    { key: 'learn', name: '学习', value: avgOf(rows, 'learningScore'), color: '#e07a9e' }
  ]
})

// 本期刊期的案例汇总，给右栏信息卡用
const totalCases = computed(() => items.value.reduce((sum, it) => sum + (Number(it.caseCount) || 0), 0))
const strongCases = computed(() => items.value.reduce((sum, it) => sum + (Number(it.strongCaseCount) || 0), 0))

// ---------- 右栏小日历（替代原来的日期胶囊条） ----------
// 周日打头，和系统日历一致；只当作表头用，不参与任何计算
const WEEK = ['日', '一', '二', '三', '四', '五', '六']
// 当前"看"的月份（YYYY-MM），和"选中"的刊期是两件事：可以翻到别的月份看，但选中日不变
const calMonth = ref('')

const calTitle = computed(() => {
  if (!calMonth.value) return '—'
  const [y, m] = calMonth.value.split('-')
  return `${y} 年 ${Number(m)} 月`
})

// 有刊期的日子集合：dates 是倒序的 ['2026-12-31','2026-12-30']，用 Set 做 O(1) 判断
const liveDates = computed(() => new Set(dates.value))

// 前后翻月的边界：只在"有刊期的最早月 ~ 最晚月"之间翻，翻到空月份没有意义
const monthRange = computed(() => {
  if (!dates.value.length) return null
  const sorted = [...dates.value].sort()
  return { min: sorted[0].slice(0, 7), max: sorted[sorted.length - 1].slice(0, 7) }
})
const canPrev = computed(() => !!monthRange.value && calMonth.value > monthRange.value.min)
const canNext = computed(() => !!monthRange.value && calMonth.value < monthRange.value.max)

const shiftMonth = (delta) => {
  if (!calMonth.value) return
  const [y, m] = calMonth.value.split('-').map(Number)
  const d = new Date(y, m - 1 + delta, 1)
  calMonth.value = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}

/*
  日历格子：先补月初空位，再排 1..月末。
  - available：这一天有已发布刊期 → 可点
  - selected：就是当前显示的这一期 → 高亮实色
  没刊期的日子不隐藏、只置灰：留着才能看出"这个月哪天没更新"，比直接不渲染更有信息量。
*/
const cells = computed(() => {
  if (!calMonth.value) return []
  const [y, m] = calMonth.value.split('-').map(Number)
  const lead = new Date(y, m - 1, 1).getDay()
  const daysInMonth = new Date(y, m, 0).getDate()
  const out = []
  for (let i = 0; i < lead; i++) out.push({ key: `blank-${i}`, day: '', date: '' })
  for (let d = 1; d <= daysInMonth; d++) {
    const date = `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`
    out.push({ key: date, day: d, date, available: liveDates.value.has(date), selected: date === issue.value.date })
  }
  return out
})

// 拉某一期：日期为空时后端自动给最新一期
const load = async (date) => {
  const data = await getDaily(date || undefined)
  issue.value = data
  items.value = data.items || []
  // 把当前期写回地址栏，刷新/分享都能停在同一天
  if (data.date) router.replace({ query: { date: data.date } })
  // 日历翻到"当前这一期"所在的月份：进页面/点日期之后，日历必须和右边内容对得上
  if (data.date) calMonth.value = data.date.slice(0, 7)
  // 速览卡的三维度均分跟着当期走，单独失败只影响这一张卡
  if (data.date) {
    getRanking(data.date, 50)
      .then((rows) => { ranking.value = rows || [] })
      .catch(() => { ranking.value = [] })
  }
}

const pick = (d) => load(d)

onMounted(async () => {
  // 先拿日期列表，再用地址栏里的 date（如果有）或最新一期；
  // 趋势和常客榜互不阻塞，单独失败不影响首页主内容
  dates.value = await getDates()
  await load(route.query.date)
  getSelectStat(5).then((d) => { topStats.value = d || [] }).catch(() => { topStats.value = [] })
  getDailyTrend(14).then((d) => { trend.value = d || [] }).catch(() => { trend.value = [] })
})
</script>

<style scoped>
.score-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

/* ---------- 页头标题行 ---------- */
.dash-title {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding: 2px 4px 0;
}

.dash-title-text {
  min-width: 0;
}

.dash-title-text p {
  margin: 6px 0 0;
}

/* ---------- 品牌定位区：首屏存在的理由就是这一句 ---------- */
.dash-hero {
  align-items: flex-start;
  padding: 4px 4px 2px;
}

/* 小字眉标：品牌名 + 站点属性，字距拉开当成"刊头"用，不承担说明职责 */
.hero-kicker {
  display: inline-block;
  margin-bottom: 7px;
  font-size: 11px;
  font-weight: 700;
  line-height: 16px;
  letter-spacing: 0.16em;
  text-transform: uppercase;
  color: var(--cyan-deep);
}

/*
  主标题接管全局 .page-title h1：全局那一版是 display:flex（左侧色条 + 文字并排），
  这里文字里有 <em> 数字，flex 会把"每天/10/个…"拆成三个匿名项、按 gap 11px 硬塞间距，
  所以改成块级 + 绝对定位色条，中间的文字才能按正常文本流排版。
*/
.dash-hero h1 {
  display: block;
  position: relative;
  padding-left: 18px;
  font-size: 44px;
  line-height: 54px;
  letter-spacing: -0.022em;
  color: var(--ink);
}

.dash-hero h1::before {
  position: absolute;
  left: 0;
  top: 50%;
  height: 76%;
  transform: translateY(-50%);
}

/* 数字单独上色：天蓝→玫红渐变（本站禁紫，玫红 #d4266f 是允许的强调色），视线先落在 10 上 */
.dash-hero h1 em {
  font-style: normal;
  font-weight: 800;
  background: linear-gradient(120deg, var(--cyan-deep) 8%, var(--magenta) 94%);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

/* 唯一一句补充：说清"凭什么值得读"，14.5px 而非 12px 灰字，避免又变成脚注 */

/* 主操作按钮：天蓝渐变胶囊，对应参考图的 Download report */
.dash-cta {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 11px 20px;
  border-radius: var(--ios-r-pill);
  background: linear-gradient(135deg, var(--cyan), var(--cyan-deep));
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  text-decoration: none;
  box-shadow: 0 14px 26px -14px rgba(26, 144, 178, 0.8);
  transition: transform 0.2s cubic-bezier(0.34, 1.4, 0.64, 1), box-shadow 0.2s ease;
}

.dash-cta:hover {
  transform: translateY(-2px) scale(1.03);
  box-shadow: 0 18px 32px -14px rgba(26, 144, 178, 0.85);
}

.cta-arrow {
  font-size: 15px;
  line-height: 1;
}

/* ---------- 仪表盘两栏 ---------- */
.dash-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 308px;
  gap: 18px;
  align-items: start;
}

.dash-main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.dash-rail {
  position: sticky;
  top: 82px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

/* 分组标签和卡片墙左对齐 */
.group-label {
  padding: 4px 2px 0;
  margin: 2px 0 0;
}

/* ---------- 本期速览：一条窄条 ---------- */
/* 内容只是"扫一眼"的辅助数字，所以不做卡内分格、不用大字号，整块控制在 40 多像素高 */
.stat-strip {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
  padding: 11px 18px;
}

.ss-nums {
  display: flex;
  align-items: baseline;
  gap: 0;
}

/* 三个数字用竖线分隔（比"·"干净），分隔线用 padding + border 实现，避免多一个空标签 */
.ss-item {
  display: inline-flex;
  align-items: baseline;
  gap: 5px;
  font-size: 12.5px;
  line-height: 18px;
  color: var(--ink-3);
  white-space: nowrap;
}

.ss-item + .ss-item {
  margin-left: 14px;
  padding-left: 14px;
  border-left: 1px solid var(--line);
}

.ss-item b {
  font-size: 18px;
  line-height: 22px;
  font-weight: 700;
  letter-spacing: -0.01em;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

/* 入选数用天蓝强调：它是这条里唯一"当天结果"性质的数字 */
.ss-item--hl b {
  color: var(--cyan-deep);
}

/* 三维度吃掉数字右边的剩余宽度，并且当"三个小格子"来做：
   每个格子等分、格子间用竖线分隔，名字—条子—分值一行排开，
   这样它读起来是"本期质量的三项指标"，而不是贴在右边的一串小字 */
.ss-dims {
  display: flex;
  align-items: center;
  gap: 0;
  flex: 1;
  min-width: 0;
  padding-left: 18px;
  border-left: 1px solid var(--line);
}

.ss-dim {
  display: flex;
  align-items: center;
  gap: 9px;
  flex: 1;
  min-width: 0;
  padding-left: 18px;
}

.ss-dim + .ss-dim {
  border-left: 1px solid var(--line);
}

.ss-dim-name {
  flex-shrink: 0;
  font-size: 12.5px;
  line-height: 17px;
  color: var(--ink-2);
}

/* 条子加粗到 6px：它现在是这一行里唯一的图形元素，4px 在这个尺寸上太细、看不出量级；
   不设 max-width，让它吃掉格子内剩余宽度，否则每个格子尾巴会留一段空档、三组看起来不齐 */
.ss-track {
  flex: 1;
  min-width: 40px;
  height: 6px;
  border-radius: 999px;
  background: rgba(130, 102, 84, 0.12);
  overflow: hidden;
}

.ss-fill {
  display: block;
  height: 100%;
  border-radius: 999px;
  transition: width 0.5s cubic-bezier(0.22, 1, 0.36, 1);
}

/* 分值提到 15px/700：三维度是这条里读者真正会比对的数，要比标签更抢眼 */
.ss-val {
  flex-shrink: 0;
  font-size: 15px;
  line-height: 19px;
  font-weight: 700;
  letter-spacing: -0.01em;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.ss-empty {
  font-size: 13px;
  line-height: 18px;
  color: var(--ink-2);
}

/* ---------- A/B 试点：三维度各带一层同色淡底（去掉模板上的 is-tinted 即回退） ---------- */
/* 色值不写死：模板把每条的 d.color 通过内联 --dim 传进来，这里用 color-mix 调淡，
   这样热度/健康/学习以后换色只改 dims 里的 color，不用同步第二处 */
.stat-strip.is-tinted .ss-dims {
  padding-left: 0;
  border-left: none;
  gap: 8px;
}

.stat-strip.is-tinted .ss-dim {
  padding: 6px 12px;
  /* 10px 圆角：比 pill 的 14px 更像"指标格"，否则三个彩色胶囊看着像标签筛选项 */
  border-radius: 10px;
  background: color-mix(in srgb, var(--dim) 9%, transparent);
  border: 1px solid color-mix(in srgb, var(--dim) 18%, transparent);
}

/* 格子已经有整圈边框了，再把相邻那条竖线去掉，否则左边会双线 */
.stat-strip.is-tinted .ss-dim + .ss-dim {
  border-left: 1px solid color-mix(in srgb, var(--dim) 18%, transparent);
}

/* 有色底之后条子的灰槽会脏，换成"同色的极淡槽"，未填部分仍然看得出是同一条 */
.stat-strip.is-tinted .ss-track {
  background: color-mix(in srgb, var(--dim) 16%, rgba(130, 102, 84, 0.08));
}

/* ---------- 卡片墙：两列瀑布（长短不一，顺序不变） ---------- */
/* 外层只是"头号卡 + 两个列容器"的栅格；真正的高度错落发生在 .feed-col 内部：
   每列是竖向 flex，卡片按自己的 min-height 定高，所以两列底边不齐 —— 这才是瀑布感。 */
.feed-mason {
  display: grid;
  grid-template-columns: 1fr 1fr;
  align-items: start;
  gap: 14px;
  padding: 0 2px;
}

.feed-col {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

.feed-card {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 9px;
  min-height: 228px;
  padding: 19px 19px 14px;
  border-radius: var(--ios-r-xl);
  border: 1px solid var(--line);
  background:
    radial-gradient(90% 120% at 6% -34%, rgba(45, 182, 214, 0.18), transparent 64%),
    radial-gradient(60% 100% at 104% 120%, rgba(212, 38, 111, 0.07), transparent 66%),
    rgba(255, 253, 250, 0.74);
  -webkit-backdrop-filter: var(--glass-blur);
  backdrop-filter: var(--glass-blur);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.94);
  color: inherit;
  text-decoration: none;
  -webkit-tap-highlight-color: transparent;
  overflow: hidden;
  /* 过冲回弹：transform 用带 1.4 过冲的贝塞尔，抬起时略微超过目标值再收回，手感比线性更"有弹性" */
  transition: transform 0.26s cubic-bezier(0.34, 1.4, 0.64, 1),
    box-shadow 0.26s ease, border-color 0.18s ease;
}

/* 悬浮时"玻璃被抬起来"的两层：
   ::after 是一层白色霜面，hover 时淡入 → 卡片从半透明变磨砂更浓，字反而更清楚；
   ::before 是一道斜向高光，hover 时从左扫到右，像玻璃反了一下光。
   两层都在 z-index:0，正文各块是 z-index:1，所以不会盖住内容。 */
.feed-card::after {
  content: '';
  position: absolute;
  inset: 0;
  z-index: 0;
  border-radius: inherit;
  pointer-events: none;
  /* 霜面 + 左上角一圈天蓝光晕：hover 时淡入，卡片像"被灯打亮"，比单纯变白更有呼吸感 */
  background: radial-gradient(72% 130% at 6% -26%, rgba(45, 182, 214, 0.24), transparent 62%),
    linear-gradient(158deg, rgba(255, 255, 255, 0.62), rgba(255, 253, 250, 0.5) 62%, rgba(255, 255, 255, 0.38));
  opacity: 0;
  transition: opacity 0.3s ease;
}

.feed-card::before {
  content: '';
  position: absolute;
  inset: -35% -20%;
  /* 高光要压在霜面之上、正文之下：z-index:0 的 ::after 打底，这里用 1，正文各块也是 1 且在 DOM 里更靠后，所以字仍在上层 */
  z-index: 1;
  pointer-events: none;
  background: linear-gradient(
    104deg,
    transparent 36%,
    rgba(255, 255, 255, 0.78) 47%,
    rgba(255, 255, 255, 0.3) 56%,
    transparent 66%
  );
  opacity: 0;
  transform: translateX(-50%);
  transition: opacity 0.36s ease, transform 1s cubic-bezier(0.22, 1, 0.36, 1);
}

.feed-card:hover,
.feed-card:focus-visible {
  /* 抬起 + 放大：位移和放大都给足，才看得出"弹出来"；过冲由 1.4 的贝塞尔产生 */
  transform: translateY(-11px) scale(1.042);
  border-color: rgba(45, 182, 214, 0.6);
  /* 四层阴影：远距离天蓝环境光 + 接触阴影 + 1px 天蓝描边 + 内高光 */
  box-shadow: 0 42px 70px -30px rgba(26, 144, 178, 0.42),
    0 18px 30px -18px rgba(122, 92, 70, 0.32),
    0 0 0 1px rgba(45, 182, 214, 0.32),
    inset 0 1px 0 rgba(255, 255, 255, 1);
  -webkit-backdrop-filter: saturate(170%) blur(44px);
  backdrop-filter: saturate(170%) blur(44px);
  z-index: 5;
  outline: none;
}

.feed-card:hover::after,
.feed-card:focus-visible::after {
  opacity: 1;
}

.feed-card:hover::before,
.feed-card:focus-visible::before {
  opacity: 1;
  transform: translateX(34%);
}

/* 信息层级：悬浮时只做三件事——水印序号浮上来一点、标题加深、箭头前移；
   其余文字颜色一律不动，避免鼠标一动整卡都在闪 */
.feed-card:hover .fc-ghost {
  color: rgba(45, 182, 214, 0.11);
}

.feed-card:hover .fc-name {
  color: #241d1a;
}

.feed-card:hover .fc-go .chevron {
  transform: translateX(2px) rotate(-45deg);
}

/* hover 时底部那条分隔线也跟着亮一点，把"卡片被激活"这个状态收口 */
.feed-card:hover .fc-foot {
  border-top-color: rgba(45, 182, 214, 0.3);
}

/* 标签是次级信息，悬浮时压一点透明度，让"分数 + 仓库名 + 一句话"这条主链更干净 */
.feed-card:hover .fc-tags {
  opacity: 0.78;
}

.fc-tags {
  transition: opacity 0.26s ease;
}

.feed-card:hover .fc-score {
  color: var(--cyan-deep);
}

.feed-card:active {
  transform: translateY(-3px) scale(1.012);
}

.fc-ghost {
  transition: color 0.3s ease;
}

.fc-name {
  transition: color 0.2s ease;
}

.fc-go .chevron {
  transition: transform 0.24s cubic-bezier(0.34, 1.4, 0.64, 1);
}

.fc-foot {
  transition: border-color 0.24s ease;
}

.fc-score {
  transition: color 0.24s ease;
}

/* 尊重系统的"减少动态效果"：关掉位移/扫光，只留边框与阴影变化 */
@media (prefers-reduced-motion: reduce) {
  .feed-card,
  .feed-card:hover,
  .feed-card:active {
    transform: none;
  }

  .feed-card::before {
    display: none;
  }
}

.fc-ghost {
  position: absolute;
  right: 12px;
  top: 52%;
  transform: translateY(-50%);
  font-size: 82px;
  line-height: 0.9;
  font-weight: 700;
  letter-spacing: -0.06em;
  color: rgba(45, 182, 214, 0.055);
  pointer-events: none;
  user-select: none;
  font-variant-numeric: tabular-nums;
}

.fc-head {
  display: flex;
  align-items: center;
  gap: 9px;
  position: relative;
  z-index: 1;
}

.fc-rank {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 36px;
  height: 25px;
  padding: 0 9px;
  border-radius: var(--ios-r-pill);
  font-size: 12.5px;
  font-weight: 600;
  letter-spacing: 0.06em;
  color: var(--cyan-deep);
  background: var(--cyan-tint);
  font-variant-numeric: tabular-nums;
}

.fc-flag {
  padding: 3px 9px;
  border-radius: var(--ios-r-pill);
  font-size: 11.5px;
  font-weight: 600;
  line-height: 1.2;
  color: var(--magenta-deep);
  background: rgba(242, 167, 195, 0.32);
  white-space: nowrap;
}

.fc-score {
  margin-left: auto;
  /* 项目名加到 21 后，分数也跟着提到 24，否则两者一样重、视线没有落点 */
  font-size: 24px;
  line-height: 27px;
  font-weight: 700;
  letter-spacing: -0.03em;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.fc-score em {
  margin-left: 2px;
  font-size: 11px;
  font-style: normal;
  font-weight: 500;
  color: var(--ink-3);
}

.fc-name {
  position: relative;
  z-index: 1;
  margin: 0;
  /* 项目名是卡片的视觉主体：字号从 18 提到 21、字重 600→700，配合更紧的字距，标题更"立"起来 */
  font-size: 21px;
  line-height: 27px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--ink);
  /* 名字左边多了一枚 owner 头像，所以 h3 从"截断盒子"改成"横向排布"，
     截断交给里面的 .fc-name-text，头像自己不会被压扁 */
  display: flex;
  align-items: flex-start;
  gap: 9px;
}

.fc-name .repo-avatar {
  /* 27px 行高的第一行比头像中线略高一点，抬 1px 让图标和首行文字看起来同高 */
  margin-top: 1px;
}

.fc-name-text {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  line-clamp: 2;
}

.fc-intro {
  position: relative;
  z-index: 1;
  margin: 0;
  /* 简介不截断、不预留高度：整段话完整显示（用户明确要求"介绍能显示完全"），
     卡片高度就由简介文字自己撑开 —— 这正好也是两列瀑布"长短不一"的来源，
     不再需要靠行数 clamp 假装出高低差 */
  min-height: 0;
  font-size: 13.5px;
  line-height: 20px;
  color: var(--ink-2);
  overflow-wrap: anywhere;
}

/* 速读三条：卡片的"判断层"，放在一句话定位下面、标签上面。
   为什么用虚线细线 + 无底色，而不是再加一块色板：卡片本身已经有渐变光斑，
   再叠色板会和标签、脚注抢层级；一条细线就足够把"作者写的简介"和"系统给的速读"分开。 */
.fc-quick {
  position: relative;
  z-index: 1;
  margin: 11px 0 0;
  padding: 10px 0 0;
  border-top: 1px dashed rgba(130, 102, 84, 0.2);
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.fc-quick li {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  font-size: 12.5px;
  line-height: 19px;
  color: var(--ink-2);
}

/* 序号用表格数字 + 固定宽度：三条的正文左边缘必须齐，不然读起来像散落的碎片 */
.fc-quick-i {
  flex: 0 0 auto;
  width: 16px;
  margin-top: 1px;
  font-style: normal;
  font-size: 10.5px;
  line-height: 17px;
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.02em;
  color: var(--cyan-deep);
  opacity: 0.75;
}

.fc-quick-t {
  flex: 1;
  min-width: 0;
  overflow-wrap: anywhere;
}

/* 大卡（头号 + l 档）字大一号，跟它自己的简介字号保持同一档差 */
.feed-card--hero .fc-quick li,
.feed-card--l .fc-quick li {
  font-size: 13.5px;
  line-height: 20px;
}

.fc-tags {
  position: relative;
  z-index: 1;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: auto;
}

.fc-tags .tag {
  padding: 4px 9px;
  font-size: 11.5px;
  line-height: 1;
}

.fc-foot {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 12px;
  padding-top: 11px;
  border-top: 1px solid rgba(130, 102, 84, 0.12);
}

.fc-star {
  font-size: 12.5px;
  color: rgba(58, 47, 42, 0.56);
  font-variant-numeric: tabular-nums;
}

.fc-go {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--cyan-deep);
}

.fc-go .chevron {
  width: 7px;
  height: 7px;
  border-right: 1.6px solid var(--cyan-deep);
  border-bottom: 1.6px solid var(--cyan-deep);
  transform: rotate(-45deg);
}

/* 头号卡本身跨两格、宽度接近主栏上限，放大到 1.042 会压到右栏卡片，单独收一点 */
.feed-card--hero:hover,
.feed-card--hero:focus-visible {
  transform: translateY(-9px) scale(1.018);
}

/* 头号卡本身已有更浓的蓝色光斑，霜面减半，免得把渐变盖平 */
.feed-card--hero:hover::after,
.feed-card--hero:focus-visible::after {
  opacity: 0.55;
}

/* 三档只差在字号与内边距，不再靠行数 clamp 制造高低差 ——
   简介现在整段完整显示，卡片高度天然随文字长短变化，正是"长短不一"的来源。
   l 档字更大（名 26 / 简介 15px），同样一段话在 l 档占的行数更多，所以它基本上必然更高。 */
.feed-card--m .fc-intro {
  min-height: 0;
}

.feed-card--l {
  padding: 22px 22px 16px;
}

.feed-card--l .fc-name {
  font-size: 26px;
  line-height: 34px;
  gap: 10px;
}

.feed-card--l .fc-score {
  font-size: 26px;
  line-height: 30px;
}

.feed-card--l .fc-intro {
  min-height: 0;
  font-size: 15px;
  line-height: 25px;
}

.feed-card--l .fc-ghost {
  font-size: 128px;
}

/* 头号卡在两个列容器之外，直接占满整行 */
.feed-card--hero {
  grid-column: 1 / -1;
}

/* 头号卡跨两格（主栏宽度够两列时才生效，断点跟着两栏布局走） */
@media (min-width: 1180px) {
  .feed-card--hero {
    grid-column: 1 / -1;
    min-height: 286px;
    padding: 24px 26px 18px;
    border-color: rgba(45, 182, 214, 0.5);
    background:
      radial-gradient(70% 130% at 2% -40%, rgba(45, 182, 214, 0.26), transparent 62%),
      radial-gradient(58% 120% at 104% 118%, rgba(242, 167, 195, 0.24), transparent 64%),
      rgba(255, 253, 250, 0.8);
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.96),
      0 14px 34px -24px rgba(26, 144, 178, 0.55);
  }

  .feed-card--hero .fc-rank {
    height: 28px;
    min-width: 42px;
    font-size: 13.5px;
    color: #fff;
    background: linear-gradient(135deg, var(--cyan), var(--cyan-deep));
    box-shadow: 0 8px 18px -10px rgba(26, 144, 178, 0.75);
  }

  .feed-card--hero .fc-score {
    font-size: 32px;
    line-height: 36px;
  }

  .feed-card--hero .fc-name {
    /* 头号卡项目名继续放大到 28，与普通卡的 21 保持清晰的层级差 */
    font-size: 28px;
    line-height: 36px;
    gap: 12px;
  }

  .feed-card--hero .fc-intro {
    font-size: 15px;
    line-height: 23px;
    /* 不再预留三行高度：简介说完就完，剩下的呼吸感交给 min-height:286 兜着 */
    min-height: 0;
  }

  .feed-card--hero .fc-ghost {
    right: 22px;
    font-size: 140px;
    color: rgba(45, 182, 214, 0.07);
  }
}

/* ---------- 右栏 ---------- */
.rail-card {
  padding: 15px 15px 13px;
}

.rail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.rail-head h3 {
  margin: 0;
  font-size: 15px;
  line-height: 21px;
  font-weight: 600;
  color: var(--ink);
}

.rail-more {
  font-size: 12px;
  font-weight: 600;
  color: var(--cyan-deep);
  text-decoration: none;
  white-space: nowrap;
}

.rail-more:hover {
  text-decoration: underline;
}

.rail-row {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 8px 8px;
  border-radius: 12px;
  color: inherit;
  text-decoration: none;
  transition: background 0.16s ease, transform 0.16s ease;
}

.rail-row + .rail-row {
  margin-top: 1px;
}

.rail-row:hover {
  background: rgba(255, 255, 255, 0.92);
  transform: translateX(2px);
}

.rail-rank {
  flex-shrink: 0;
  width: 18px;
  text-align: center;
  font-size: 12px;
  color: var(--ink-3);
  font-variant-numeric: tabular-nums;
}

.rail-name {
  flex: 1;
  min-width: 0;
  font-size: 13.5px;
  line-height: 18px;
  font-weight: 500;
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rail-count {
  flex-shrink: 0;
  padding: 3px 9px;
  border-radius: var(--ios-r-pill);
  background: var(--cyan-tint);
  color: var(--cyan-deep);
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.rail-empty {
  padding: 18px 8px 10px;
  font-size: 12.5px;
  line-height: 18px;
  color: var(--ink-3);
  text-align: center;
}

/* 刊期信息卡：浅蓝粉渐变底，呼应参考图右下角的推广卡 */
.rail-issue {
  background:
    radial-gradient(90% 130% at 0% 0%, rgba(45, 182, 214, 0.18), transparent 60%),
    radial-gradient(90% 130% at 100% 100%, rgba(242, 167, 195, 0.3), transparent 62%),
    rgba(255, 253, 250, 0.78);
}

.rail-kicker {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.12em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.rail-date {
  margin-top: 4px;
  font-size: 26px;
  line-height: 32px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.rail-desc {
  margin: 6px 0 0;
  font-size: 12.5px;
  line-height: 18px;
  color: var(--ink-2);
}

.rail-cta {
  display: block;
  margin-top: 13px;
  padding: 10px 12px;
  border-radius: var(--ios-r-pill);
  background: linear-gradient(135deg, var(--cyan), var(--cyan-deep));
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  text-align: center;
  text-decoration: none;
  box-shadow: 0 12px 22px -14px rgba(26, 144, 178, 0.8);
  transition: transform 0.18s cubic-bezier(0.34, 1.4, 0.64, 1);
}

.rail-cta:hover {
  transform: translateY(-1px) scale(1.02);
}

/* ---------- 右栏小日历（替代原日期胶囊条） ---------- */
.cal-card {
  padding: 13px 14px 11px;
}

.cal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.cal-title {
  font-size: 13.5px;
  font-weight: 650;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

/* 翻月箭头：禁用时只降不透明，不消失，避免布局跳一下 */
.cal-nav {
  width: 22px;
  height: 22px;
  padding: 0;
  border: 0;
  border-radius: var(--ios-r-pill);
  background: var(--fill);
  color: var(--ink-2);
  font-size: 13px;
  line-height: 1;
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease;
}

.cal-nav:hover:not(:disabled) {
  background: var(--cyan-tint);
  color: var(--cyan-deep);
}

.cal-nav:disabled {
  opacity: 0.3;
  cursor: default;
}

.cal-week,
.cal-days {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 2px;
}

.cal-week span {
  padding-bottom: 4px;
  text-align: center;
  font-size: 10.5px;
  color: var(--ink-3);
}

/* 格子用小方块而不是圆形：方块更像"日期格"，圆形在这套 iOS 外观里会被读成按钮 */
.cal-day {
  display: block;
  width: 100%;
  aspect-ratio: 1 / 1;
  padding: 0;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--ink-3);
  font-size: 11.5px;
  font-variant-numeric: tabular-nums;
  line-height: 1;
  cursor: default;
}

/* 有刊期但要等选中：淡青底 + 深青字，和"没刊期"明显区分 */
.cal-day--live {
  background: var(--cyan-tint);
  color: var(--cyan-deep);
  font-weight: 600;
  cursor: pointer;
}

.cal-day--live:hover {
  background: rgba(45, 182, 214, 0.28);
}

/* 当前这一期：实色青蓝，一眼看到自己在哪一天 */
.cal-day--on {
  background: var(--cyan);
  color: #fff;
  font-weight: 700;
  cursor: pointer;
}

.cal-day--blank {
  cursor: default;
}

/* 刊期状态小标（从删掉的日期条搬过来） */
.rail-status {
  margin-left: 8px;
  padding: 2px 8px;
  border-radius: var(--ios-r-pill);
  background: var(--cyan-tint);
  color: var(--cyan-deep);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0;
  vertical-align: middle;
}

/* ---------- 工具条 / 空态 / 脚注 ---------- */
.list-empty {
  padding: 36px 18px;
  text-align: center;
  font-size: 15px;
  line-height: 20px;
  color: var(--ink-2);
}

/* ---------- 响应式：窄屏右栏下沉，卡片单列 ---------- */
@media (max-width: 1080px) {
  .dash-grid {
    grid-template-columns: 1fr;
  }

  .dash-rail {
    position: static;
    display: grid;
    grid-template-columns: 1fr 1fr;
    align-items: start;
  }
}

@media (max-width: 700px) {
  /* 单列：JS 侧在同一个断点把卡片全部塞进一列，这里只需把栅格收成一列，
     否则只剩半宽（右列是空的） */
  .feed-mason {
    grid-template-columns: 1fr;
    gap: 12px;
  }

  .feed-col {
    gap: 12px;
  }

  /* 窄屏主标题降档：44px 在手机上会折成三四行，28px 还能保住"一眼是啥" */
  .dash-hero h1 {
    padding-left: 15px;
    font-size: 28px;
    line-height: 36px;
  }

  /* 窄屏：速览条换行，三维度从"右对齐"改成"整行铺开"，不然会被数字组挤到边缘 */
  .stat-strip {
    gap: 10px 14px;
    padding: 11px 14px;
  }

  .ss-dims {
    margin-left: 0;
    width: 100%;
    gap: 10px;
  }

  .ss-track {
    flex: 1;
    width: auto;
  }

  .rail-card,
  .cal-card {
    padding: 13px 14px;
  }

  .feed-card {
    min-height: 0;
    padding: 18px 18px 14px;
    border-radius: var(--ios-r-lg);
  }

  .feed-card:hover {
    transform: none;
  }

  .fc-intro {
    min-height: 0;
  }

  .fc-ghost {
    font-size: 72px;
  }

  .dash-rail {
    grid-template-columns: 1fr;
  }

  .lg-tip {
    margin-left: 0;
  }
}
</style>
