<template>
  <div class="score-page">
    <header class="page-title">
      <h1>审核后台</h1>
    </header>

    <!-- 一键出刊：把 M1→M8 串起来跑一遍。放最上面是因为它是"整期从无到有"的入口，
         下面的刊期列表是"已经跑出来的东西"，顺序上先有动作后有结果。
         标题旁边只放最近一次运行的状态，不再写"采集→清洗→…"和"还没跑过"这类解释句。 -->
    <section class="card pipe-card">
      <div class="pipe-head">
        <div class="pipe-lead">
          <div class="pipe-title">一键出刊</div>
          <div v-if="pipeRun" class="pipe-meta">
            <!-- 运行中 status 还是 null，这时候不渲染空胶囊，否则会留一个 18px 的空壳 -->
            <span
              v-if="pipeRun.status"
              class="tag"
              :class="pipeRun.status === 'SUCCESS' ? '' : pipeRun.status === 'FAILED' ? 'tag--none' : 'tag--time'"
            >{{ PIPE_LABEL[pipeRun.status] || pipeRun.status }}</span>
            <span class="pipe-time">{{ pipeRun.startTime }} → {{ pipeRun.endTime || '…' }}</span>
            <span class="pipe-cost">{{ (pipeRun.costMs / 1000).toFixed(1) }}s</span>
          </div>
        </div>
        <button class="act act--primary pipe-btn" :disabled="pipeBusy" @click="doRunPipeline">
          {{ pipeBusy ? '运行中…' : '跑今天的整链' }}
        </button>
      </div>

      <p v-if="pipeError" class="pipe-err">{{ pipeError }}</p>

      <template v-if="pipeRun">
        <p v-if="pipeRun.message" class="pipe-hint">{{ pipeRun.message }}</p>

        <ol class="pipe-steps">
          <li
            v-for="(s, i) in pipeRun.steps"
            :key="s.stage"
            class="pipe-step"
            :class="'is-' + (s.status || '').toLowerCase()"
            :data-stage="s.stage"
          >
            <span class="pipe-stage">{{ seq(i) }}</span>
            <span class="pipe-name">{{ s.name }}</span>
            <span class="pipe-detail">{{ s.detail || (s.status === 'RUNNING' ? '执行中…' : '') }}</span>
            <span class="pipe-step-cost">{{ s.costMs ? (s.costMs / 1000).toFixed(1) + 's' : '' }}</span>
          </li>
        </ol>
      </template>

      <!-- 没跑过的时候用六个阶段当这张卡的内容：比留一句"还没跑过整链"既饱满又不多话 -->
      <div v-else class="pipe-map">
        <span v-for="(s, i) in PIPE_STAGES" :key="s.code" class="pipe-chip" :data-stage="s.code">
          <span class="pipe-chip-code">{{ seq(i) }}</span>
          <span class="pipe-chip-name">{{ s.name }}</span>
        </span>
      </div>
    </section>

    <!-- 刊期：扁卡横排。一天一期，攒上一个月就是 30 期，
         所以默认只铺最近 8 期（两行），其余收在「展开全部」后面，展开后网格限高滚动 -->
    <div class="group-label">
      <span class="group-name">刊期</span>
      <span class="group-count">
        共 {{ issues.length }} 期<span v-if="!issuesExpanded && issues.length > ISSUE_PAGE"> · 最近 {{ ISSUE_PAGE }} 期</span>
      </span>
    </div>

    <section v-if="issues.length" class="issue-grid" :class="{ 'is-scroll': issuesExpanded }">
      <div
        v-for="it in visibleIssues"
        :key="it.id"
        class="issue-card"
        :class="{ 'is-on': it.id === selectedId }"
        @click="select(it.id)"
      >
        <div class="issue-top">
          <span class="issue-date">{{ it.issueDate.slice(5) }}</span>
          <span class="issue-year">{{ it.issueDate.slice(0, 4) }}</span>
          <span class="issue-state" :class="it.publishStatus === 'PUBLISHED' ? 'is-on' : 'is-draft'">
            {{ it.publishStatus === 'PUBLISHED' ? '已发布' : '草稿' }}
          </span>

          <!-- 按钮挪进第一行右侧，卡片才能压成三行；必须 @click.stop，否则点发布会顺带选中这一期 -->
          <div class="issue-acts" @click.stop>
            <button v-if="it.publishStatus !== 'PUBLISHED'" class="act act--primary" :disabled="busy" @click="doPublish(it.id)">
              发布
            </button>
            <button v-else class="act act--danger" :disabled="busy" @click="doUnpublish(it.id)">下架</button>
          </div>
        </div>

        <div class="issue-title">{{ it.title }}</div>

        <div class="issue-stat">
          <span>{{ it.itemCount }} 个项目</span>
          <span class="issue-stat-ok">通过 {{ it.approvedCount }}</span>
          <span v-if="it.pendingCount" class="issue-stat-wait">待审 {{ it.pendingCount }}</span>
          <span v-if="it.rejectedCount" class="issue-stat-no">驳回 {{ it.rejectedCount }}</span>
        </div>
      </div>
    </section>

    <section v-else class="card list-card">
      <div class="list-empty">还没有任何刊期，先去跑 M4 生成</div>
    </section>

    <!-- 期数一多，这里是"总闸"：不展开就永远是两行高，页面不会越用越往下长。
         必须放在 v-if / v-else 这对兄弟节点之后——夹在中间会把 v-else 的配对打断 -->
    <button
      v-if="issues.length > ISSUE_PAGE"
      class="issue-more"
      @click="issuesExpanded = !issuesExpanded"
    >
      {{ issuesExpanded ? '收起' : `展开全部 ${issues.length} 期` }}
    </button>

    <!-- 刊期明细 -->
    <template v-if="detail">
      <div class="group-label">
        <span class="group-name">项目行 · {{ detail.issueDate }}</span>
        <span class="group-count">
          通过 {{ detail.approvedCount }} / 待审 {{ detail.pendingCount }} / 驳回 {{ detail.rejectedCount }}
        </span>
      </div>

      <p v-if="detail.blockReason" class="admin-hint">{{ detail.blockReason }}</p>

      <section class="card list-card">
        <div v-for="it in detail.items" :key="it.itemId" class="ios-row admin-item">
          <span class="rank">{{ it.itemOrder }}</span>

          <div class="row-main">
            <div class="row-title">
              <!-- 头像和读者端保持一致：审核时一排看下去，靠头像就能认出是哪个项目 -->
              <RepoAvatar :full-name="it.repoFullName" :size="30" />
              <!-- 预览走 M6 的详情页：审核时想读全文，不用切回读者首页 -->
              <router-link
                class="repo repo-link"
                :to="{ name: 'repo-detail', params: { id: it.repoId }, query: { date: detail.issueDate } }"
              >{{ it.repoFullName }}</router-link>
            </div>
            <div class="row-sub">{{ it.articleTitle || '这一项没有卡片（生成失败，重生成一次）' }}</div>
            <div class="row-tags">
              <span class="tag" :class="statusClass(it.reviewStatus)">{{ statusLabel(it.reviewStatus) }}</span>
              <span v-if="it.rejectReason" class="tag tag--none">原因：{{ it.rejectReason }}</span>
            </div>

            <!-- 驳回原因内联输入：弹窗太重，这一行就够 -->
            <div v-if="editingId === it.itemId" class="reject-box">
              <input
                v-model="rejectReason"
                class="reject-input"
                placeholder="写清为什么不行（重新生成时模型会看）"
                @keyup.enter="doReject(it)"
              />
              <button class="act act--danger" :disabled="!rejectReason.trim()" @click="doReject(it)">确认驳回</button>
              <button class="act act--ghost" @click="cancelReject">取消</button>
            </div>
          </div>

          <div class="admin-acts">
            <button
              v-if="it.articleId && it.reviewStatus !== 'APPROVED'"
              class="act act--primary"
              :disabled="busy"
              @click="doPass(it)"
            >通过</button>
            <button
              v-if="it.articleId && it.reviewStatus !== 'REJECTED'"
              class="act act--ghost"
              :disabled="busy"
              @click="startReject(it)"
            >驳回</button>
            <button class="act act--ghost" :disabled="busy" @click="doRegenerate(it)">重生成</button>
          </div>
        </div>
      </section>
    </template>

    <!-- 反馈概览（M7 的数据，后台只看不动） -->
    <div class="group-label">
      <span class="group-name">今日反馈</span>
      <span class="group-count">{{ feedback.total || 0 }} 条</span>
    </div>

    <section class="card admin-fb">
      <div class="fb-row">
        <span v-for="(label, key) in feedback.labels || {}" :key="key" class="pill">
          {{ label }} {{ (feedback.byType || {})[key] || 0 }}
        </span>
      </div>
      <div v-if="feedback.notInterested && feedback.notInterested.length" class="fb-list">
        <span class="fb-k">不感兴趣</span>
        <span v-for="r in feedback.notInterested" :key="r.repoId" class="tag tag--none">
          {{ r.repoFullName }}<template v-if="r.cnt"> ×{{ r.cnt }}</template>
        </span>
      </div>
      <p v-else class="admin-hint">今天还没有人标记“不感兴趣”</p>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import {
  getIssues,
  getIssueDetail,
  publishIssue,
  unpublishIssue,
  reviewArticle,
  regenerateItem,
} from '../api/admin'
import { getFeedbackSummary } from '../api/feedback'
import { runPipeline, getPipelineStatus } from '../api/pipeline'
import RepoAvatar from '../components/RepoAvatar.vue'
import { confirmAction } from '../utils/confirmDialog'

