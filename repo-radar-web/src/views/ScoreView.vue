<template>
  <div class="score-page">
    <!-- 页面大标题（不写副标题：权重公式和日期在下面的工具条里都有） -->
    <header class="page-title">
      <h1>评分榜单</h1>
    </header>

    <!-- 工具条：选日期 + 重跑 + 刷新 + 当日摘要（奶油玻璃 + 暖色弥散光斑） -->
    <section class="card toolbar">
      <div class="toolbar-left">
        <el-date-picker
          v-model="date"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="选择日期"
          :clearable="false"
          @change="loadRanking"
        />
        <el-button type="primary" :loading="running" @click="handleRun">重跑评分</el-button>
        <el-button :loading="loading" @click="loadRanking">刷新</el-button>
      </div>
      <div class="toolbar-right" v-if="runResult">
        <span class="pill">候选 {{ runResult.candidateCount }}</span>
        <span class="pill pill--hl">入选 {{ runResult.selectedCount }}</span>
        <span class="pill">{{ runResult.ruleVersion }}</span>
        <span class="pill">{{ runResult.costMs }} ms</span>
      </div>
    </section>

    <!-- 按「入选 / 其余候选」分成两个分组：分组标签在卡外，是 inset grouped 列表的标准写法 -->
    <template v-for="group in groups" :key="group.key">
      <div class="group-label">
        <span class="group-name">{{ group.label }}</span>
        <span class="group-count">{{ group.rows.length }} 个</span>
      </div>

      <section class="card list-card" v-loading="loading && group.key === groups[0].key">
        <a
          v-for="row in group.rows"
          :key="row.repoId"
          class="ios-row score-row"
          :class="{ 'score-row--flat': !row.spark }"
          :href="'https://github.com/' + row.fullName"
          target="_blank"
          rel="noreferrer"
        >
          <span class="rank" :class="rankClass(row.rank)">{{ row.rank }}</span>

          <div class="row-main">
            <div class="row-title">
              <RepoAvatar :full-name="row.fullName" :size="24" />
              <span class="repo">{{ row.fullName }}</span>
            </div>
            <div class="row-sub">
              {{ row.language || '未知语言' }} · ★ {{ row.starCount }}
              <span v-if="Number(row.riskPenalty) > 0" class="minus">
                · 风险 −{{ num(row.riskPenalty) }}
              </span>
            </div>
          </div>

          <!--
            迷你星标折线：行宽了以后仓库名和分数之间空出一大片，
            这里放"最近涨得快不快"。数据来自榜单接口的 starTrend（同一张每日快照表），
            点数不足 2 个时整块不渲染——一个点连不成趋势。
            线本身横向铺满剩余宽度（preserveAspectRatio="none"），描边靠 non-scaling-stroke 保持 1.8px 不跟着拉粗
          -->
          <div v-if="row.spark" class="row-trend">
            <svg class="spark" :viewBox="`0 0 ${SPARK_W} ${SPARK_H}`" preserveAspectRatio="none" role="img"
                 :aria-label="`${row.fullName} 星标趋势：${row.spark.from} 到 ${row.spark.to}，共 ${row.spark.delta >= 0 ? '涨' : '跌'} ${Math.abs(row.spark.delta)}`">
              <path :d="row.spark.area" class="spark-area" />
              <path :d="row.spark.line" class="spark-line" vector-effect="non-scaling-stroke" />
              <path :d="row.spark.tip" class="spark-tip" vector-effect="non-scaling-stroke" />
              <title>{{ row.spark.from }} → {{ row.spark.to }}：{{ row.spark.delta >= 0 ? '+' : '' }}{{ fmt(row.spark.delta) }} ★</title>
            </svg>
            <span class="spark-cap">
              <b :class="{ 'is-down': row.spark.delta < 0 }">
                {{ row.spark.delta >= 0 ? '+' : '' }}{{ fmt(row.spark.delta) }}
              </b>
              <span class="spark-days">{{ row.spark.days }} 天</span>
            </span>
          </div>

          <!--
            只有 1 条快照的仓库画不出趋势线（一个点连不成线），但这一格不能塌：
            它一塌，后面的分数列就往上贴，跟其它行对不齐。所以留同宽的空线格，
            线位置放一条虚线 + 一句「仅 1 天数据」，把"为什么没线"标在行内。
          -->
          <div v-else class="row-trend row-trend--flat">
            <span class="spark-flat-line" aria-hidden="true"></span>
            <span class="spark-cap">
              <span class="spark-none">仅 1 天数据</span>
            </span>
          </div>

          <div class="row-score">
            <span class="total">{{ num(row.totalScore) }}</span>
            <span class="score-sub">
              {{ num(row.heatScore) }} · {{ num(row.healthScore) }} · {{ num(row.learningScore) }}
            </span>
          </div>

          <span class="chevron" aria-hidden="true"></span>
        </a>
      </section>
    </template>

    <section v-if="!groups.length" class="card list-card">
      <div class="list-empty">这一天还没有评分，点「重跑评分」生成</div>
    </section>

    <!--
      历史入选榜（V3 统计表）：这一块和上面的"当日榜"是两个维度——
      上面看"今天谁进了"，这里看"谁反复进"。
      数据不随日期选择器变，永远看整段历史，所以不跟着 date 走
    -->
    <div class="group-label group-label--stat">
      <span class="group-name">历史入选榜</span>
      <span class="group-count">{{ stats.length }} 个常客</span>
    </div>

    <section class="card stat-card">
      <div v-if="!stats.length" class="list-empty">还没有入选记录，跑一次评分会自动统计</div>
      <router-link
        v-for="(s, i) in stats"
        :key="s.repoId"
        class="stat-row"
        :to="{ name: 'repo-detail', params: { id: s.repoId } }"
      >
        <span class="stat-rank">{{ i + 1 }}</span>
        <span class="stat-count">{{ s.selectedCount }}<em>次</em></span>
        <RepoAvatar :full-name="s.fullName" :size="22" />
        <div class="stat-main">
          <span class="repo">{{ s.fullName }}</span>
          <span class="stat-sub">
            {{ s.firstSelectedDate }} → {{ s.lastSelectedDate }}
            <span class="dot-sep">·</span>{{ s.language || '未知语言' }}
            <span class="dot-sep">·</span>★ {{ s.starCount }}
          </span>
        </div>
        <span class="chevron" aria-hidden="true"></span>
      </router-link>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { runScore, getRanking, getSelectStat } from '../api/score'
