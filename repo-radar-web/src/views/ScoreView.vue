<template>
  <div class="score-page">
    <!-- 页面大标题 + 副标题 -->
    <header class="page-title">
      <h1>评分榜单</h1>
      <p>
        总分 = 热度×{{ weights.heat }} + 健康×{{ weights.health }} + 学习×{{ weights.learning }} − 风险扣分
        <span class="dot">·</span>{{ date }}
      </p>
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
          class="ios-row"
          :href="'https://github.com/' + row.fullName"
          target="_blank"
          rel="noreferrer"
        >
          <span class="rank" :class="rankClass(row.rank)">{{ row.rank }}</span>

          <div class="row-main">
            <div class="row-title">
              <span class="repo">{{ row.fullName }}</span>
            </div>
            <div class="row-sub">
              {{ row.language || '未知语言' }} · ★ {{ row.starCount }}
              <span v-if="Number(row.riskPenalty) > 0" class="minus">
                · 风险 −{{ num(row.riskPenalty) }}
              </span>
            </div>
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

    <p class="list-foot">
      右侧三格依次是 热度 / 健康 / 学习；名次按 总分降序 → star 降序 → repo_id 升序 全序排列。点任意一行打开 GitHub。
    </p>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { runScore, getRanking } from '../api/score'

// 默认看今天
const date = ref(new Date().toISOString().slice(0, 10))
const rows = ref([])
const runResult = ref(null)
const loading = ref(false)
const running = ref(false)
// 权重：跑过一次评分后由后端返回真实值，没跑过先用默认展示
const weights = ref({ heat: 0.4, health: 0.25, learning: 0.35 })

// 分数统一保留两位，null 安全
const num = (v) => (v == null ? '-' : Number(v).toFixed(2))

// 分成「入选」和「其余候选」两个分组：分组感靠卡片之间的分组标签撑起来，
// 也顺手把「哪些进了日报」这件事讲清楚了；空组不渲染
const groups = computed(() => {
  const selected = rows.value.filter((r) => r.selected === 1)
  const rest = rows.value.filter((r) => r.selected !== 1)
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

async function handleRun() {
  running.value = true
  try {
    runResult.value = await runScore(date.value)
    weights.value = runResult.value.weights
    ElMessage.success(`评分完成：入选 ${runResult.value.selectedCount} 个`)
    await loadRanking()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    running.value = false
  }
}

onMounted(loadRanking)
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
  /* 卡片内部光斑直接写进背景层：不用伪元素，行放大时才不会被裁切 */
  background-image:
    radial-gradient(58% 80% at 12% -14%, rgba(45, 182, 214, 0.3), transparent 72%),
    radial-gradient(62% 84% at -6% 116%, rgba(212, 38, 111, 0.11), transparent 72%),
    radial-gradient(36% 60% at 48% 126%, rgba(243, 184, 31, 0.16), transparent 74%),
    linear-gradient(
      135deg,
      rgba(45, 182, 214, 0.2) 0%,
      rgba(255, 255, 255, 0) 34%,
      rgba(212, 38, 111, 0.18) 100%
    );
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
}
</style>
