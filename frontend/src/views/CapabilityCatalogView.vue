<template>
  <div>
    <div class="page-header">
      <div>
        <h2 style="margin: 0 0 4px;">能力目录管理</h2>
        <span style="color: var(--el-text-color-secondary); font-size: 13px;">定义平台能力标准，发布后商户可申请注册</span>
      </div>
      <el-button type="primary" @click="openForm()">+ 新增能力</el-button>
    </div>

    <el-alert v-if="fetchError" :title="fetchError" type="error" show-icon :closable="false" style="margin-bottom: 16px;" />

    <div v-if="loading" class="loading-wrap">
      <el-icon class="is-loading" :size="28" color="#409EFF"><Loading /></el-icon>
      <span style="color: #909399; font-size: 13px;">加载中...</span>
    </div>

    <template v-else>
    <!-- 移动端卡片列表 -->
    <div class="mobile-only">
      <el-card v-for="row in capabilities" :key="row.code" shadow="hover" style="margin-bottom: 12px;">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px;">
          <span style="font-family: monospace; color: #409EFF; font-weight: 600;">{{ row.code }}</span>
          <el-tag :type="row.published ? 'success' : 'info'" size="small" effect="dark">
            {{ row.published ? '已发布' : '未发布' }}
          </el-tag>
        </div>
        <div style="font-weight: 600; margin-bottom: 4px;">{{ row.name }}</div>
        <div v-if="row.description" style="font-size: 13px; color: #909399; margin-bottom: 10px;">{{ row.description }}</div>
        <div style="display: flex; gap: 6px;">
          <el-button size="small" @click="openForm(row)">编辑</el-button>
          <el-button size="small" :type="row.published ? 'warning' : 'success'" @click="togglePublish(row)">
            {{ row.published ? '下架' : '发布' }}
          </el-button>
          <el-button size="small" type="danger" @click="deleteCap(row)">删除</el-button>
        </div>
      </el-card>
      <el-empty v-if="capabilities.length === 0" description="暂无能力定义" />
    </div>

    <!-- 桌面端表格 -->
    <el-table :data="capabilities" stripe style="width: 100%;" empty-text="暂无能力定义" class="desktop-only">
      <el-table-column prop="code" label="能力编码" width="180">
        <template #default="{ row }">
          <span style="font-family: monospace; color: #409EFF;">{{ row.code }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="name" label="名称" width="160" />
      <el-table-column prop="description" label="描述" min-width="200" show-overflow-tooltip />
      <el-table-column label="发布状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.published ? 'success' : 'info'" size="small" effect="dark">
            {{ row.published ? '已发布' : '未发布' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="220" align="center">
        <template #default="{ row }">
          <el-button size="small" @click="openForm(row)">编辑</el-button>
          <el-button size="small" :type="row.published ? 'warning' : 'success'" @click="togglePublish(row)">
            {{ row.published ? '下架' : '发布' }}
          </el-button>
          <el-button size="small" type="danger" @click="deleteCap(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    </template>

    <el-dialog v-model="formVisible" :title="editingCode ? '编辑能力' : '新增能力'" :width="dialogWidth" destroy-on-close>
      <el-form :model="capForm" label-position="top">
        <el-form-item label="能力编码" required>
          <el-input v-model="capForm.code" :disabled="!!editingCode" placeholder="如 invoice_ocr" />
        </el-form-item>
        <el-form-item label="名称" required>
          <el-input v-model="capForm.name" placeholder="如 发票OCR识别" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="capForm.description" type="textarea" :rows="2" placeholder="描述该能力的用途..." />
        </el-form-item>
        <el-form-item label="输入规范">
          <el-input v-model="capForm.input_schema" type="textarea" :rows="3" placeholder="JSON 或文本描述输入参数" />
        </el-form-item>
        <el-form-item label="输出规范">
          <el-input v-model="capForm.output_schema" type="textarea" :rows="3" placeholder="JSON 或文本描述输出格式" />
        </el-form-item>
      </el-form>
      <el-alert v-if="formError" :title="formError" type="error" show-icon :closable="false" style="margin-bottom: 12px;" />
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCap">{{ submitting ? '保存中...' : '保存' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'

const capabilities = ref([])
const fetchError = ref(null)
const loading = ref(true)
const formVisible = ref(false)
const submitting = ref(false)
const formError = ref(null)
const editingCode = ref(null)
const capForm = ref({ code: '', name: '', description: '', input_schema: '', output_schema: '' })

const dialogWidth = computed(() => window.innerWidth <= 768 ? '92%' : '520px')

function openForm(row) {
  if (row) {
    editingCode.value = row.code
    capForm.value = { code: row.code, name: row.name, description: row.description || '', input_schema: row.input_schema || '', output_schema: row.output_schema || '' }
  } else {
    editingCode.value = null
    capForm.value = { code: '', name: '', description: '', input_schema: '', output_schema: '' }
  }
  formError.value = null
  formVisible.value = true
}

async function submitCap() {
  formError.value = null
  if (!capForm.value.code.trim() || !capForm.value.name.trim()) { formError.value = '编码和名称不能为空'; return }
  submitting.value = true
  try {
    const url = editingCode.value ? `/api/capability-catalog/${editingCode.value}` : '/api/capability-catalog'
    const method = editingCode.value ? 'PUT' : 'POST'
    const response = await fetch(url, {
      method,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(capForm.value),
    })
    if (!response.ok) { const data = await response.json().catch(() => ({})); throw new Error(data.error || `API ${response.status}`) }
    formVisible.value = false
    fetchCaps()
  } catch (err) { formError.value = err.message } finally { submitting.value = false }
}

async function togglePublish(row) {
  try {
    const response = await fetch(`/api/capability-catalog/${row.code}/publish`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ published: !row.published }),
    })
    if (!response.ok) throw new Error(`API ${response.status}`)
    fetchCaps()
  } catch (err) { fetchError.value = err.message }
}

async function deleteCap(row) {
  try {
    const response = await fetch(`/api/capability-catalog/${row.code}`, { method: 'DELETE' })
    if (!response.ok && response.status !== 204) throw new Error(`API ${response.status}`)
    fetchCaps()
  } catch (err) { fetchError.value = err.message }
}

async function fetchCaps() {
  try {
    const response = await fetch('/api/capability-catalog')
    if (!response.ok) throw new Error(`API ${response.status}`)
    capabilities.value = await response.json()
    fetchError.value = null
  } catch (err) { fetchError.value = err.message || '获取能力目录失败' }
  finally { loading.value = false }
}

onMounted(() => { fetchCaps() })
</script>

<style scoped>
.page-header { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 24px; }
.loading-wrap { display: flex; align-items: center; gap: 8px; justify-content: center; padding: 60px 0; }
.mobile-only { display: none; }
.desktop-only { display: block; }
@media (max-width: 768px) {
  .mobile-only { display: block; }
  .desktop-only { display: none; }
  .page-header { flex-direction: column; gap: 12px; }
}
</style>