const issues = ref([])
const selectedId = ref(null)
const detail = ref(null)
const editingId = ref(null)
const rejectReason = ref('')
const feedback = ref({ total: 0, byType: {}, labels: {}, notInterested: [] })
const busy = ref(false)

// 刊期是"一天一期"，攒一个月就 30 张卡。默认只铺 8 期（4 列 × 2 行），
// 装得下一天到两周的量；再多就收进「展开全部」，展开后网格限高滚动，页面不会越用越长
const ISSUE_PAGE = 8
const issuesExpanded = ref(false)
const visibleIssues = computed(() =>
  issuesExpanded.value ? issues.value : issues.value.slice(0, ISSUE_PAGE),
)

// 一键出刊的状态：pipeRun 是后端最近一次整链快照，pipeBusy 只管"按钮是否可点"
const pipeRun = ref(null)
const pipeBusy = ref(false)
const pipeError = ref('')
const PIPE_LABEL = {
  SUCCESS: '六步全成',
  PARTIAL: '跑完但有跳过',
  FAILED: '中途失败',
  BUSY: '上一次还在跑',
}

// 整链的六个阶段：没跑过的时候拿它当"卡里的内容"，跑过了就用后端回来的 steps。
// code 用后端 StepDef 的模块编号（M1/M2/M3/M5/M4/M8）做 key 与 data-stage 便于排查，页面上只给读者看 01~06 的顺序号：
// 模块编号本身是不连续的（M5 先于 M4、M6 是读者端推文流、M7 是反馈），直接摊在界面上会让人误以为是漏号。
const PIPE_STAGES = [
  { code: 'M1', name: '采集' },
  { code: 'M2', name: '清洗去重' },
  { code: 'M3', name: '评分筛选' },
  { code: 'M5', name: '排障证据' },
  { code: 'M4', name: '写项目卡' },
  { code: 'M8', name: '发布刊期' },
]

