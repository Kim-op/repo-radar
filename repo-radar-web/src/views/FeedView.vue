<template>
  <div class="placeholder">
    <h2>今日观察</h2>
    <p>推文流在这里展示（M6 模块）。</p>
    <p>后端状态：{{ health ? JSON.stringify(health) : '加载中...' }}</p>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { getHealth } from '../api/health'

const health = ref(null)

onMounted(async () => {
  try {
    health.value = await getHealth()
  } catch (e) {
    health.value = { error: e.message }
  }
})
</script>
