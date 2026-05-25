<template>
  <div>
    <div style="margin-bottom: 24px;">
      <h2 style="margin: 0 0 4px;">仪表盘</h2>
      <span style="color: var(--el-text-color-secondary); font-size: 13px;">实时任务执行统计与事件流</span>
    </div>

    <div v-if="loading" class="loading-wrap">
      <el-icon class="is-loading" :size="28" color="#409EFF"><Loading /></el-icon>
      <span style="color: #909399; font-size: 13px;">加载中...</span>
    </div>

    <template v-else>
    <el-row :gutter="16" style="margin-bottom: 24px;">
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card-item" style="margin-bottom: 12px;">
          <el-statistic title="总计划数" :value="stats.totalPlans" />
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card-item" style="margin-bottom: 12px;">
          <el-statistic title="已完成" :value="stats.completedPlans">
            <template #suffix><span style="color: #67c23a;">✓</span></template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card-item" style="margin-bottom: 12px;">
          <el-statistic title="总任务数" :value="stats.totalTasks" />
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card-item" style="margin-bottom: 12px;">
          <el-statistic title="任务成功 / 失败" :value="stats.successTasks">
            <template #suffix>
              <span style="color: #909399; font-size: 16px;"> / </span>
              <span style="color: #f56c6c;">{{ stats.failedTasks }}</span>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="hover" class="heartbeat-card" style="margin-bottom: 24px;">
      <template #header>
        <div style="display: flex; justify-content: space-between; align-items: center;">
          <span>智能体心跳监控</span>
          <div style="display: flex; gap: 8px;">
            <el-tag size="small" type="success" round>{{ heartbeatSummary.online }} 在线</el-tag>
            <el-tag size="small" type="danger" round>{{ heartbeatSummary.offline }} 离线</el-tag>
            <el-tag size="small" type="info" round>{{ heartbeatSummary.unknown }} 未知</el-tag>
          </div>
        </div>
      </template>

      <div class="heartbeat-table-wrap">
        <el-table :data="heartbeatAgents" size="small" style="width: 100%;" :header-cell-style="{ background: '#fafafa', color: '#606266' }">
          <el-table-column label="名称" min-width="120">
            <template #default="{ row }">
              <span style="font-weight: 500;">{{ row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column label="商户" min-width="100">
            <template #default="{ row }">
              <span style="color: #909399;">{{ row.merchant_name || '平台内置' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.agent_type === 'BUILTIN' ? '' : 'warning'" effect="plain">{{ row.agent_type === 'BUILTIN' ? '内置' : '远程' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="能力" min-width="110">
            <template #default="{ row }">
              <span>{{ row.capability }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <span :class="'status-dot status-' + (row.status || 'UNKNOWN').toLowerCase()" style="display: inline-flex; align-items: center; gap: 4px;">
                <i class="dot-icon"></i>
                {{ statusLabel(row.status) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="最后心跳" width="160">
            <template #default="{ row }">
              <span style="font-size: 12px; color: #909399;">{{ row.last_heartbeat_at ? formatTime(row.last_heartbeat_at) : '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="最后探测" width="160">
            <template #default="{ row }">
              <span style="font-size: 12px; color: #909399;">{{ row.last_probe_at ? formatTime(row.last_probe_at) : '-' }}</span>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="heartbeat-mobile">
        <div v-for="agent in heartbeatAgents" :key="agent.agent_id" class="hb-mobile-item">
          <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 6px;">
            <span style="font-weight: 500;">{{ agent.name }}</span>
            <span :class="'status-dot status-' + (agent.status || 'UNKNOWN').toLowerCase()" style="display: inline-flex; align-items: center; gap: 4px;">
              <i class="dot-icon"></i>
              {{ statusLabel(agent.status) }}
            </span>
          </div>
          <div style="font-size: 12px; color: #909399; display: flex; flex-wrap: wrap; gap: 4px 12px;">
            <span>{{ agent.merchant_name || '平台内置' }}</span>
            <span>{{ agent.capability }}</span>
            <span>{{ agent.last_heartbeat_at ? formatTime(agent.last_heartbeat_at) : '-' }}</span>
          </div>
        </div>
        <el-empty v-if="heartbeatAgents.length === 0" description="暂无智能体" :image-size="50" />
      </div>
    </el-card>

    <el-card shadow="hover" style="margin-bottom: 24px;">
      <template #header><span>成功 / 失败趋势</span></template>
      <div class="chart-wrapper">
        <Line v-if="chartData" :data="chartData" :options="chartOptions" />
        <el-empty v-else description="暂无趋势数据" :image-size="60" />
      </div>
    </el-card>

    <el-card shadow="hover">
      <template #header>
        <div style="display: flex; justify-content: space-between; align-items: center;">
          <span>事件流</span>
          <el-tag size="small" type="info" round>{{ events.length }} 条事件</el-tag>
        </div>
      </template>
      <div ref="streamContainer" class="event-stream">
        <div v-for="event in events" :key="event._receivedAt" class="event-item">
          <el-text type="info" size="small" style="min-width: 70px;">{{ formatTime(event._receivedAt) }}</el-text>
          <el-text>{{ formatEventBody(event) }}</el-text>
        </div>
        <el-empty v-if="events.length === 0" description="等待事件..." :image-size="50" />
      </div>
    </el-card>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, nextTick, watch } from 'vue'
import { Line } from 'vue-chartjs'
import {
  Chart as ChartJS,
  CategoryScale,
  LinearScale,
  PointElement,
  LineElement,
  Title,
  Tooltip,
  Legend,
  Filler,
} from 'chart.js'
import { useApi } from '../composables/useApi.js'
import { useEventSource } from '../composables/useEventSource.js'

ChartJS.register(CategoryScale, LinearScale, PointElement, LineElement, Title, Tooltip, Legend, Filler)

const { getStats } = useApi()
const { events, connect, disconnect } = useEventSource()

const stats = ref({ totalPlans: 0, completedPlans: 0, failedPlans: 0, totalTasks: 0, successTasks: 0, failedTasks: 0 })
const trendRecords = ref([])
const streamContainer = ref(null)
const loading = ref(true)
const heartbeatAgents = ref([])
let statsTimer = null
let heartbeatTimer = null

const chartOptions = {
  responsive: true,
  maintainAspectRatio: true,
  aspectRatio: 3,
  scales: {
    x: { ticks: { color: '#909399', maxTicksLimit: 10 }, grid: { color: '#ebeef5' } },
    y: { ticks: { color: '#909399', stepSize: 1 }, grid: { color: '#ebeef5' }, beginAtZero: true },
  },
  plugins: { legend: { labels: { color: '#303133', usePointStyle: true } } },
}

const chartData = computed(() => {
  if (trendRecords.value.length === 0) return null
  const last20 = trendRecords.value.slice(-20)
  const labels = last20.map((_, i) => `#${i + 1}`)
  return {
    labels,
    datasets: [
      { label: '成功', data: last20.map((r) => (r.status === 'passed' || r.status === 'SUCCESS' ? 1 : 0)), borderColor: '#67c23a', backgroundColor: 'rgba(103, 194, 58, 0.1)', fill: true, tension: 0.3 },
      { label: '失败', data: last20.map((r) => (r.status === 'failed' || r.status === 'FAILED' ? 1 : 0)), borderColor: '#f56c6c', backgroundColor: 'rgba(245, 108, 108, 0.1)', fill: true, tension: 0.3 },
    ],
  }
})

function formatTime(isoString) {
  if (!isoString) return ''
  return new Date(isoString).toLocaleTimeString('zh-CN', { hour12: false })
}

function formatEventBody(event) {
  if (event.task_id) return `[${event.status || '未知'}] ${event.task_id} (${event.capability || ''})`
  if (event.status) {
    const label = (event.status === 'passed' || event.status === 'SUCCESS') ? '成功' : '失败'
    return `[${label}] ${event.session_id || '未知'}`
  }
  return event.raw || JSON.stringify(event)
}

const heartbeatSummary = computed(() => {
  const online = heartbeatAgents.value.filter(a => a.status === 'ONLINE').length
  const offline = heartbeatAgents.value.filter(a => a.status === 'OFFLINE').length
  const unknown = heartbeatAgents.value.filter(a => a.status !== 'ONLINE' && a.status !== 'OFFLINE').length
  return { online, offline, unknown }
})

function statusLabel(status) {
  if (status === 'ONLINE') return '在线'
  if (status === 'OFFLINE') return '离线'
  return '未知'
}

async function fetchHeartbeat() {
  try {
    const res = await fetch('/api/agent/heartbeat/status')
    if (res.ok) {
      const data = await res.json()
      heartbeatAgents.value = data.agents || []
    }
  } catch { /* keep previous */ }
}

async function fetchStats() {
  try {
    const data = await getStats()
    stats.value = {
      totalPlans: data.total_plans ?? 0,
      completedPlans: data.completed_plans ?? 0,
      failedPlans: data.failed_plans ?? 0,
      totalTasks: data.total_tasks ?? 0,
      successTasks: data.success_tasks ?? 0,
      failedTasks: data.failed_tasks ?? 0,
    }
  } catch { /* keep previous */ }
  finally { loading.value = false }
}

function autoScroll() {
  nextTick(() => { if (streamContainer.value) { streamContainer.value.scrollTop = streamContainer.value.scrollHeight } })
}

watch(events, () => { autoScroll() })

onMounted(() => { fetchStats(); fetchHeartbeat(); statsTimer = setInterval(fetchStats, 5000); heartbeatTimer = setInterval(fetchHeartbeat, 10000); connect() })
onUnmounted(() => { if (statsTimer) { clearInterval(statsTimer); statsTimer = null }; if (heartbeatTimer) { clearInterval(heartbeatTimer); heartbeatTimer = null }; disconnect() })
</script>

<style scoped>
.loading-wrap { display: flex; align-items: center; gap: 8px; justify-content: center; padding: 60px 0; }
.stat-card-item :deep(.el-statistic__head) { font-size: 13px; color: #909399; }
.stat-card-item :deep(.el-statistic__number) { font-size: 28px; font-weight: 700; }
@media (max-width: 768px) {
  .stat-card-item :deep(.el-statistic__number) { font-size: 22px; }
}
.chart-wrapper { overflow-x: auto; }
.event-stream { max-height: 320px; overflow-y: auto; }
.event-item { display: flex; gap: 12px; padding: 6px 0; border-bottom: 1px solid #f0f0f0; font-size: 13px; }
.status-dot { font-size: 13px; font-weight: 500; }
.status-dot .dot-icon { display: inline-block; width: 8px; height: 8px; border-radius: 50%; }
.status-online .dot-icon { background: #67c23a; }
.status-offline .dot-icon { background: #f56c6c; }
.status-unknown .dot-icon { background: #909399; }
.heartbeat-table-wrap { display: block; }
.heartbeat-mobile { display: none; }
.hb-mobile-item { padding: 10px 0; border-bottom: 1px solid #f0f0f0; }
.hb-mobile-item:last-child { border-bottom: none; }
@media (max-width: 768px) {
  .heartbeat-table-wrap { display: none; }
  .heartbeat-mobile { display: block; }
}
</style>