import RepoAvatar from '../components/RepoAvatar.vue'
import { confirmAction } from '../utils/confirmDialog'

// 默认看今天
const date = ref(new Date().toISOString().slice(0, 10))
const rows = ref([])
// 历史入选榜（V3 统计）：和当日榜分开存，切日期不用重拉
const stats = ref([])
const runResult = ref(null)
const loading = ref(false)
const running = ref(false)

// 分数统一保留两位，null 安全
const num = (v) => (v == null ? '-' : Number(v).toFixed(2))
// 千分位必须显式指定 en-US：默认 locale 在部分环境会给中文分隔符，225794 读不出量级
const fmt = (v) => Number(v ?? 0).toLocaleString('en-US')

// 迷你折线的画布：宽固定 128（行高 62 里塞得下一张 32 高的线），坐标自己算，不用图表库
const SPARK_W = 128
const SPARK_H = 32
const SPARK_PAD = 3

/**
 * 把一条 starTrend 算成可直接渲染的几何。
 * 三个要点和详情页大图完全一致：
 * 1）横轴按真实日期比例定位，不按下标等距——快照经常断档（12-24 直接跳到 12-30），
 *    等距会把"1 天涨 1754"和"6 天涨 4313"画成一样陡，等于在图里说谎；
 * 2）纵轴 min/max 并留 12% 顶空，否则大数仓库的线会贴边，斜率看不出来；
 * 3）点数 < 2 直接返回 null（span 为 0 会除零，一个点也连不成趋势）。
 */
function buildSpark(trend) {
  const list = trend || []
  if (list.length < 2) return null
  const t0 = Date.parse(list[0].date)
  const t1 = Date.parse(list[list.length - 1].date)
  const span = Math.max(t1 - t0, 86400000)
  const vals = list.map((p) => Number(p.starCount))
  const min = Math.min(...vals)
  const max = Math.max(...vals)
  const top = min + (max - min || 1) * 1.12
  const points = list.map((p) => ({
    ...p,
    x: SPARK_PAD + ((Date.parse(p.date) - t0) / span) * (SPARK_W - SPARK_PAD * 2),
    y: (SPARK_H - SPARK_PAD) - ((Number(p.starCount) - min) / (top - min)) * (SPARK_H - SPARK_PAD * 2)
  }))
  const line = points.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' ')
  const base = SPARK_H - SPARK_PAD
  const area = `${line} L${points[points.length - 1].x.toFixed(1)} ${base} L${points[0].x.toFixed(1)} ${base} Z`
  return {
    points,
    line,
    area,
    // 线尾的短竖线当"当前值"标记：圆点在横向拉伸的坐标里会变成椭圆，竖线不会
    tip: `M${points[points.length - 1].x.toFixed(1)} ${(points[points.length - 1].y - 4).toFixed(1)} L${points[points.length - 1].x.toFixed(1)} ${(points[points.length - 1].y + 4).toFixed(1)}`,
    last: points[points.length - 1],
    from: list[0].date,
    to: list[list.length - 1].date,
    // 首尾差值和跨了几天：绝对值比百分比好读，读者要的是"这段时间涨了多少"
    delta: Number(list[list.length - 1].starCount) - Number(list[0].starCount),
    days: Math.round((t1 - t0) / 86400000)
  }
}

