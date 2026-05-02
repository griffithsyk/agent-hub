<template>
  <div>
    <div style="margin-bottom: 24px;">
      <h2 style="margin: 0 0 4px;">{{ viewMode ? '计划详情' : '新建计划' }}</h2>
      <span style="color: var(--el-text-color-secondary); font-size: 13px;">{{ viewMode ? '查看执行计划的详细信息' : '提交意图，生成并执行任务计划' }}</span>
    </div>

    <template v-if="viewMode">
      <div v-if="submitting" class="loading-wrap">
        <el-icon class="is-loading" :size="28" color="#409EFF"><Loading /></el-icon>
        <span style="color: #909399; font-size: 13px;">加载中...</span>
      </div>
      <el-alert v-else-if="submitError" :title="submitError" type="error" show-icon :closable="false" style="margin-bottom: 16px;" />
    </template>

    <template v-if="!viewMode">
    <el-card shadow="hover" style="margin-bottom: 24px;">
      <el-form label-position="top" @submit.prevent="submitPlan">
        <el-form-item label="意图描述" required>
          <el-input v-model="intent" type="textarea" :rows="3" placeholder="描述你希望智能体完成的目标..." />
        </el-form-item>

        <div style="display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px;">
          <span style="font-size: 13px; font-weight: 600; color: #909399;">上下文参数</span>
          <el-button size="small" @click="addContextField">+ 添加字段</el-button>
        </div>
        <div v-for="(field, index) in contextFields" :key="index" class="context-field-row">
          <el-input v-model="field.key" placeholder="键名" class="context-key-input" />
          <el-input v-model="field.value" placeholder="值" />
          <el-button type="danger" size="small" @click="removeContextField(index)" :icon="Delete" circle />
        </div>

        <el-button type="primary" :loading="submitting" native-type="submit" style="margin-top: 12px;">
          {{ submitting ? '生成中...' : '生成计划' }}
        </el-button>
      </el-form>
    </el-card>

    <el-alert v-if="submitError" :title="submitError" type="error" show-icon :closable="false" style="margin-bottom: 16px;" />
    </template>

    <template v-if="plan">
      <div class="plan-header">
        <div style="display: flex; align-items: center; gap: 12px;">
          <h3 style="margin: 0;">执行计划</h3>
          <el-tag :type="planStatusType" effect="dark">{{ plan.status }}</el-tag>
        </div>
        <span style="color: #909399; font-size: 12px;">计划 ID: {{ plan.plan_id }} · 任务数: {{ plan.task_count }}</span>
      </div>

      <el-card shadow="hover" style="margin-bottom: 24px;">
        <div style="font-size: 12px; font-weight: 600; color: #909399; text-transform: uppercase; margin-bottom: 6px;">意图</div>
        <div style="font-size: 14px; line-height: 1.6;">{{ plan.user_intent || intent }}</div>
      </el-card>

      <div v-if="plan.tasks && plan.tasks.length > 0" class="task-flow">
        <div v-for="(task, index) in plan.tasks" :key="task.task_id" class="task-node-wrapper">
          <el-card shadow="hover" :class="'task-status-' + (task.status || 'PENDING').toLowerCase()" class="task-card">
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px;">
              <span style="font-family: monospace; font-size: 13px; font-weight: 700;">{{ task.task_id }}</span>
              <el-tag :type="taskStatusType(task.status)" size="small">{{ task.status || 'PENDING' }}</el-tag>
            </div>
            <div style="font-size: 14px; color: #606266; margin-bottom: 6px;">{{ task.capability }}</div>
            <div v-if="task.assigned_agent_id" style="font-size: 12px;">
              <el-text type="info" size="small">智能体:</el-text> {{ task.assigned_agent_id }}
            </div>
            <div v-if="task.depends_on && task.depends_on.length > 0" style="font-size: 11px; color: #909399; margin-top: 6px;">
              依赖: {{ task.depends_on.join(', ') }}
            </div>
            <div v-if="task.output" style="margin-top: 8px; padding-top: 8px; border-top: 1px solid #f0f0f0; max-height: 120px; overflow: auto;">
              <pre style="margin: 0; font-size: 11px; white-space: pre-wrap;">{{ JSON.stringify(task.output, null, 2) }}</pre>
            </div>
            <div v-if="task.error_msg" style="margin-top: 6px; color: #f56c6c; font-size: 12px;">{{ task.error_msg }}</div>
          </el-card>
          <div v-if="index < plan.tasks.length - 1" class="task-arrow">
            <el-icon color="#909399"><ArrowDown /></el-icon>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRoute } from 'vue-router'
