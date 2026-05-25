<template>
  <div>
    <div class="page-header">
      <div>
        <h2 style="margin: 0 0 4px;">商户智能体</h2>
        <span style="color: var(--el-text-color-secondary); font-size: 13px;">已入驻的商户智能体及其能力声明</span>
      </div>
      <div class="header-actions">
        <el-button @click="showPending = !showPending" :type="showPending ? 'warning' : 'default'" size="default">
          待审核 <el-badge v-if="pendingCount > 0" :value="pendingCount" style="margin-left: 4px;" />
        </el-button>
        <el-button type="primary" @click="showForm = !showForm">
          {{ showForm ? '取消' : '+ 注册智能体' }}
        </el-button>
      </div>
    </div>

    <!-- 注册表单 -->
    <el-card v-if="showForm" shadow="hover" style="margin-bottom: 24px;">
      <el-form :model="regForm" label-position="top" @submit.prevent="submitRegistration">
        <el-row :gutter="16">
          <el-col :xs="24" :sm="12">
            <el-form-item label="名称" required>
              <el-input v-model="regForm.name" placeholder="我的远程智能体" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="商户名称">
              <el-input v-model="regForm.merchantName" placeholder="入驻商户名称" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="能力标识" required>
          <el-select v-model="regForm.capability" placeholder="请选择已发布的能力" style="width: 100%;" filterable>
            <el-option v-for="cap in publishedCaps" :key="cap.code" :label="`${cap.name} (${cap.code})`" :value="cap.code">
              <span>{{ cap.name }}</span>
              <span style="float: right; color: #8492a6; font-size: 12px;">{{ cap.code }}</span>
            </el-option>
          </el-select>
          <div v-if="publishedCaps.length === 0" style="color: #f56c6c; font-size: 12px; margin-top: 4px;">
            暂无已发布的能力，请先在能力目录中发布能力
          </div>
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="regForm.description" type="textarea" :rows="2" placeholder="描述该智能体的功能..." />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :xs="24" :sm="8">
            <el-form-item label="优先级 (1-10)">
              <el-input-number v-model="regForm.priority" :min="1" :max="10" style="width: 100%;" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="16">
            <el-form-item label="回调地址" required>
              <el-input v-model="regForm.callbackUrl" placeholder="https://example.com/agent/execute" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="输出键名">
          <el-input v-model="regForm.outputKey" :placeholder="regForm.capability || 'capability'" />
        </el-form-item>

        <el-form-item label="前置能力依赖">
          <div style="display: flex; gap: 8px; margin-bottom: 8px;">
            <el-input v-model="newReqCap" placeholder="能力名称" @keydown.enter.prevent="addReqCap" />
            <el-button size="small" @click="addReqCap">添加</el-button>
          </div>
          <div v-if="regForm.requiredCapabilities.length > 0" style="display: flex; flex-wrap: wrap; gap: 6px;">
            <el-tag v-for="(cap, i) in regForm.requiredCapabilities" :key="'rc-'+i" closable type="warning" @close="removeReqCap(i)">{{ cap }}</el-tag>
          </div>
        </el-form-item>

        <el-form-item label="上下文消费字段">
          <div style="display: flex; gap: 8px; margin-bottom: 8px;">
            <el-input v-model="newCtxKey" placeholder="字段名" @keydown.enter.prevent="addCtxKey" />
            <el-button size="small" @click="addCtxKey">添加</el-button>
          </div>
          <div v-if="regForm.contextKeys.length > 0" style="display: flex; flex-wrap: wrap; gap: 6px;">
            <el-tag v-for="(key, i) in regForm.contextKeys" :key="'ck-'+i" closable @close="removeCtxKey(i)">{{ key }}</el-tag>
          </div>
        </el-form-item>

        <el-alert v-if="formError" :title="formError" type="error" show-icon :closable="false" style="margin-bottom: 12px;" />

        <el-button type="primary" :loading="submitting" native-type="submit">{{ submitting ? '注册中...' : '注册智能体' }}</el-button>
        <span class="hint-text">注册后需等待运营方审核通过</span>
      </el-form>
    </el-card>

    <!-- 待审核面板 -->
    <el-card v-if="showPending" shadow="hover" style="margin-bottom: 24px;">
      <template #header>
        <span style="font-weight: 600;">待审核智能体</span>
      </template>
      <!-- 移动端卡片 -->
      <div class="mobile-only">
        <el-card v-for="row in pendingAgents" :key="row.agent_id" shadow="never" style="margin-bottom: 10px; background: #fafafa;">
          <div style="font-family: monospace; font-size: 12px; color: #409EFF; margin-bottom: 4px;">{{ row.agent_id }}</div>
          <div style="font-weight: 600; margin-bottom: 2px;">{{ row.name }}</div>
          <div v-if="row.merchant_name" style="font-size: 12px; color: #909399;">商户: {{ row.merchant_name }}</div>
          <div style="font-size: 12px; color: #909399; margin-bottom: 8px;">能力: {{ row.capability }}</div>
          <div style="display: flex; gap: 8px;">
            <el-button size="small" type="success" @click="reviewAgent(row.agent_id, 'approve')">通过</el-button>
            <el-button size="small" type="danger" @click="reviewAgent(row.agent_id, 'reject')">拒绝</el-button>
          </div>
        </el-card>
        <el-empty v-if="pendingAgents.length === 0" description="暂无待审核智能体" :image-size="40" />
      </div>
      <!-- 桌面端表格 -->
      <el-table :data="pendingAgents" stripe empty-text="暂无待审核智能体" class="desktop-only">
        <el-table-column prop="agent_id" label="ID" width="160">
          <template #default="{ row }">
            <span style="font-family: monospace; font-size: 12px;">{{ row.agent_id }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="名称" width="140" />
        <el-table-column prop="merchant_name" label="商户" width="140" />
        <el-table-column prop="capability" label="能力" width="140" />
        <el-table-column prop="callback_url" label="回调地址" min-width="200" show-overflow-tooltip />
        <el-table-column label="操作" width="200" align="center">
          <template #default="{ row }">
            <el-button size="small" type="success" @click="reviewAgent(row.agent_id, 'approve')">通过</el-button>
            <el-button size="small" type="danger" @click="reviewAgent(row.agent_id, 'reject')">拒绝</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-alert v-if="fetchError" :title="fetchError" type="error" show-icon :closable="false" style="margin-bottom: 16px;" />

    <div v-if="loading" class="loading-wrap">
      <el-icon class="is-loading" :size="28" color="#409EFF"><Loading /></el-icon>
      <span style="color: #909399; font-size: 13px;">加载中...</span>
    </div>

    <!-- 智能体卡片 -->
    <template v-else>
    <el-row :gutter="16">
      <el-col :xs="24" :sm="12" :md="8" v-for="agent in agents" :key="agent.agent_id">
        <el-card shadow="hover" class="agent-card">
          <!-- 标题行 -->
          <div class="card-head">
            <span class="agent-name">{{ agent.name || agent.agent_id }}</span>
            <el-tag :type="agent.priority >= 8 ? 'success' : agent.priority >= 4 ? 'warning' : 'danger'" size="small" round class="priority-tag" @click="startEditPriority(agent)">P{{ agent.priority || 5 }}</el-tag>
          </div>

          <!-- 商户行 -->
          <div class="card-merchant">
            <el-icon :size="14" color="#909399"><UserFilled /></el-icon>
            <span>{{ agent.merchant_name || '平台内置' }}</span>
          </div>

          <!-- 标签行 -->
          <div class="card-tags">
            <el-tag v-if="agent.agent_type === 'REMOTE'" type="warning" size="small" effect="dark">远程</el-tag>
            <el-tag v-else size="small" effect="plain">内置</el-tag>
            <el-tag effect="plain" round size="small">{{ agent.capability }}</el-tag>
            <el-tag v-if="agent.review_status"
              :type="agent.review_status === 'APPROVED' ? 'success' : agent.review_status === 'PENDING' ? 'warning' : 'danger'"
              size="small" effect="dark"
            >{{ agent.review_status === 'APPROVED' ? '已通过' : agent.review_status === 'PENDING' ? '待审核' : '已拒绝' }}</el-tag>
          </div>

          <!-- 详情区（固定高度） -->
          <div class="card-body">
            <div class="field"><span class="fk">ID</span><span class="fv mono">{{ agent.agent_id }}</span></div>
            <div class="field desc-field">
              <span class="fk">描述</span>
              <span class="fv">{{ agent.description || '-' }}</span>
            </div>
          </div>

          <!-- 指标 -->
          <div class="card-metrics">
            <div class="m"><div class="ml">耗时</div><div class="mv">{{ agent.avg_response_ms != null ? agent.avg_response_ms + 'ms' : '-' }}</div></div>
            <div class="m"><div class="ml">成功率</div><div class="mv" :style="{color: rateColor(agent.success_rate)}">{{ agent.success_rate != null ? agent.success_rate.toFixed(1) + '%' : '-' }}</div></div>
            <div class="m"><div class="ml">负载</div><div class="mv">{{ agent.current_load != null ? agent.current_load : '-' }}</div></div>
          </div>

          <!-- 操作 -->
          <div v-if="editingPriorityId === agent.agent_id" class="priority-editor">
            <el-input-number v-model="editingPriorityVal" :min="1" :max="10" size="small" style="width: 100px;" />
            <el-button type="primary" size="small" :loading="savingPriority" @click="savePriority(agent)">保存</el-button>
            <el-button size="small" @click="editingPriorityId = null">取消</el-button>
          </div>
          <el-button v-if="agent.agent_type === 'REMOTE' && editingPriorityId !== agent.agent_id" type="danger" plain size="small" class="card-action" @click="unregisterAgent(agent.agent_id)">注销</el-button>
        </el-card>
      </el-col>
    </el-row>
    <el-empty v-if="agents.length === 0 && !fetchError" description="暂无已注册的商户智能体" />
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import { UserFilled } from '@element-plus/icons-vue'

const agents = ref([])
const pendingAgents = ref([])
const publishedCaps = ref([])
const fetchError = ref(null)
const loading = ref(true)
const showForm = ref(false)
const showPending = ref(false)
const submitting = ref(false)
const formError = ref(null)

const regForm = ref({ name: '', capability: '', description: '', priority: 5, callbackUrl: '', outputKey: '', requiredCapabilities: [], contextKeys: [], merchantName: '' })
const newReqCap = ref('')
const newCtxKey = ref('')
const editingPriorityId = ref(null)
const editingPriorityVal = ref(5)
const savingPriority = ref(false)
let refreshTimer = null

const pendingCount = computed(() => pendingAgents.value.length)

function rateColor(rate) {
  if (rate >= 90) return '#67c23a'
  if (rate >= 70) return '#e6a23c'
  return '#f56c6c'
}

function addReqCap() {
  const cap = newReqCap.value.trim()
  if (cap && !regForm.value.requiredCapabilities.includes(cap)) regForm.value.requiredCapabilities.push(cap)
  newReqCap.value = ''
}
function removeReqCap(i) { regForm.value.requiredCapabilities.splice(i, 1) }
function addCtxKey() {
  const key = newCtxKey.value.trim()
  if (key && !regForm.value.contextKeys.includes(key)) regForm.value.contextKeys.push(key)
  newCtxKey.value = ''
}
function removeCtxKey(i) { regForm.value.contextKeys.splice(i, 1) }

async function submitRegistration() {
  formError.value = null
  if (!regForm.value.capability) { formError.value = '请选择能力标识'; return }
  if (!regForm.value.callbackUrl.trim() || (!regForm.value.callbackUrl.startsWith('http://') && !regForm.value.callbackUrl.startsWith('https://'))) { formError.value = '回调地址必须是有效的 HTTP(S) URL'; return }
  submitting.value = true
  try {
    const response = await fetch('/api/agent/register', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        name: regForm.value.name, capability: regForm.value.capability, description: regForm.value.description,
        priority: regForm.value.priority, callback_url: regForm.value.callbackUrl,
        output_key: regForm.value.outputKey || undefined, required_capabilities: regForm.value.requiredCapabilities,
        context_keys: regForm.value.contextKeys, merchant_name: regForm.value.merchantName,
      }),
    })
    if (!response.ok) { const data = await response.json().catch(() => ({})); throw new Error(data.error || `API ${response.status}`) }
    ElMessage.success('注册成功，等待审核')
    showForm.value = false
    regForm.value = { name: '', capability: '', description: '', priority: 5, callbackUrl: '', outputKey: '', requiredCapabilities: [], contextKeys: [], merchantName: '' }
    fetchAgents()
    fetchPending()
  } catch (err) { formError.value = err.message || '注册失败' } finally { submitting.value = false }
}

