<template>
  <div class="score-page">
    <!-- 页面大标题：和评分榜单同一套标题语言，读者一眼知道这是“日报” -->
    <header class="page-title">
      <h1>今日观察</h1>
      <p>
        每天挑一批值得读的开源项目，每个都挂着真实的排障证据
        <span class="dot">·</span>{{ issue.date || '暂无刊期' }}
      </p>
    </header>

    <!-- 日期切换：只列已发布的刊期，草稿不会出现在这里 -->
    <section class="card toolbar feed-toolbar">
      <div class="toolbar-left date-pills">
        <button
          v-for="d in dates"
          :key="d"
          class="date-pill"
          :class="{ 'date-pill--on': d === issue.date }"
          @click="pick(d)"
        >
          {{ d.slice(5) }}
        </button>
        <span v-if="!dates.length" class="pills-empty">还没有发布过任何一期</span>
      </div>
      <div class="toolbar-right" v-if="issue.itemCount">
        <span class="pill">共 {{ issue.itemCount }} 个项目</span>
        <span class="pill pill--hl">{{ issue.publishStatus === 'PUBLISHED' ? '已发布' : issue.publishStatus }}</span>
      </div>
    </section>

    <template v-if="items.length">
      <div class="group-label">
        <span class="group-name">本期入选</span>
        <span class="group-count">{{ items.length }} 个</span>
      </div>

      <!-- 行样式沿用评分榜单的 ios-row（hover 放大 + 白底浮起），点行进项目详情而不是跳 GitHub -->
      <section class="card list-card">
        <router-link
          v-for="it in items"
          :key="it.articleId"
          class="ios-row feed-row"
          :to="{ name: 'repo-detail', params: { id: it.repoId }, query: { date: issue.date } }"
        >
          <span class="rank">{{ it.itemOrder }}</span>

          <div class="row-main">
            <div class="row-title">
              <span class="repo">{{ it.repoFullName }}</span>
            </div>
            <div class="row-sub">{{ it.oneLineIntro }}</div>
            <div class="row-tags">
              <span class="tag">{{ it.learningLevelLabel || it.learningLevel }}</span>
              <span class="tag">{{ it.suitableLevelLabel || it.suitableLevel }}</span>
              <span v-if="it.estimatedTime" class="tag tag--time">{{ it.estimatedTime }}</span>
              <!-- 0 案例也要占一个标签位：直接隐藏会让人以为这一行少了个维度 -->
              <span v-if="it.caseCount" class="tag tag--cases">
                {{ it.caseCount }} 个排障案例<template v-if="it.strongCaseCount"> · {{ it.strongCaseCount }} 个证据充分</template>
              </span>
              <span v-else class="tag tag--none">暂无排障案例</span>
            </div>
          </div>

          <div class="row-score">
            <span class="total">{{ num(it.totalScore) }}</span>
            <span class="score-sub">★ {{ it.starCount }}</span>
          </div>

          <span class="chevron" aria-hidden="true"></span>
        </router-link>
      </section>
    </template>

    <section v-else class="card list-card">
      <div class="list-empty">{{ issue.emptyReason || '加载中…' }}</div>
    </section>

    <p class="list-foot">
      左侧序号就是当期展示顺序；每个项目的“问题—根因—修复”都能点进详情看证据原文。
    </p>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getDaily, getDates } from '../api/feed'

const route = useRoute()
const router = useRouter()

const dates = ref([])
const issue = ref({ date: '', items: [], itemCount: 0, emptyReason: '' })
const items = ref([])

const num = (v) => (v == null ? '-' : Number(v).toFixed(2))

// 拉某一期：日期为空时后端自动给最新一期
const load = async (date) => {
  const data = await getDaily(date || undefined)
  issue.value = data
  items.value = data.items || []
  // 把当前期写回地址栏，刷新/分享都能停在同一天
  if (data.date) router.replace({ query: { date: data.date } })
}

const pick = (d) => load(d)

onMounted(async () => {
  // 先拿日期列表，再用地址栏里的 date（如果有）或最新一期
  dates.value = await getDates()
  await load(route.query.date)
})
</script>