// 分成「入选」和「其余候选」两个分组：分组感靠卡片之间的分组标签撑起来，
// 也顺手把「哪些进了日报」这件事讲清楚了；空组不渲染
// 折线几何在这里一次算完挂到行上，模板里只取现成的 path，不在 v-for 里反复算
const groups = computed(() => {
  const withSpark = rows.value.map((r) => ({ ...r, spark: buildSpark(r.starTrend) }))
  const selected = withSpark.filter((r) => r.selected === 1)
  const rest = withSpark.filter((r) => r.selected !== 1)
  return [
    { key: 'selected', label: '入选', rows: selected },
    { key: 'rest', label: '其余候选', rows: rest }
  ].filter((g) => g.rows.length)
})

// 前三名给暖调强调色，其余保持中性；纯视觉分级，不影响排名
const rankClass = (rank) => {
  if (rank === 1) return 'rank--gold'
  if (rank === 2) return 'rank--silver'
  if (rank === 3) return 'rank--bronze'
  return ''
}

async function loadRanking() {
  loading.value = true
  try {
    rows.value = (await getRanking(date.value, 20)) || []
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

// 历史榜单独拉：失败不影响当日榜，两个请求互不阻塞
async function loadStats() {
  try {
    stats.value = (await getSelectStat(20)) || []
  } catch (e) {
    stats.value = []
  }
}

async function handleRun() {
  // 重跑会覆盖当天的入选名单，先确认再动
  const ok = await confirmAction(`重跑 ${date.value} 的评分？这一天的入选名单会被重新算一遍。`, {
    title: '重跑评分',
    confirmText: '重跑',
  })
  if (!ok) return
  running.value = true
  try {
    runResult.value = await runScore(date.value)
    ElMessage.success(`评分完成：入选 ${runResult.value.selectedCount} 个`)
    await Promise.all([loadRanking(), loadStats()])
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    running.value = false
  }
}

onMounted(() => {
  loadRanking()
  loadStats()
})
</script>

<style scoped>
.score-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* ---------- 工具条：玻璃 + 内部蓝粉弥散光斑（参考图的 hero 柔光） ---------- */
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 16px 18px;
  overflow: hidden;
}

.toolbar::before {
  content: '';
  position: absolute;
  inset: 0;
  pointer-events: none;
  background:
    radial-gradient(66% 190% at 4% -40%, rgba(45, 182, 214, 0.4), transparent 66%),
    radial-gradient(62% 186% at 104% 122%, rgba(238, 210, 208, 0.5), transparent 64%),
    radial-gradient(38% 120% at 96% 132%, rgba(212, 38, 111, 0.12), transparent 66%);
}

.toolbar > * {
  position: relative;
  z-index: 1;
}

.toolbar-left {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.toolbar-right {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

/* 玻璃信息胶囊 */
.pill {
  font-size: 13px;
  line-height: 18px;
  color: var(--ink-2);
  background: rgba(255, 252, 246, 0.68);
  -webkit-backdrop-filter: saturate(150%) blur(14px);
  backdrop-filter: saturate(150%) blur(14px);
  border: 1px solid rgba(255, 255, 255, 0.75);
  border-radius: var(--ios-r-pill);
  padding: 4px 12px;
  white-space: nowrap;
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.85);
}

/* 入选：浅粉小胶囊 + 玫红字，粉色面积大于玫红 */
.pill--hl {
  color: var(--magenta-deep);
  background: var(--yellow-tint);
  border-color: rgba(243, 184, 31, 0.55);
  font-weight: 600;
}

/* ---------- 分组标签：卡外小标题 + 蓝色数量胶囊 ---------- */
.group-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 2px 18px 8px;
}

.group-name {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  line-height: 20px;
  font-weight: 600;
  color: var(--ink);
  letter-spacing: -0.01em;
}

/* 分组名前的状态小圆点：入选=天蓝，其余候选=浅粉（粉色占比大于玫红） */
.group-name::before {
  content: '';
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #2db6d6;
  box-shadow: 0 0 0 3.5px rgba(45, 182, 214, 0.28);
}

.group-label ~ .group-label .group-name::before {
  background: var(--yellow);
  box-shadow: 0 0 0 3.5px var(--yellow-tint);
}

.group-count {
  font-size: 12px;
  font-weight: 600;
  line-height: 1;
  color: var(--magenta-deep);
  background: var(--yellow-tint);
  border: 1px solid rgba(243, 184, 31, 0.55);
  border-radius: var(--ios-r-pill);
  padding: 4px 9px;
  font-variant-numeric: tabular-nums;
}

/* 第二组（其余候选）数量胶囊回到浅天蓝，和粉色分组区分开 */
.group-label ~ .group-label .group-count {
  color: var(--cyan-deep);
  background: var(--cyan-tint);
  border-color: rgba(45, 182, 214, 0.5);
}

/* ---------- 分组列表 ---------- */
.list-card {
  padding: 5px 6px 7px;
  /* 底色（光斑 + 蓝粉渐变）已撤回到全局 --card-wash 那一条，这里只留这页更宽的内边距；
     别再写一份 background-image，否则又变成"榜单和别处不一样" */
}

.list-empty {
  padding: 36px 18px;
  text-align: center;
  font-size: 15px;
  line-height: 20px;
  color: var(--ink-2);
}

.ios-row {
  position: relative;
  display: flex;
  align-items: center;
  gap: 13px;
  padding: 12px 14px;
  min-height: 62px;
  border-radius: var(--ios-r-md);
  color: inherit;
  text-decoration: none;
  -webkit-tap-highlight-color: transparent;
  /* hover 时会“鼓起来”：位移、放大、白底、投影一起做，才有弹性膨胀感 */
  transition: transform 0.2s cubic-bezier(0.34, 1.4, 0.64, 1),
    background 0.16s ease, box-shadow 0.2s ease;
  transform-origin: center center;
  will-change: transform;
}

/* 分隔线整条贯穿，蓝灰低对比，避免冷灰的“表格感” */
.ios-row + .ios-row::before {
  content: '';
  position: absolute;
  top: 0;
  left: 14px;
  right: 14px;
  height: 1px;
  background: rgba(130, 102, 84, 0.16);
  transition: opacity 0.16s ease;
}

/* 悬浮放大：整行轻微膨胀 + 白玻璃底 + 柔和投影 + 层级抬高 */
.ios-row:hover {
  z-index: 3;
  transform: scale(1.024);
  background: rgba(255, 255, 255, 0.97);
  box-shadow: 0 14px 30px -12px rgba(122, 92, 70, 0.38),
    0 2px 6px rgba(122, 92, 70, 0.08);
}

.ios-row:hover::before,
.ios-row:hover + .ios-row::before {
  opacity: 0;
}

.ios-row:active {
  transform: scale(1.012);
  background: rgba(255, 255, 255, 0.95);
  box-shadow: 0 6px 16px -10px rgba(122, 92, 70, 0.26);
}

.rank {
  flex-shrink: 0;
  width: 28px;
  height: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--ios-r-pill);
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-2);
  background: rgba(130, 102, 84, 0.08);
  font-variant-numeric: tabular-nums;
}

