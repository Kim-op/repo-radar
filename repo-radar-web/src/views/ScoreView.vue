<template>
  <div class="score-page">
    <!-- 工具条：选日期 + 重跑 + 当日摘要 -->
    <div class="toolbar">
      <div class="toolbar-left">
        <el-date-picker
          v-model="date"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="选择日期"
          :clearable="false"
          @change="loadRanking"
        />
        <el-button type="primary" :loading="running" @click="handleRun">重跑评分</el-button>
        <el-button :loading="loading" @click="loadRanking">刷新榜单</el-button>
      </div>
      <div class="toolbar-right" v-if="runResult">
        <span class="pill">候选 {{ runResult.candidateCount }}</span>
        <span class="pill pill--hl">入选 {{ runResult.selectedCount }}</span>
        <span class="pill">规则 {{ runResult.ruleVersion }}</span>
        <span class="pill">权重 {{ runResult.weights.heat }}/{{ runResult.weights.health }}/{{ runResult.weights.learning }}</span>
        <span class="pill">耗时 {{ runResult.costMs }}ms</span>
      </div>
    </div>

    <!-- 榜单 -->
    <div class="card">
      <div class="card-head">
        <h2>{{ date }} 评分榜单</h2>
        <span class="hint">总分 = 热度×{{ weights.heat }} + 健康×{{ weights.health }} + 学习×{{ weights.learning }} − 风险扣分</span>
      </div>

      <el-table
        v-loading="loading"
        :data="rows"
        stripe
        size="small"
        empty-text="这一天还没有评分，点「重跑评分」生成"
      >
        <el-table-column prop="rank" label="#" width="52" align="center" />
        <el-table-column label="仓库" min-width="230">
          <template #default="{ row }">
            <a
              class="repo"
              :href="'https://github.com/' + row.fullName"
              target="_blank"
              rel="noreferrer"
            >{{ row.fullName }}</a>
            <el-tag v-if="row.selected === 1" size="small" effect="dark" class="tag-selected">入选</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="language" label="语言" width="100" />
        <el-table-column prop="starCount" label="★" width="90" align="right" />
        <el-table-column label="热度" width="88" align="right">
          <template #default="{ row }">{{ num(row.heatScore) }}</template>
        </el-table-column>
        <el-table-column label="健康" width="88" align="right">
          <template #default="{ row }">{{ num(row.healthScore) }}</template>
        </el-table-column>
        <el-table-column label="学习" width="88" align="right">
          <template #default="{ row }">{{ num(row.learningScore) }}</template>
        </el-table-column>
        <el-table-column label="风险" width="80" align="right">
          <template #default="{ row }">
            <span :class="{ minus: Number(row.riskPenalty) > 0 }">
              {{ Number(row.riskPenalty) > 0 ? '-' + num(row.riskPenalty) : '0' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="总分" width="96" align="right">
          <template #default="{ row }">
            <strong class="total">{{ num(row.totalScore) }}</strong>
          </template>
        </el-table-column>
      </el-table>

      <div class="foot">共 {{ rows.length }} 行 · 名次按 总分降序 → star 降序 → repo_id 升序 全序排列</div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { runScore, getRanking } from '../api/score'

// 默认看今天
const date = ref(new Date().toISOString().slice(0, 10))
const rows = ref([])
const runResult = ref(null)
const loading = ref(false)
const running = ref(false)
// 权重：跑过一次评分后由后端返回真实值，没跑过先用默认展示
const weights = ref({ heat: 0.4, health: 0.25, learning: 0.35 })

// 分数统一保留两位，null 安全
const num = (v) => (v == null ? '-' : Number(v).toFixed(2))

async function loadRanking() {
  loading.value = true
  try {
    rows.value = (await getRanking(date.value, 20)) || []
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function handleRun() {
  running.value = true
  try {
    runResult.value = await runScore(date.value)
    weights.value = runResult.value.weights
    ElMessage.success(`评分完成：入选 ${runResult.value.selectedCount} 个`)
    await loadRanking()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    running.value = false
  }
}

onMounted(loadRanking)
</script>

<style scoped>
.score-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.toolbar-left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.toolbar-right {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.pill {
  font-size: 12px;
  color: #6b7c92;
  background: #fff;
  border: 1px solid #e4e9f0;
  border-radius: 999px;
  padding: 3px 10px;
}

.pill--hl {
  color: #1f5fd6;
  border-color: #c9dbfb;
  background: #eff4fe;
}

.card {
  background: #fff;
  border: 1px solid #e4e9f0;
  border-radius: 16px;
  padding: 20px;
}

.card-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.card-head h2 {
  margin: 0;
  font-size: 17px;
}

.hint {
  font-size: 12px;
  color: #6b7c92;
}

.repo {
  color: #1f5fd6;
  text-decoration: none;
  font-weight: 600;
}

.repo:hover {
  text-decoration: underline;
}

.tag-selected {
  margin-left: 8px;
  background: linear-gradient(135deg, #1f5fd6, #f2673a);
  border: none;
}

.minus {
  color: #d64545;
}

.total {
  color: #0e1b2c;
}

.foot {
  margin-top: 12px;
  font-size: 12px;
  color: #97a4b6;
}
</style>
