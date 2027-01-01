<template>
  <div class="shelf">
    <!-- 书架是"我自己的东西"，所以不写介绍文案，直接给总量和分栏。
         页头跟审核后台/榜单同一套 .page-title（34px + 玫红竖条），四个页面看起来才是一家人 -->
    <header class="page-title shelf-head">
      <h1>我的书架</h1>
      <span class="shelf-total" v-if="enabled">{{ total }} 个项目<span v-if="markCount > total" class="shelf-marks"> · {{ markCount }} 条标记</span></span>
    </header>

    <!-- 功能关闭：不报错，只说清楚怎么打开 -->
    <div v-if="!enabled && loaded" class="shelf-off">
      书架功能已在配置里关闭（<code>radar.shelf.enabled=false</code>），你的标记数据没有丢，改回 true 重启即可恢复。
    </div>

    <template v-else-if="enabled">
      <!-- 分栏做成分段筛选：四个标记的用途不同，混在一个长列表里没法用 -->
      <div class="shelf-tabs">
        <button
          v-for="g in tabs"
          :key="g.type"
          class="shelf-tab"
          :class="{ active: activeType === g.type }"
          @click="activeType = g.type"
        >
          {{ g.label }}<span class="shelf-tab-num">{{ g.count }}</span>
        </button>
      </div>

      <div v-if="loading" class="shelf-empty">加载中…</div>
      <div v-else-if="!visible.length" class="shelf-empty">
        {{ activeType === 'ALL' ? '书架还是空的：在详情页点「收藏」或「稍后读」，就会出现在这里。' : '这一栏还没有项目。' }}
      </div>

      <!-- 两列大卡：书架不是"清单"，是"我收着的东西"，卡片能放下头像 + 名字 + 整段简介，
           一屏看四五本就够了；780 窄条一行一本会更像待办列表 -->
      <ul v-else class="shelf-list">
        <li
          v-for="item in visible"
          :key="item.repoId"
          class="shelf-row"
          :class="{ 'is-pinned': item.pinned }"
        >
          <!-- 主体区点击进详情；按钮单独 stop，避免点置顶时跳走 -->
          <div class="shelf-main" @click="open(item)">
            <div class="shelf-row-top">
              <RepoAvatar :full-name="item.repoFullName" :size="40" />
              <div class="shelf-id">
                <div class="shelf-name-line">
                  <span class="shelf-name">{{ item.repoFullName }}</span>
                  <span v-if="item.pinned" class="shelf-pin-tag">置顶</span>
                  <!-- 一个项目一行：它身上的每个标记都挂成小标签，不再拆成多行重复出现 -->
                  <span v-for="t in typesOf(item)" :key="t" class="shelf-type">{{ typeLabel(t) }}</span>
                  <span v-if="item.autoMarked" class="shelf-auto">自动</span>
                </div>
                <div class="shelf-meta">
                  <span v-if="item.language">{{ item.language }}</span>
                  <span>{{ formatStar(item.starCount) }} ★</span>
                  <span>{{ item.feedbackDate }} 标记</span>
                </div>
              </div>
            </div>

            <p class="shelf-desc">{{ item.description || '（仓库没有写简介）' }}</p>

            <span v-if="!item.articleTitle" class="shelf-no-card">还没有项目卡</span>
          </div>

          <div class="shelf-acts">
            <button class="shelf-act" @click.stop="togglePin(item)">{{ item.pinned ? '取消置顶' : '置顶' }}</button>
            <button class="shelf-act shelf-act--danger" @click.stop="remove(item)">移出</button>
          </div>
        </li>
      </ul>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getShelf, pinShelfItem, removeShelfItem } from '../api/shelf'
import RepoAvatar from '../components/RepoAvatar.vue'
import { confirmAction } from '../utils/confirmDialog'

const router = useRouter()

const loading = ref(true)
const loaded = ref(false)
const enabled = ref(true)
const groups = ref([])
const activeType = ref('ALL')
// 后端给的是"去重后的项目数"：一个项目既收藏又读过只算 1 个，各栏的数字仍是各自的标记数
const repoCount = ref(0)

const total = computed(() => repoCount.value)

// 标记总数（各栏之和）：比项目数大，说明有项目同时被打上了多个标记
const markCount = computed(() => groups.value.reduce((sum, g) => sum + (g.count || 0), 0))

// 「全部」不是后端返回的栏，是前端为了方便一次看完加的
const tabs = computed(() => [{ type: 'ALL', label: '全部', count: total.value }, ...groups.value])

const visible = computed(() => {
  if (activeType.value === 'ALL') {
    // 后端按「仓库」聚合，但同一个项目会同时属于收藏栏和读过栏（筛选视图各出现一次），
    // 「全部」里必须再按 repoId 去一次重，否则又是两遍同样的卡。
    // 置顶的提到最前（栏内顺序仍沿用后端的标记日期倒序）
    const seen = new Set()
    const all = []
    for (const g of groups.value) {
      for (const i of g.items) {
        if (seen.has(i.repoId)) continue
        seen.add(i.repoId)
        all.push(i)
      }
    }
    return [...all.filter((i) => i.pinned), ...all.filter((i) => !i.pinned)]
  }
  const hit = groups.value.find((g) => g.type === activeType.value)
  return hit ? hit.items : []
})

// 一行的标签集合：老接口没有 types 时退回单类型，避免升级瞬间白页
const typesOf = (item) => (item.types && item.types.length ? item.types : [item.feedbackType])

const typeLabel = (type) => (groups.value.find((g) => g.type === type) || {}).label || type

// 和后端一个口径：置顶在前、其余按标记日期倒序（后端已排好，这里只做拼接）
const formatStar = (n) => (n == null ? 0 : n.toLocaleString('en-US'))

const load = async () => {
  loading.value = true
  try {
    const data = await getShelf()
    enabled.value = data.enabled !== false
    groups.value = data.groups || []
    repoCount.value = data.total || 0
  } catch (e) {
    // 失败也要把 loaded 置上：否则页面上既没有数据也没有提示，看着像白屏
    enabled.value = true
    groups.value = []
    repoCount.value = 0
    console.warn('书架加载失败', e)
  } finally {
    loading.value = false
    loaded.value = true
  }
}

const togglePin = async (item) => {
  const next = !item.pinned
  item.pinned = next // 先动界面，失败了再回滚（比等 200ms 再变色手感好）
  try {
    await pinShelfItem(item.repoId, next)
    await load()
  } catch (e) {
    item.pinned = !next
    console.warn('置顶失败', e)
  }
}

const remove = async (item) => {
  // 在某一栏里点移出 = 只撤这一栏的标记（收藏里移出，不会把「读过」也删掉）；
  // 在「全部」里点移出 = 这个项目整个离开书架，身上的标记一起撤掉。
  const inTab = activeType.value !== 'ALL'
  const types = inTab ? [activeType.value] : typesOf(item)
  const where = types.map(typeLabel).join('、')
  // 站内确认弹窗（原来是 window.confirm，浏览器皮肤跟整站材质不搭）
  const ok = await confirmAction(`把 ${item.repoFullName} 从「${where}」里移出？`, {
    title: '移出书架',
    confirmText: '移出',
    danger: true,
  })
  if (!ok) return
  try {
    for (const t of types) {
      await removeShelfItem(item.repoId, t)
    }
    await load()
  } catch (e) {
    console.warn('移出失败', e)
  }
}

const open = (item) => router.push(`/repo/${item.repoId}`)

onMounted(load)
</script>
