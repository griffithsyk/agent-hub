<template>
  <div>
    <div class="page-header">
      <h1>核验结果</h1>
      <p>所有贸易单证核验记录</p>
    </div>

    <!-- Filter Buttons -->
    <div class="flex-between mb-md" style="flex-wrap: wrap; gap: 8px;">
      <div class="flex-between gap-sm">
        <button
          class="btn secondary"
          :style="filter === 'all' ? { background: 'var(--color-accent)', color: '#fff', borderColor: 'var(--color-accent)' } : {}"
          @click="filter = 'all'"
        >
          全部
        </button>
        <button
          class="btn secondary"
          :style="filter === 'passed' ? { background: 'var(--color-green)', color: '#fff', borderColor: 'var(--color-green)' } : {}"
          @click="filter = 'passed'"
        >
          通过
        </button>
        <button
          class="btn secondary"
          :style="filter === 'failed' ? { background: 'var(--color-red)', color: '#fff', borderColor: 'var(--color-red)' } : {}"
          @click="filter = 'failed'"
        >
          失败
        </button>
      </div>
      <button class="btn secondary" @click="fetchResults" :disabled="loading">
        &#8635; 刷新
      </button>
    </div>

    <!-- Data Table -->
    <div class="data-table-wrapper">
      <table class="data-table">
        <thead>
          <tr>
            <th>Session ID</th>
            <th>Invoice No</th>
            <th>BL No</th>
            <th>状态</th>
            <th>不匹配数</th>
            <th>耗时 (ms)</th>
            <th>时间戳</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="7" style="text-align: center; color: var(--color-text-muted);">
              加载中...
            </td>
          </tr>
          <tr v-else-if="error">
            <td colspan="7" style="text-align: center; color: var(--color-red);">
              {{ error }}
            </td>
          </tr>
          <tr v-else-if="filteredResults.length === 0">
            <td colspan="7" style="text-align: center; color: var(--color-text-muted);">
              暂无数据
            </td>
          </tr>
          <tr
            v-else
            v-for="item in filteredResults"
            :key="item.session_id"
            style="cursor: pointer;"
            @click="goToDetail(item.session_id)"
          >
            <td>
              <a>{{ truncate(item.session_id, 12) }}</a>
            </td>
            <td>{{ item.invoice_no || '-' }}</td>
            <td>{{ item.bl_no || '-' }}</td>
            <td>
              <span class="badge" :class="item.status">{{ item.status === 'passed' ? '通过' : '失败' }}</span>
            </td>
            <td>{{ item.mismatch_count ?? (item.mismatches ? item.mismatches.length : 0) }}</td>
            <td>{{ item.processing_time_ms ?? '-' }}</td>
            <td>{{ formatTimestamp(item.timestamp) }}</td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- Pagination -->
    <div class="flex-between" style="flex-wrap: wrap; gap: 8px;">
      <span class="text-muted" style="font-size: 13px;">
        第 {{ currentPage }} 页 &middot; 每页 {{ pageSize }} 条
      </span>
      <div class="flex-between gap-sm">
        <button
          class="btn secondary"
          :disabled="currentPage <= 1"
          @click="currentPage--; fetchResults()"
        >
          上一页
        </button>
        <button
          class="btn secondary"
          :disabled="filteredResults.length < pageSize"
          @click="currentPage++; fetchResults()"
        >
          下一页
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useApi } from '../composables/useApi.js'

const router = useRouter()
const { getResults } = useApi()

const results = ref([])
const loading = ref(false)
const error = ref(null)
const currentPage = ref(1)
const pageSize = ref(20)
const filter = ref('all')

const filteredResults = computed(() => {
  if (filter.value === 'all') return results.value
  return results.value.filter((item) => item.status === filter.value)
})

function truncate(str, len) {
  if (!str) return '-'
  return str.length > len ? `${str.slice(0, len)}...` : str
}

function formatTimestamp(ts) {
  if (!ts) return '-'
  const date = new Date(ts)
  return date.toLocaleString('zh-CN', { hour12: false })
}

function goToDetail(sessionId) {
  router.push(`/results/${sessionId}`)
}

async function fetchResults() {
  loading.value = true
  error.value = null
  try {
    const data = await getResults(currentPage.value, pageSize.value)
    results.value = Array.isArray(data) ? data : (data.results ?? data.items ?? [])
  } catch (err) {
    error.value = err.message || '请求失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  fetchResults()
})
</script>
