<template>
  <div>
    <div class="page-header">
      <h1>手动触发</h1>
      <p>手动提交发票和提单图片进行核验</p>
    </div>

    <!-- Form -->
    <div class="data-table-wrapper" style="padding: 24px; margin-bottom: 28px;">
      <form @submit.prevent="submit">
        <div class="form-group">
          <label for="invoiceUrl">发票图片 URL (invoice_image_url)</label>
          <input
            id="invoiceUrl"
            v-model="invoiceUrl"
            type="text"
            placeholder="https://example.com/invoice.jpg"
            required
          />
        </div>
        <div class="form-group">
          <label for="blUrl">提单图片 URL (bl_image_url)</label>
          <input
            id="blUrl"
            v-model="blUrl"
            type="text"
            placeholder="https://example.com/bl.jpg"
            required
          />
        </div>
        <button type="submit" class="btn primary" :disabled="submitting">
          {{ submitting ? '核验中...' : '提交核验' }}
        </button>
      </form>
    </div>

    <!-- Error -->
    <div v-if="submitError" class="data-table-wrapper" style="padding: 18px; margin-bottom: 28px; border-color: var(--color-red);">
      <span class="text-red">{{ submitError }}</span>
    </div>

    <!-- Processing State -->
    <div v-if="submitting" class="data-table-wrapper" style="padding: 24px; text-align: center;">
      <div style="font-size: 16px; color: var(--color-text-primary); margin-bottom: 8px;">
        正在处理核验请求...
      </div>
      <div class="text-muted" style="font-size: 13px;">
        请稍候，OCR 识别与比对中
      </div>
    </div>

    <!-- Result Panel -->
    <div v-if="result && !submitting">
      <div class="page-header">
        <h2>核验结果</h2>
      </div>

      <div class="data-table-wrapper" style="padding: 20px; margin-bottom: 28px;">
        <div class="flex-between mb-md" style="flex-wrap: wrap; gap: 8px;">
          <div>
            <span class="badge" :class="result.status" style="font-size: 14px; padding: 5px 14px;">
              {{ result.status === 'passed' ? '通过' : '失败' }}
            </span>
          </div>
          <span class="text-muted" style="font-size: 13px;">
            Session: {{ result.session_id || '-' }}
          </span>
        </div>

        <div v-if="result.summary" style="margin-bottom: 16px; font-size: 14px; color: var(--color-text-secondary); line-height: 1.6;">
          {{ result.summary }}
        </div>

        <div v-if="result.processing_time_ms" class="text-muted" style="font-size: 13px;">
          处理耗时: {{ result.processing_time_ms }} ms
        </div>
      </div>

      <!-- Mismatch Details -->
      <template v-if="result.mismatches && result.mismatches.length > 0">
        <div class="page-header">
          <h2>不匹配项 ({{ result.mismatches.length }})</h2>
        </div>
        <div class="mismatch-list">
          <div
            v-for="(m, index) in result.mismatches"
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
        </div>
      </template>

      <div v-else class="data-table-wrapper" style="padding: 20px; text-align: center;">
        <span class="text-green" style="font-size: 15px; font-weight: 600;">&#10003; 全部通过，无不匹配项</span>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useApi } from '../composables/useApi.js'

const { triggerVerification } = useApi()

const invoiceUrl = ref('')
const blUrl = ref('')
const submitting = ref(false)
const submitError = ref(null)
const result = ref(null)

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

async function submit() {
  submitError.value = null
  result.value = null
  submitting.value = true

  try {
    result.value = await triggerVerification(invoiceUrl.value, blUrl.value)
  } catch (err) {
    submitError.value = err.message || '核验请求失败'
  } finally {
    submitting.value = false
  }
}
</script>
