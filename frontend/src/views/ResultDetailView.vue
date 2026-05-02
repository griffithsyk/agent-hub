<template>
  <div>
    <div class="page-header">
      <h1>核验详情</h1>
      <p>Session: {{ sessionId }}</p>
    </div>

    <!-- Loading / Error States -->
    <div v-if="loading" class="data-table-wrapper" style="padding: 24px; text-align: center;">
      <span class="text-muted">加载中...</span>
    </div>
    <div v-else-if="error" class="data-table-wrapper" style="padding: 24px; text-align: center;">
      <span class="text-red">{{ error }}</span>
    </div>

    <template v-else-if="result">
      <!-- Detail Fields -->
      <div class="detail-grid">
        <div class="detail-field">
          <div class="field-label">Session ID</div>
          <div class="field-value">{{ result.session_id || '-' }}</div>
        </div>
        <div class="detail-field">
          <div class="field-label">Invoice No</div>
          <div class="field-value">{{ result.invoice_no || '-' }}</div>
        </div>
        <div class="detail-field">
          <div class="field-label">BL No</div>
          <div class="field-value">{{ result.bl_no || '-' }}</div>
        </div>
        <div class="detail-field">
          <div class="field-label">状态</div>
          <div class="field-value">
            <span class="badge" :class="result.status">
              {{ result.status === 'passed' ? '通过' : '失败' }}
            </span>
          </div>
        </div>
        <div class="detail-field">
          <div class="field-label">处理耗时</div>
          <div class="field-value">{{ result.processing_time_ms ?? '-' }} ms</div>
        </div>
        <div class="detail-field">
          <div class="field-label">时间戳</div>
          <div class="field-value">{{ formatTimestamp(result.timestamp) }}</div>
        </div>
      </div>

      <!-- Summary -->
      <div v-if="result.summary" class="data-table-wrapper" style="padding: 18px; margin-bottom: 28px;">
        <div class="field-label" style="margin-bottom: 6px;">摘要</div>
        <p style="color: var(--color-text-primary); font-size: 14px; line-height: 1.6;">
          {{ result.summary }}
        </p>
      </div>

      <!-- Mismatches -->
      <div class="page-header">
        <h2>不匹配项</h2>
      </div>

      <div v-if="!mismatches || mismatches.length === 0" class="data-table-wrapper" style="padding: 24px; text-align: center;">
        <span class="text-green" style="font-size: 16px; font-weight: 600;">&#10003; 全部通过</span>
      </div>

      <div v-else class="mismatch-list">
        <div
          v-for="(m, index) in mismatches"
          :key="index"
          class="mismatch-item"
          :class="severityClass(m.severity)"
        >
          <div>
            <div class="mismatch-field">{{ m.rule || m.field || '-' }}</div>
            <span class="badge" :class="severityBadge(m.severity)" style="margin-top: 6px;">
              {{ m.severity || 'medium' }}
            </span>
          </div>
          <div>
            <div class="mismatch-label">期望值</div>
            <div class="mismatch-expected">{{ m.expected ?? '-' }}</div>
          </div>
          <div>
            <div class="mismatch-label">实际值</div>
            <div class="mismatch-actual">{{ m.actual ?? '-' }}</div>
          </div>
        </div>

        <!-- Descriptions below the grid cards -->
        <div
          v-for="(m, index) in mismatches"
          :key="`desc-${index}`"
          style="font-size: 13px; color: var(--color-text-secondary); margin-top: -8px; padding-left: 4px;"
        >
          <span v-if="m.description">{{ m.description }}</span>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useApi } from '../composables/useApi.js'

const props = defineProps({
  sessionId: {
    type: String,
    required: true,
  },
})

const { getResult } = useApi()

const result = ref(null)
const loading = ref(false)
const error = ref(null)

const mismatches = computed(() => {
  if (!result.value) return []
  return result.value.mismatches ?? []
})

function severityClass(severity) {
  const s = (severity || 'medium').toLowerCase()
  if (s === 'high') return 'severity-high'
  if (s === 'low') return 'severity-low'
  return 'severity-medium'
}

function severityBadge(severity) {
  const s = (severity || 'medium').toLowerCase()
  if (s === 'high') return 'failed'
  if (s === 'low') return 'pending'
  return 'warning'
}

function formatTimestamp(ts) {
  if (!ts) return '-'
  const date = new Date(ts)
  return date.toLocaleString('zh-CN', { hour12: false })
}

async function fetchDetail() {
  loading.value = true
  error.value = null
  try {
    result.value = await getResult(props.sessionId)
  } catch (err) {
    error.value = err.message || '请求失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  fetchDetail()
})
</script>
