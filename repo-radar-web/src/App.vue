<template>
  <el-container class="layout">
    <el-header class="header">
      <div class="brand" @click="$router.push('/')">
        <span class="brand-mark">RR</span>
        <span class="brand-name">RepoRadar</span>
      </div>
      <el-menu mode="horizontal" :default-active="activeMenu" router :ellipsis="false" class="menu">
        <el-menu-item index="/">今日观察</el-menu-item>
        <el-menu-item index="/score">评分榜单</el-menu-item>
        <el-menu-item index="/admin">审核后台</el-menu-item>
      </el-menu>
    </el-header>
    <!-- 榜单列多，评分页放宽主容器，其他页保持 760 -->
    <el-main class="main" :class="{ 'main-wide': route.path === '/score' }">
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()
const activeMenu = computed(() => (route.path.startsWith('/repo/') ? '/' : route.path))
</script>
