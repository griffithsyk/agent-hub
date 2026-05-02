<template>
  <div>
    <div class="page-header">
      <div>
        <h2 style="margin: 0 0 4px;">执行计划</h2>
        <span style="color: var(--el-text-color-secondary); font-size: 13px;">所有已生成的执行计划列表</span>
      </div>
      <el-button type="primary" @click="$router.push('/agent/plan')">
        <el-icon><Plus /></el-icon> 新建计划
      </el-button>
    </div>

    <el-alert v-if="fetchError" :title="fetchError" type="error" show-icon :closable="false" style="margin-bottom: 16px;" />

    <div v-if="loading" class="loading-wrap">
      <el-icon class="is-loading" :size="28" color="#409EFF"><Loading /></el-icon>
      <span style="color: #909399; font-size: 13px;">加载中...</span>
    </div>

    <template v-else>
      <!-- 移动端卡片列表 -->
      <div class="mobile-only">
        <el-card v-for="row in plans" :key="row.plan_id" shadow="hover" style="margin-bottom: 12px; cursor: pointer;" @click="navigateToPlan(row)">
          <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 6px;">
            <el-text type="primary" style="font-family: monospace; font-size: 12px;">{{ truncate(row.plan_id, 16) }}</el-text>
            <el-tag :type="statusType(row.status)" size="small" effect="dark">{{ row.status || '-' }}</el-tag>
          </div>
          <div style="font-size: 14px; margin-bottom: 4px;">{{ truncate(row.user_intent || row.intent, 50) }}</div>
          <div style="display: flex; justify-content: space-between; font-size: 12px; color: #909399;">
            <span>任务数: {{ row.tasks ? row.tasks.length : (row.task_count ?? 0) }}</span>
            <span>{{ formatTime(row.created_at) }}</span>
          </div>
        </el-card>
        <el-empty v-if="plans.length === 0 && !fetchError" description="暂无执行计划" />
      </div>

      <!-- 桌面端表格 -->
      <el-card shadow="hover" class="desktop-only">
        <el-table :data="plans" stripe style="width: 100%;" @row-click="navigateToPlan" highlight-current-row>
          <el-table-column label="计划 ID" width="160">
            <template #default="{ row }">
              <el-text type="primary" style="font-family: monospace; font-size: 12px;">{{ truncate(row.plan_id, 12) }}</el-text>
            </template>
          </el-table-column>
          <el-table-column label="会话 ID" width="140">
            <template #default="{ row }">
              <span style="color: #909399; font-size: 12px;">{{ truncate(row.session_id, 12) || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="意图" min-width="200">
            <template #default="{ row }">
              <span :title="row.user_intent || row.intent">{{ truncate(row.user_intent || row.intent, 40) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="120" align="center">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" size="small" effect="dark">{{ row.status || '-' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="任务数" width="80" align="center">
            <template #default="{ row }">
              {{ row.tasks ? row.tasks.length : (row.task_count ?? 0) }}
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="160">
            <template #default="{ row }">
              <span style="color: #909399; font-size: 12px;">{{ formatTime(row.created_at) }}</span>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="plans.length === 0 && !fetchError" description="暂无执行计划" />
      </el-card>
    </template>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()
const plans = ref([])
const fetchError = ref(null)
const loading = ref(true)
let refreshTimer = null

function truncate(text, maxLength) {
  if (!text) return ''
  if (text.length <= maxLength) return text
  return text.substring(0, maxLength) + '...'
}

function statusType(status) {
  if (!status) return 'info'
  const upper = status.toUpperCase()
  if (upper === 'COMPLETED' || upper === 'SUCCESS') return 'success'
  if (upper === 'FAILED') return 'danger'
  if (upper === 'EXECUTING' || upper === 'RUNNING') return 'warning'
  return 'info'
}

function formatTime(isoString) {
  if (!isoString) return '-'
  const date = new Date(isoString)
  if (isNaN(date.getTime())) return '-'
  return date.toLocaleString('zh-CN', { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false })
}

function navigateToPlan(row) {
  router.push(`/agent/plan?id=${row.plan_id}`)
}

async function fetchPlans() {
  try {
    const response = await fetch('/api/agent/plans')
    if (!response.ok) throw new Error(`API ${response.status}`)
    const data = await response.json()
    plans.value = Array.isArray(data) ? data : (data.plans || [])
    fetchError.value = null
  } catch (err) {
    fetchError.value = err.message || '获取计划列表失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  fetchPlans()
  refreshTimer = setInterval(fetchPlans, 5000)
})

onUnmounted(() => {
  if (refreshTimer) { clearInterval(refreshTimer); refreshTimer = null }
})
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 24px; }
.mobile-only { display: none; }
.desktop-only { display: block; }
.loading-wrap { display: flex; align-items: center; gap: 8px; justify-content: center; padding: 60px 0; }
@media (max-width: 768px) {
  .page-header { flex-direction: column; gap: 12px; align-items: flex-start; }
  .mobile-only { display: block; }
  .desktop-only { display: none; }
}
</style>
