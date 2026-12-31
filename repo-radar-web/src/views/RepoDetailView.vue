<template>
  <div class="score-page detail-page">
    <router-link class="back-link" :to="{ name: 'feed' }">← 返回今日观察</router-link>

    <!-- 仓库头部：GitHub 原文信息 + 当期评分，让人先确认“这是什么项目、值多少分” -->
    <header class="page-title detail-title">
      <h1>
        {{ repo.repoFullName || '加载中…' }}
        <a v-if="repo.repoHtmlUrl" class="gh-link" :href="repo.repoHtmlUrl" target="_blank" rel="noreferrer">GitHub ↗</a>
      </h1>
      <p>
        <template v-if="repo.language">{{ repo.language }}</template>
        <span class="dot">·</span>★ {{ repo.starCount }}<span class="dot">·</span>Fork {{ repo.forkCount }}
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

    <p class="list-foot">
      证据等级按 M5 口径：证据充分 = 有堆栈 + 复现步骤（+ 已合并修复）；未确认 = 只有一句描述。
    </p>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getRepoDetail } from '../api/feed'

const route = useRoute()

const repo = ref({})
const article = computed(() => repo.value.article || null)
const cases = computed(() => repo.value.cases || [])

const num = (v) => (v == null ? '-' : Number(v).toFixed(2))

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
})
</script>
