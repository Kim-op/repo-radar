<template>
  <div class="score-page">
    <header class="page-title">
      <h1>审核后台</h1>
    </header>

    <!-- 刊期列表：一行一期，右边直接给发布/下架按钮 -->
    <div class="group-label">
      <span class="group-name">刊期</span>
      <span class="group-count">{{ issues.length }} 期</span>
    </div>

    <section v-if="issues.length" class="card list-card">
      <div
        v-for="it in issues"
        :key="it.id"
        class="ios-row admin-row"
        :class="{ 'admin-row--on': it.id === selectedId }"
        @click="select(it.id)"
      >
        <div class="admin-date">
          <span class="admin-date-main">{{ it.issueDate.slice(5) }}</span>
          <span class="admin-date-year">{{ it.issueDate.slice(0, 4) }}</span>
        </div>

        <div class="row-main">
          <div class="row-title">
            <span class="repo">{{ it.title }}</span>
          </div>
          <div class="row-tags">
            <span class="tag" :class="it.publishStatus === 'PUBLISHED' ? 'tag--cases' : 'tag--none'">
              {{ it.publishStatus === 'PUBLISHED' ? '已发布' : '草稿' }}
            </span>
            <span class="tag">{{ it.itemCount }} 个项目</span>
            <span class="tag">通过 {{ it.approvedCount }}</span>
            <span v-if="it.pendingCount" class="tag tag--time">待审 {{ it.pendingCount }}</span>
            <span v-if="it.rejectedCount" class="tag tag--none">驳回 {{ it.rejectedCount }}</span>
          </div>
        </div>

        <!-- 按钮在行内，必须 @click.stop，否则点发布会顺带选中这一行 -->
        <div class="admin-acts" @click.stop>
          <button v-if="it.publishStatus !== 'PUBLISHED'" class="act act--primary" :disabled="busy" @click="doPublish(it.id)">
            发布
          </button>
          <button v-else class="act act--danger" :disabled="busy" @click="doUnpublish(it.id)">下架</button>
        </div>
      </div>
    </section>

    <section v-else class="card list-card">
      <div class="list-empty">还没有任何刊期，先去跑 M4 生成</div>
    </section>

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
import { onMounted, ref } from 'vue'
import {
  getIssues,
  getIssueDetail,
  publishIssue,
  unpublishIssue,
  reviewArticle,
  regenerateItem,
} from '../api/admin'
import { getFeedbackSummary } from '../api/feedback'

const issues = ref([])
const selectedId = ref(null)
const detail = ref(null)
const editingId = ref(null)
const rejectReason = ref('')
const feedback = ref({ total: 0, byType: {}, labels: {}, notInterested: [] })
const busy = ref(false)

const STATUS_LABEL = { APPROVED: '已通过', PENDING: '待审', REJECTED: '已驳回', MISSING: '缺卡' }
const statusLabel = (s) => STATUS_LABEL[s] || s
// 通过用青色（默认 .tag）、待审用燕麦色、驳回/缺卡用灰——三档一眼分得开
const statusClass = (s) => (s === 'APPROVED' ? '' : s === 'PENDING' ? 'tag--time' : 'tag--none')

const loadIssues = async () => {
  issues.value = await getIssues(10)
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
  busy.value = true
  try {
    await regenerateItem(it.itemId)
    await refresh()
  } finally {
    busy.value = false
  }
}

onMounted(async () => {
  await loadIssues()
  if (issues.value.length) await select(issues.value[0].id)
})
</script>