.rank--gold {
  color: #8a5f05;
  background: rgba(243, 184, 31, 0.34);
}

.rank--silver {
  color: var(--cyan-deep);
  background: var(--cyan-tint);
}

.rank--bronze {
  color: var(--oat-deep);
  background: var(--oat-tint);
}

.row-main {
  flex: 1;
  min-width: 0;
}

.row-title {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
}

/* 主标题用暖墨色，可点击交给行尾 chevron 表达 */
.repo {
  font-size: 17px;
  line-height: 23px;
  font-weight: 500;
  color: var(--ink);
  letter-spacing: -0.01em;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.row-sub {
  margin-top: 1px;
  font-size: 13px;
  line-height: 18px;
  color: var(--ink-2);
}

.minus {
  color: var(--red);
}

/* 右侧数值区：总分大字 + 三格分项小字，右对齐等宽 */
.row-score {
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 2px;
}

.total {
  font-size: 20px;
  line-height: 24px;
  font-weight: 600;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.02em;
}

.score-sub {
  font-size: 12px;
  line-height: 16px;
  color: rgba(58, 47, 42, 0.56);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

/* chevron：暖灰行尾箭头 */
.chevron {
  flex-shrink: 0;
  width: 8px;
  height: 8px;
  margin-left: 2px;
  border-right: 1.6px solid rgba(58, 47, 42, 0.34);
  border-bottom: 1.6px solid rgba(58, 47, 42, 0.34);
  border-radius: 1px;
  transform: rotate(-45deg);
}

.list-foot {
  margin: -2px 18px 0;
  font-size: 12px;
  line-height: 17px;
  color: var(--ink-3);
}

/* ---------- 历史入选榜（V3） ---------- */
/* 第三组分组标记换成浅粉：前两组已经是灰/天蓝、黄，历史榜用粉色把"另一类信息"区分开，不用紫色。
   选择器要带 .score-page 前缀：全局 style.css 里「.group-label ~ .group-label .group-name」有三个类选择器，
   只写两个类的 scoped 规则会被它压住，颜色改不动 */
.score-page .group-label--stat.group-label .group-name::before {
  background: #f2a7c3;
  box-shadow: 0 0 0 3.5px rgba(242, 167, 195, 0.34);
}

.score-page .group-label--stat.group-label .group-count {
  color: var(--magenta-deep);
  background: rgba(212, 38, 111, 0.1);
  border-color: rgba(212, 38, 111, 0.32);
}

.stat-card {
  padding: 5px 6px 7px;
  background-image:
    radial-gradient(58% 84% at 10% -16%, rgba(212, 38, 111, 0.12), transparent 72%),
    radial-gradient(56% 80% at 92% 116%, rgba(45, 182, 214, 0.24), transparent 70%);
}

.stat-row {
  position: relative;
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 11px 14px;
  border-radius: var(--ios-r-md);
  color: inherit;
  text-decoration: none;
  transition: transform 0.2s cubic-bezier(0.34, 1.4, 0.64, 1),
    background 0.16s ease, box-shadow 0.2s ease;
}

.stat-row + .stat-row::before {
  content: '';
  position: absolute;
  top: 0;
  left: 14px;
  right: 14px;
  height: 1px;
  background: rgba(130, 102, 84, 0.16);
}

.stat-row:hover {
  z-index: 3;
  transform: scale(1.012);
  background: rgba(255, 255, 255, 0.97);
  box-shadow: 0 12px 26px -14px rgba(122, 92, 70, 0.34);
}

.stat-row:hover::before,
.stat-row:hover + .stat-row::before {
  opacity: 0;
}

/* 名次用极淡的灰，视觉重心留给"次数" */
.stat-rank {
  flex-shrink: 0;
  width: 20px;
  font-size: 12px;
  color: var(--ink-3);
  font-variant-numeric: tabular-nums;
  text-align: right;
}

/* 次数是本块的主角：大字 + 天蓝，单位"次"缩成小字 */
.stat-count {
  flex-shrink: 0;
  display: inline-flex;
  align-items: baseline;
  gap: 2px;
  min-width: 52px;
  padding: 4px 9px;
  border-radius: var(--ios-r-pill);
  background: var(--cyan-tint);
  color: var(--cyan-deep);
  font-size: 15px;
  font-weight: 600;
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
  justify-content: center;
}

.stat-count em {
  font-size: 11px;
  font-style: normal;
  font-weight: 500;
}

.stat-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.stat-sub {
  font-size: 12px;
  line-height: 16px;
  color: var(--ink-3);
  font-variant-numeric: tabular-nums;
}

.dot-sep {
  margin: 0 4px;
}

@media (max-width: 700px) {
  .toolbar {
    padding: 13px 14px;
  }

  .score-sub {
    display: none;
  }

  .ios-row {
    padding: 12px 10px;
    gap: 11px;
  }

  .ios-row + .ios-row::before {
    left: 10px;
    right: 10px;
  }

  /* 窄屏不做放大，避免触屏误触和横向溢出 */
  .ios-row:hover {
    transform: none;
    box-shadow: none;
  }

  .repo {
    font-size: 16px;
  }

  .total {
    font-size: 18px;
  }

  .group-label {
    padding: 2px 14px 8px;
  }

  .list-foot {
    margin: -2px 14px 0;
  }

  .stat-sub {
    display: none;
  }

  .stat-row:hover {
    transform: none;
    box-shadow: none;
  }
}
</style>