async function unregisterAgent(agentId) {
  try {
    const response = await fetch(`/api/agent/register/${agentId}`, { method: 'DELETE' })
    if (!response.ok && response.status !== 204) { const data = await response.json().catch(() => ({})); throw new Error(data.error || `API ${response.status}`) }
    ElMessage.success('注销成功')
    fetchAgents()
  } catch (err) { fetchError.value = err.message }
}

async function reviewAgent(agentId, action) {
  try {
    const response = await fetch(`/api/agent/register/${agentId}/${action}`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ comment: '' }),
    })
    if (!response.ok) throw new Error(`API ${response.status}`)
    ElMessage.success(action === 'approve' ? '已通过审核' : '已拒绝')
    fetchAgents()
    fetchPending()
  } catch (err) { ElMessage.error(err.message) }
}

function startEditPriority(agent) {
  editingPriorityId.value = agent.agent_id
  editingPriorityVal.value = agent.priority || 5
}

async function savePriority(agent) {
  savingPriority.value = true
  try {
    const response = await fetch(`/api/agent/register/${agent.agent_id}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ priority: editingPriorityVal.value }),
    })
    if (!response.ok) {
      const data = await response.json().catch(() => ({}))
      throw new Error(data.error || `API ${response.status}`)
    }
    agent.priority = editingPriorityVal.value
    editingPriorityId.value = null
    ElMessage.success(`优先级已更新为 P${editingPriorityVal.value}`)
  } catch (err) {
    ElMessage.error(err.message || '更新优先级失败')
  } finally {
    savingPriority.value = false
  }
}

async function fetchAgents() {
  try {
    const response = await fetch('/api/agent/capabilities')
    if (!response.ok) throw new Error(`API ${response.status}`)
    const data = await response.json()
    agents.value = Array.isArray(data) ? data : (data.agents || data.capabilities || [])
    fetchError.value = null
  } catch (err) { fetchError.value = err.message || '获取智能体列表失败' }
  finally { loading.value = false }
}

async function fetchPending() {
  try {
    const response = await fetch('/api/agent/register/pending')
    if (!response.ok) return
    pendingAgents.value = await response.json()
  } catch (_) { /* ignore */ }
}

async function fetchPublishedCaps() {
  try {
    const response = await fetch('/api/capability-catalog/published')
    if (!response.ok) return
    publishedCaps.value = await response.json()
  } catch (_) { /* ignore */ }
}

onMounted(() => {
  fetchAgents()
  fetchPending()
  fetchPublishedCaps()
  refreshTimer = setInterval(() => { fetchAgents(); fetchPending() }, 10000)
})
onUnmounted(() => { if (refreshTimer) { clearInterval(refreshTimer); refreshTimer = null } })
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 24px; }
.header-actions { display: flex; gap: 8px; }
.hint-text { margin-left: 12px; color: var(--el-text-color-secondary); font-size: 12px; }
.loading-wrap { display: flex; align-items: center; gap: 8px; justify-content: center; padding: 60px 0; }
.mobile-only { display: none; }
.desktop-only { display: block; }

/* 卡片网格 — 等高 */
.el-col { display: flex; }
.agent-card {
  flex: 1;
  display: flex;
  flex-direction: column;
  border-left: 3px solid #409EFF;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.agent-card:hover { border-left-color: #66b1ff; }

/* 头部 */
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}
.agent-name {
  font-size: 15px;
  font-weight: 700;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  min-width: 0;
}

/* 商户行 */
.card-merchant {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: #606266;
  margin-bottom: 8px;
}

/* 标签行 */
.card-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin-bottom: 10px;
}

/* 详情区 — 固定高度保证等高 */
.card-body {
  flex: 1;
  margin-bottom: 10px;
}
.field {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 12px;
  line-height: 22px;
}
.fk {
  color: #909399;
  white-space: nowrap;
  min-width: 32px;
}
.fv {
  color: var(--el-text-color-primary, #303133);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  min-width: 0;
}
.fv.mono { font-family: 'SF Mono', Consolas, monospace; font-size: 11px; }
.desc-field .fv { color: #909399; white-space: normal; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }

/* 指标栏 */
.card-metrics {
  display: flex;
  align-items: center;
  border-top: 1px solid #ebeef5;
  padding-top: 10px;
}
.m { flex: 1; text-align: center; }
.m + .m { border-left: 1px solid #ebeef5; }
.ml { font-size: 11px; color: #909399; }
.mv { font-weight: 600; font-size: 14px; }

/* 操作按钮 */
.card-action { margin-top: 10px; width: 100%; }

/* 优先级 */
.priority-tag { cursor: pointer; transition: transform 0.15s; }
.priority-tag:hover { transform: scale(1.15); }
.priority-editor { display: flex; align-items: center; gap: 6px; margin-top: 10px; }

@media (max-width: 768px) {
  .page-header { flex-direction: column; gap: 12px; }
  .header-actions { width: 100%; }
  .header-actions .el-button { flex: 1; }
  .hint-text { display: block; margin: 8px 0 0 0; }
  .mobile-only { display: block; }
  .desktop-only { display: none; }
  .card-metrics { flex-wrap: wrap; }
  .m { flex: 0 0 33.33%; margin-bottom: 6px; }
  .card-action { flex: 0 0 100%; }
}
</style>