// 顺序号：01 / 02 … 06，跟着跑的顺序走，不跟模块编号走
const seq = (i) => String(i + 1).padStart(2, '0')

const STATUS_LABEL = { APPROVED: '已通过', PENDING: '待审', REJECTED: '已驳回', MISSING: '缺卡' }
const statusLabel = (s) => STATUS_LABEL[s] || s
// 通过用青色（默认 .tag）、待审用燕麦色、驳回/缺卡用灰——三档一眼分得开
const statusClass = (s) => (s === 'APPROVED' ? '' : s === 'PENDING' ? 'tag--time' : 'tag--none')

const loadIssues = async () => {
  // 后端默认只给 10 期，那个默认值是给"最近几期"用的；后台要能翻到全部，所以显式要 50（后端上限）
  issues.value = await getIssues(50)
}
const loadDetail = async (id) => {
  detail.value = await getIssueDetail(id)
}
const loadFeedback = async () => {
  feedback.value = await getFeedbackSummary(detail.value ? detail.value.issueDate : undefined)
}

const select = async (id) => {
  selectedId.value = id
  cancelReject()
  await loadDetail(id)
  await loadFeedback()
}

// 发布/下架/审核之后都走这里：列表、明细、反馈一起刷新，不靠本地拼状态
const refresh = async () => {
  await loadIssues()
  if (selectedId.value) {
    await loadDetail(selectedId.value)
    await loadFeedback()
  }
}