import { Delete } from '@element-plus/icons-vue'

const route = useRoute()

const intent = ref('')
const contextFields = ref([])
const submitting = ref(false)
const submitError = ref(null)
const plan = ref(null)
const refreshCountdown = ref(3)
const viewMode = computed(() => !!route.query.id)

let refreshTimer = null
let countdownTimer = null

const planStatusType = computed(() => {
  const status = plan.value?.status
  if (status === 'COMPLETED' || status === 'SUCCESS') return 'success'
  if (status === 'FAILED') return 'danger'
  if (status === 'EXECUTING') return 'warning'
  return 'info'
})

function addContextField() { contextFields.value.push({ key: '', value: '' }) }
function removeContextField(index) { contextFields.value.splice(index, 1) }

function buildContext() {
  const ctx = {}
  for (const field of contextFields.value) {
    if (field.key && field.value) ctx[field.key] = field.value
  }
  return ctx
}

function taskStatusType(status) {
  const normalized = (status || 'PENDING').toUpperCase()
  if (normalized === 'SUCCESS' || normalized === 'COMPLETED') return 'success'
  if (normalized === 'FAILED') return 'danger'
  if (normalized === 'RUNNING' || normalized === 'DISPATCHED') return 'warning'
  return 'info'
}

async function submitPlan() {
  submitError.value = null
  plan.value = null
  submitting.value = true

  try {
    const response = await fetch('/api/agent/plan', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ intent: intent.value, context: buildContext() }),
    })
    if (!response.ok) {
      const message = await response.text().catch(() => response.statusText)
      throw new Error(`API ${response.status}: ${message}`)
    }
    plan.value = await response.json()
    if (plan.value.status === 'EXECUTING' || plan.value.status === 'CREATED') { startAutoRefresh() }
  } catch (err) {
    submitError.value = err.message || '计划生成失败'
  } finally {
    submitting.value = false
  }
}

async function fetchPlanStatus() {
  if (!plan.value?.plan_id) return
  try {
    const response = await fetch(`/api/agent/plans/${plan.value.plan_id}`)
    if (!response.ok) return
    const updated = await response.json()
    plan.value = updated
    if (updated.status !== 'EXECUTING' && updated.status !== 'CREATED') { stopAutoRefresh() }
  } catch { /* keep previous */ }
}

function startAutoRefresh() {
  stopAutoRefresh()
  refreshCountdown.value = 3
  countdownTimer = setInterval(() => { refreshCountdown.value = refreshCountdown.value <= 0 ? 3 : refreshCountdown.value - 1 }, 1000)
  refreshTimer = setInterval(() => { fetchPlanStatus() }, 3000)
}

function stopAutoRefresh() {
  if (refreshTimer) { clearInterval(refreshTimer); refreshTimer = null }
  if (countdownTimer) { clearInterval(countdownTimer); countdownTimer = null }
}

onMounted(() => {
  const planId = route.query.id
  if (planId) {
    submitting.value = true
    fetch(`/api/agent/plans/${planId}`)
      .then(r => { if (!r.ok) throw new Error(`API ${r.status}`); return r.json() })
      .then(data => {
        plan.value = data
        if (data.status === 'EXECUTING' || data.status === 'CREATED') startAutoRefresh()
      })
      .catch(err => { submitError.value = err.message || '加载计划失败' })
      .finally(() => { submitting.value = false })
  }
})

onUnmounted(() => { stopAutoRefresh() })
</script>

<style scoped>
.loading-wrap { display: flex; align-items: center; gap: 8px; justify-content: center; padding: 60px 0; }
.task-flow { display: flex; flex-direction: column; gap: 0; margin-bottom: 24px; }
.task-node-wrapper { display: flex; flex-direction: column; align-items: center; }
.task-card { width: 100%; max-width: 600px; transition: border-color 0.2s; }
.task-card.task-status-success { border-left: 3px solid #67c23a; }
.task-card.task-status-failed { border-left: 3px solid #f56c6c; }
.task-card.task-status-running, .task-card.task-status-dispatched { border-left: 3px solid #e6a23c; }
.task-arrow { padding: 4px 0; }
.context-field-row { display: flex; gap: 8px; margin-bottom: 8px; }
.context-key-input { width: 180px; }
.plan-header { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; flex-wrap: wrap; }
@media (max-width: 768px) {
  .context-field-row { flex-wrap: wrap; }
  .context-key-input { width: 100%; }
}
</style>
