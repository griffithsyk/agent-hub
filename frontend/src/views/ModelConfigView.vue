<template>
  <div>
    <div class="page-header">
      <div>
        <h2 style="margin: 0 0 4px;">模型配置管理</h2>
        <span style="color: var(--el-text-color-secondary); font-size: 13px;">管理 LLM 供应商配置，新建计划时可选择使用的模型</span>
      </div>
      <el-button type="primary" @click="openForm()">+ 新增配置</el-button>
    </div>

    <el-alert v-if="fetchError" :title="fetchError" type="error" show-icon :closable="false" style="margin-bottom: 16px;" />

    <div v-if="loading" class="loading-wrap">
      <el-icon class="is-loading" :size="28" color="#409EFF"><Loading /></el-icon>
      <span style="color: #909399; font-size: 13px;">加载中...</span>
    </div>

    <template v-else>
    <div class="mobile-only">
      <el-card v-for="row in configs" :key="row.id" shadow="hover" style="margin-bottom: 12px;">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px;">
          <span style="font-weight: 600;">{{ row.name }}</span>
          <el-tag v-if="row.is_default" size="small" type="success" effect="dark" style="margin-left: 6px;">默认</el-tag>
          <el-tag v-else size="small" effect="plain">{{ row.provider }}</el-tag>
        </div>
        <div style="font-size: 13px; color: #606266; margin-bottom: 4px;">{{ row.model_name }}</div>
        <div style="font-size: 11px; color: #909399; margin-bottom: 4px; word-break: break-all;">{{ row.api_url }}</div>
        <div style="font-size: 11px; color: #909399; margin-bottom: 10px;">Temperature: {{ row.temperature }}</div>
        <div style="display: flex; gap: 6px;">
          <el-button v-if="!row.is_default" size="small" type="success" @click="setDefault(row)">设为默认</el-button>
          <el-button size="small" @click="openForm(row)">编辑</el-button>
          <el-button size="small" type="danger" @click="deleteConfig(row)">删除</el-button>
        </div>
      </el-card>
    </div>

    <div class="desktop-only">
      <el-table :data="configs" size="small" style="width: 100%;" :header-cell-style="{ background: '#fafafa', color: '#606266' }">
        <el-table-column prop="name" label="名称" min-width="140">
          <template #default="{ row }">
            <span style="font-weight: 500;">{{ row.name }}</span>
            <el-tag v-if="row.is_default" size="small" type="success" effect="dark" style="margin-left: 6px;">默认</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="provider" label="供应商" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ row.provider }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="model_name" label="模型" min-width="120" />
        <el-table-column prop="api_url" label="API URL" min-width="200">
          <template #default="{ row }"><span style="font-size: 12px; color: #909399;">{{ row.api_url }}</span></template>
        </el-table-column>
        <el-table-column prop="api_key" label="API Key" width="100" align="center">
          <template #default="{ row }"><span style="color: #909399; font-size: 12px;">{{ row.api_key ? '****...' : '-' }}</span></template>
        </el-table-column>
        <el-table-column prop="temperature" label="温度" width="80" align="center" />
        <el-table-column label="操作" width="180" align="center">
          <template #default="{ row }">
            <el-button v-if="!row.is_default" size="small" type="success" @click="setDefault(row)">设为默认</el-button>
            <el-button size="small" @click="openForm(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="deleteConfig(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
    </template>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑配置' : '新增配置'" width="520px" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="名称" required>
          <el-input v-model="form.name" placeholder="例如：阿里云通义千问" />
        </el-form-item>
        <el-form-item label="供应商">
          <el-select v-model="form.provider" style="width: 100%;" @change="onProviderChange">
            <el-option v-for="p in providerList" :key="p.value" :label="p.label" :value="p.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="API URL" required>
          <el-input v-model="form.apiUrl" :placeholder="providerDefaults[form.provider]?.urlPlaceholder || '请输入 API URL'" />
        </el-form-item>
        <el-form-item label="API Key">
          <el-input v-model="form.apiKey" :placeholder="providerDefaults[form.provider]?.keyPlaceholder || 'sk-...'" show-password />
        </el-form-item>
        <el-form-item label="模型名称" required>
          <el-input v-model="form.modelName" :placeholder="providerDefaults[form.provider]?.modelPlaceholder || '请输入模型名称'" />
        </el-form-item>
        <el-form-item label="Temperature">
          <el-input-number v-model="form.temperature" :min="0" :max="2" :step="0.1" :precision="1" style="width: 100%;" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitConfig">
          {{ editingId ? '更新' : '创建' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessageBox, ElMessage } from 'element-plus'

const providerDefaults = {
  openai: {
    label: 'OpenAI',
    url: 'https://api.openai.com/v1/chat/completions',
    urlPlaceholder: 'https://api.openai.com/v1/chat/completions',
    keyPlaceholder: 'sk-...',
    model: 'gpt-4o',
    modelPlaceholder: 'gpt-4o / gpt-4o-mini'
  },
  azure: {
    label: 'Azure OpenAI',
    url: '',
    urlPlaceholder: 'https://{resource}.openai.azure.com/openai/deployments/{deployment}/chat/completions?api-version=2024-02-15-preview',
    keyPlaceholder: 'Azure API Key',
    model: '',
    modelPlaceholder: '部署名称 (deployment name)'
  },
  google: {
    label: 'Google Gemini',
    url: 'https://generativelanguage.googleapis.com/v1beta/openai/chat/completions',
    urlPlaceholder: 'https://generativelanguage.googleapis.com/v1beta/openai/chat/completions',
    keyPlaceholder: 'AIza...',
    model: 'gemini-2.0-flash',
    modelPlaceholder: 'gemini-2.0-flash / gemini-2.0-flash-lite'
  },
  deepseek: {
    label: 'DeepSeek',
    url: 'https://api.deepseek.com/v1/chat/completions',
    urlPlaceholder: 'https://api.deepseek.com/v1/chat/completions',
    keyPlaceholder: 'sk-...',
    model: 'deepseek-chat',
    modelPlaceholder: 'deepseek-chat / deepseek-reasoner'
  },
  zhipu: {
    label: '智谱 (ChatGLM)',
    url: 'https://open.bigmodel.cn/api/paas/v4/chat/completions',
    urlPlaceholder: 'https://open.bigmodel.cn/api/paas/v4/chat/completions',
    keyPlaceholder: '请输入智谱 API Key',
    model: 'glm-4-flash',
    modelPlaceholder: 'glm-4-flash / glm-4-plus / glm-4'
  },
  qwen: {
    label: '通义千问',
    url: 'https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions',
    urlPlaceholder: 'https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions',
    keyPlaceholder: 'sk-...',
    model: 'qwen-turbo',
    modelPlaceholder: 'qwen-turbo / qwen-plus / qwen-max'
  },
  ollama: {
    label: 'Ollama',
    url: 'http://localhost:11434/v1/chat/completions',
    urlPlaceholder: 'http://localhost:11434/v1/chat/completions',
    keyPlaceholder: '本地无需 Key，留空即可',
    model: 'llama3',
    modelPlaceholder: 'llama3 / qwen2 / mistral'
  },
  other: {
    label: '其他',
    url: '',
    urlPlaceholder: '请输入 OpenAI 兼容 API URL',
    keyPlaceholder: '请输入 API Key',
    model: '',
    modelPlaceholder: '请输入模型名称'
  }
}

const providerList = Object.entries(providerDefaults).map(([value, def]) => ({
  value,
  label: def.label
}))

const configs = ref([])
const loading = ref(true)
const fetchError = ref(null)
const dialogVisible = ref(false)
const submitting = ref(false)
const editingId = ref(null)
const form = ref({ name: '', provider: 'openai', apiUrl: '', apiKey: '', modelName: '', temperature: 0.3 })

function onProviderChange(provider) {
  const defaults = providerDefaults[provider]
  if (!defaults) return
  if (!form.value.apiUrl || Object.values(providerDefaults).some(d => d.url && d.url === form.value.apiUrl)) {
    form.value.apiUrl = defaults.url
  }
  if (!form.value.modelName || Object.values(providerDefaults).some(d => d.model && d.model === form.value.modelName)) {
    form.value.modelName = defaults.model
  }
}

async function fetchConfigs() {
  loading.value = true
  fetchError.value = null
  try {
    const res = await fetch('/api/model-configs')
    if (!res.ok) throw new Error(`API ${res.status}`)
    configs.value = await res.json()
  } catch (err) {
    fetchError.value = err.message || '加载失败'
  } finally {
    loading.value = false
  }
}

function openForm(row) {
  if (row) {
    editingId.value = row.id
    form.value = {
      name: row.name || '',
      provider: row.provider || 'openai',
      apiUrl: row.api_url || '',
      apiKey: row.api_key || '',
      modelName: row.model_name || '',
      temperature: row.temperature ?? 0.3
    }
  } else {
    editingId.value = null
    const defaults = providerDefaults.openai
    form.value = { name: '', provider: 'openai', apiUrl: defaults.url, apiKey: '', modelName: defaults.model, temperature: 0.3 }
  }
  dialogVisible.value = true
}

async function submitConfig() {
  submitting.value = true
  try {
    const payload = {
      name: form.value.name,
      provider: form.value.provider,
      api_url: form.value.apiUrl,
      api_key: form.value.apiKey,
      model_name: form.value.modelName,
      temperature: form.value.temperature
    }
    const url = editingId.value ? `/api/model-configs/${editingId.value}` : '/api/model-configs'
    const method = editingId.value ? 'PUT' : 'POST'
    const res = await fetch(url, {
      method,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    })
    if (!res.ok) {
      const data = await res.json().catch(() => ({}))
      throw new Error(data.error || `API ${res.status}`)
    }
    dialogVisible.value = false
    ElMessage.success(editingId.value ? '配置已更新' : '配置已创建')
    fetchConfigs()
  } catch (err) {
    ElMessage.error(err.message || '保存失败')
  } finally {
    submitting.value = false
  }
}

async function deleteConfig(row) {
  try {
    await ElMessageBox.confirm(`确定删除配置 "${row.name}"？`, '确认删除', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
    const res = await fetch(`/api/model-configs/${row.id}`, { method: 'DELETE' })
    if (!res.ok) throw new Error(`API ${res.status}`)
    ElMessage.success('配置已删除')
    fetchConfigs()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') {
      ElMessage.error(err.message || '删除失败')
    }
  }
}

async function setDefault(row) {
  try {
    const res = await fetch(`/api/model-configs/${row.id}/set-default`, { method: 'PATCH' })
    if (!res.ok) throw new Error(`API ${res.status}`)
    ElMessage.success(`已将 "${row.name}" 设为默认`)
    fetchConfigs()
  } catch (err) {
    ElMessage.error(err.message || '设置失败')
  }
}

onMounted(() => { fetchConfigs() })
</script>

<style scoped>
.page-header { display: flex; align-items: center; justify-content: space-between; margin-bottom: 24px; flex-wrap: wrap; gap: 12px; }
.loading-wrap { display: flex; align-items: center; gap: 8px; justify-content: center; padding: 60px 0; }
.mobile-only { display: none; }
.desktop-only { display: block; }
@media (max-width: 768px) {
  .mobile-only { display: block; }
  .desktop-only { display: none; }
}
</style>