const doPublish = async (id) => {
  if (busy.value) return
  busy.value = true
  try {
    selectedId.value = id
    detail.value = await publishIssue(id)
    await refresh()
  } finally {
    busy.value = false
  }
}

const doUnpublish = async (id) => {
  if (busy.value) return
  const issue = issues.value.find((i) => i.id === id)
  const ok = await confirmAction(
    `下架后读者就打不开 ${issue?.issueDate || '这一期'} 了，卡片内容保留。确定下架？`,
    { title: '下架刊期', confirmText: '下架', danger: true },
  )
  if (!ok) return
  busy.value = true
  try {
    selectedId.value = id
    detail.value = await unpublishIssue(id)
    await refresh()
  } finally {
    busy.value = false
  }
}

const doPass = async (it) => {
  if (busy.value) return
  busy.value = true
  try {
    await reviewArticle(it.articleId, 'PASS', null)
    await refresh()
  } finally {
    busy.value = false
  }
}

const startReject = (it) => {
  editingId.value = it.itemId
  rejectReason.value = ''
}

const cancelReject = () => {
  editingId.value = null
  rejectReason.value = ''
}

const doReject = async (it) => {
  if (busy.value || !rejectReason.value.trim()) return
  busy.value = true
  try {
    await reviewArticle(it.articleId, 'REJECT', rejectReason.value)
    cancelReject()
    await refresh()
  } finally {
    busy.value = false
  }
}

const doRegenerate = async (it) => {
  if (busy.value) return
  // 重生成走一次 LLM、覆盖现有标题与观察卡，确认一下再跑
  const ok = await confirmAction(`重新生成「${it.repoFullName}」的项目卡？现有标题与观察卡会被覆盖。`, {
    title: '重生成项目卡',
    confirmText: '重生成',
  })
  if (!ok) return
  busy.value = true
  try {
    await regenerateItem(it.itemId)
    await refresh()
  } finally {
    busy.value = false
  }
}

// ===== 一键出刊 =====
const loadPipeStatus = async () => {
  // 状态接口只是"看一下"，挂掉不能影响审核后台本身可用
  try {
    pipeRun.value = await getPipelineStatus()
  } catch {
    /* 忽略 */
  }
}

const doRunPipeline = async () => {
  if (pipeBusy.value) return
  pipeBusy.value = true
  pipeError.value = ''
  // 整链要跑几分钟，靠轮询看进度：后端边跑边更新快照，这里显示的是真进度而不是假进度条
  const timer = setInterval(loadPipeStatus, 2500)
  try {
    const run = await runPipeline()
    if (run) pipeRun.value = run
    if (run && (run.status === 'FAILED' || run.status === 'BUSY')) {
      pipeError.value = run.message || '整链没有跑成功'
    }
    // 成功或部分成功都要刷新下面的刊期列表：出刊这件事已经改变了列表里的发布状态
    if (run && (run.status === 'SUCCESS' || run.status === 'PARTIAL')) {
      await refresh()
    }
  } catch (e) {
    pipeError.value = e.message || '整链请求失败（看后端日志 run8089.log）'
  } finally {
    clearInterval(timer)
    await loadPipeStatus()
    pipeBusy.value = false
  }
}

onMounted(async () => {
  // 三步各自兜住异常：整链状态、刊期列表、明细任何一个接口偶发失败，
  // 都不该把后面的渲染一起带走（之前出现过"状态卡有了、刊期却是 0 期"的白屏式残缺）
  await loadPipeStatus()
  try {
    await loadIssues()
  } catch (e) {
    console.warn('刊期列表加载失败', e)
  }
  if (issues.value.length) {
    try {
      await select(issues.value[0].id)
    } catch (e) {
      console.warn('刊期明细加载失败', e)
    }
  }
})
</script>
