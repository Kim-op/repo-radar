<template>
  <div class="app">
    <!-- 毛玻璃导航栏 + iOS 分段控件 -->
    <header class="ios-nav">
      <div class="nav-inner">
        <div class="brand" @click="$router.push('/')">
          <span class="brand-mark">RR</span>
          <span class="brand-name">RepoRadar</span>
        </div>
        <nav class="segmented">
          <button
            v-for="tab in tabs"
            :key="tab.path"
            :class="{ active: isActive(tab.path) }"
            @click="$router.push(tab.path)"
          >{{ tab.label }}</button>
        </nav>
      </div>
    </header>

    <!-- 榜单列多、首页是卡片墙，都放宽主容器；详情页/后台保持 780 -->
    <main class="ios-main" :class="{ 'is-wide': route.path === '/score', 'is-hero': route.path === '/' }">
      <router-view />
    </main>
  </div>
</template>

<script setup>
import { useRoute } from 'vue-router'

const route = useRoute()

const tabs = [
  { path: '/', label: '今日观察' },
  { path: '/score', label: '评分榜单' },
  { path: '/admin', label: '审核后台' }
]

// 详情页归属「今日观察」这一栏，避免导航没有任何选中项
const isActive = (path) =>
  path === '/' ? route.path === '/' || route.path.startsWith('/repo/') : route.path === path
</script>
