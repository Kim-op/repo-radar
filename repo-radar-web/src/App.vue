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

    <!-- 榜单列多、首页是卡片墙，都放宽主容器；
         书架（两列大卡）、审核后台（行式台账）、详情页（观察卡 + 星标趋势 + 案例）
         统一跟首页一档 1120——详情页原来单独留在 780，
         换个页面横向就收窄一截，标题、趋势图、案例卡全跟着缩，跟别的页不在一条竖线上 -->
    <main
      class="ios-main"
      :class="{
        'is-wide': route.path === '/score',
        'is-hero': route.path === '/',
        'is-dash': route.path === '/shelf' || route.path === '/admin',
        'is-detail': route.path.startsWith('/repo'),
      }"
    >
      <router-view />
    </main>

    <!-- 站内确认弹窗：全站只挂这一个实例，任何页面 await confirmAction(...) 都弹它 -->
    <ConfirmDialog />
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getShelf } from './api/shelf'
import ConfirmDialog from './components/ConfirmDialog.vue'

const route = useRoute()

// 书架是后加的功能：后端开关关掉时入口也要一起消失，否则点进去只有一个"已关闭"提示，
// 回退就不干净了。请求失败时按"开着"处理——网络抖一下不该把功能藏起来。
const shelfEnabled = ref(true)

const allTabs = [
  { path: '/', label: '今日观察' },
  { path: '/score', label: '评分榜单' },
  { path: '/shelf', label: '我的书架', needsShelf: true },
  { path: '/admin', label: '审核后台' }
]
const tabs = computed(() => allTabs.filter((t) => !t.needsShelf || shelfEnabled.value))

// 详情页归属「今日观察」这一栏，避免导航没有任何选中项
const isActive = (path) =>
  path === '/' ? route.path === '/' || route.path.startsWith('/repo/') : route.path === path

onMounted(async () => {
  try {
    const data = await getShelf()
    shelfEnabled.value = data.enabled !== false
  } catch (e) {
    shelfEnabled.value = true
  }
})
</script>
