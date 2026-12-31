<script setup>
import { computed, ref, watch } from 'vue'
import { avatarFallback, avatarUrl, ownerOf } from '../utils/avatar'

/**
 * 项目头像（仓库 owner 的 GitHub 头像）。
 * 两段兜底：① 直连 GitHub CDN；② 图裂了就换成首字母色牌，页面永远不会出现裂图。
 * 尺寸由父级用 size 控制，圆角跟着尺寸走，所以卡片墙、详情页、书架、榜单可以用同一个组件。
 */
const props = defineProps({
  fullName: { type: String, default: '' },
  size: { type: Number, default: 32 },
})

const failed = ref(false)

// 换仓库（比如列表翻页复用了组件实例）要重新给它一次机会，否则会一直显示兜底色牌
watch(
  () => props.fullName,
  () => {
    failed.value = false
  },
)

const src = computed(() => avatarUrl(props.fullName, props.size))
const initial = computed(() => (ownerOf(props.fullName) || '?').slice(0, 1).toUpperCase())
const alt = computed(() => `${ownerOf(props.fullName) || '未知作者'} 的 GitHub 头像`)
const boxStyle = computed(() => ({ '--s': `${props.size}px` }))
const gradient = computed(() => {
  const [light, deep] = avatarFallback(props.fullName)
  return `linear-gradient(135deg, ${light}, ${deep})`
})
</script>

<template>
  <span class="repo-avatar" :style="boxStyle">
    <img
      v-if="src && !failed"
      :src="src"
      :alt="alt"
      loading="lazy"
      decoding="async"
      referrerpolicy="no-referrer"
      @error="failed = true"
    />
    <span v-else class="repo-avatar-initial" :style="{ backgroundImage: gradient }" aria-hidden="true">
      {{ initial }}
    </span>
  </span>
</template>

<style scoped>
.repo-avatar {
  display: inline-flex;
  flex: none;
  width: var(--s, 32px);
  height: var(--s, 32px);
  border-radius: calc(var(--s, 32px) * 0.3);
  overflow: hidden;
  background: rgba(255, 255, 255, 0.72);
  box-shadow:
    0 0 0 1px rgba(23, 43, 58, 0.08),
    0 2px 6px rgba(23, 43, 58, 0.1);
}
.repo-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.repo-avatar-initial {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-weight: 700;
  font-size: calc(var(--s, 32px) * 0.46);
  letter-spacing: 0.02em;
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.18);
}
</style>
