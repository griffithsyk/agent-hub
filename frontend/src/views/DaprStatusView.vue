<template>
  <div>
    <div style="margin-bottom: 24px;">
      <h2 style="margin: 0 0 4px;">Dapr 状态</h2>
      <span style="color: var(--el-text-color-secondary); font-size: 13px;">Sidecar 健康状态与订阅信息</span>
    </div>

    <div v-if="loading && !status" class="loading-wrap">
      <el-icon class="is-loading" :size="28" color="#409EFF"><Loading /></el-icon>
      <span style="color: #909399; font-size: 13px;">加载中...</span>
    </div>
    <el-alert v-else-if="error" :title="error" type="error" show-icon :closable="false" />

    <template v-else-if="status">
      <el-row :gutter="16" style="margin-bottom: 24px;">
        <el-col :xs="24" :sm="8" style="margin-bottom: 12px;">
          <el-card shadow="hover">
            <div style="text-align: center;">
              <el-icon :size="32" :color="isHealthy ? '#67c23a' : '#f56c6c'">
                <component :is="isHealthy ? 'SuccessFilled' : 'CircleCloseFilled'" />
              </el-icon>
              <div style="font-size: 20px; font-weight: 700; margin-top: 8px;" :style="{ color: isHealthy ? '#67c23a' : '#f56c6c' }">
                {{ isHealthy ? '健康' : '异常' }}
              </div>
              <div style="font-size: 12px; color: #909399;">Sidecar 健康状态</div>
            </div>
          </el-card>
        </el-col>
        <el-col :xs="24" :sm="8" style="margin-bottom: 12px;">
          <el-card shadow="hover">
            <div style="text-align: center;">
              <el-icon :size="32" color="#409EFF"><Link /></el-icon>
              <div style="font-size: 20px; font-weight: 700; margin-top: 8px;">{{ sidecarPort }}</div>
              <div style="font-size: 12px; color: #909399;">Sidecar 端口</div>
            </div>
          </el-card>
        </el-col>
        <el-col :xs="24" :sm="8" style="margin-bottom: 12px;">
          <el-card shadow="hover">
            <div style="text-align: center;">
              <el-icon :size="32" color="#e6a23c"><Message /></el-icon>
              <div style="font-size: 20px; font-weight: 700; margin-top: 8px;">{{ topicCount }}</div>
              <div style="font-size: 12px; color: #909399;">订阅主题数</div>
            </div>
          </el-card>
        </el-col>
      </el-row>

      <el-card v-if="topics.length > 0" shadow="hover" style="margin-bottom: 24px;">
        <template #header><span>订阅主题</span></template>
        <el-table :data="topics" stripe>
          <el-table-column type="index" label="#" width="60" />
          <el-table-column label="主题名称">
            <template #default="{ row }">{{ row.topic ?? row.name ?? row }}</template>
          </el-table-column>
          <el-table-column label="Pubsub 名称">
            <template #default="{ row }">{{ row.pubsubname ?? row.pubsub ?? '-' }}</template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-card shadow="hover">
        <template #header><span>原始响应</span></template>
        <pre style="margin: 0; font-size: 12px; white-space: pre-wrap; word-break: break-all; font-family: monospace; line-height: 1.5; color: #303133;">{{ formattedJson }}</pre>
      </el-card>
    </template>

    <div style="margin-top: 12px; text-align: right;">
      <span style="color: #909399; font-size: 12px;">每 10 秒自动刷新 · 上次更新: {{ lastRefresh }}</span>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useApi } from '../composables/useApi.js'

const { getDaprStatus } = useApi()
const status = ref(null)
const loading = ref(false)
const error = ref(null)
const lastRefresh = ref('-')
let refreshTimer = null

const isHealthy = computed(() => {
  if (!status.value) return false
  const health = status.value.health ?? status.value.healthy ?? status.value.is_healthy
  if (typeof health === 'boolean') return health
  if (typeof health === 'string') return health.toLowerCase() === 'true' || health.toLowerCase() === 'healthy'
  return true
})

const sidecarPort = computed(() => {
  if (!status.value) return '-'
  return status.value.port ?? status.value.sidecar_port ?? status.value.daprPort ?? '-'
})

const topics = computed(() => {
  if (!status.value) return []
  return status.value.topics ?? status.value.subscriptions ?? []
})

const topicCount = computed(() => topics.value.length)

const formattedJson = computed(() => {
  if (!status.value) return ''
  try { return JSON.stringify(status.value, null, 2) } catch { return String(status.value) }
})

function formatNow() { return new Date().toLocaleTimeString('zh-CN', { hour12: false }) }

async function fetchStatus() {
  loading.value = true; error.value = null
  try { status.value = await getDaprStatus(); lastRefresh.value = formatNow() }
  catch (err) { error.value = err.message || '获取状态失败' }
  finally { loading.value = false }
}

onMounted(() => { fetchStatus(); refreshTimer = setInterval(fetchStatus, 10000) })
onUnmounted(() => { if (refreshTimer) { clearInterval(refreshTimer); refreshTimer = null } })
</script>

<style scoped>
.loading-wrap { display: flex; align-items: center; gap: 8px; justify-content: center; padding: 60px 0; }
</style>
