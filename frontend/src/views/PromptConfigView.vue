<template>
  <div>
    <div style="margin-bottom: 24px; display: flex; justify-content: space-between; align-items: center;">
      <div>
        <h2 style="margin: 0 0 4px;">提示词配置</h2>
        <span style="color: var(--el-text-color-secondary); font-size: 13px;">管理系统提示词，用于 LLM 意图分析和任务规划</span>
      </div>
      <el-button type="primary" @click="openCreate">+ 新建提示词</el-button>
    </div>

    <div v-if="loading" class="loading-wrap">
      <el-icon class="is-loading" :size="28" color="#409EFF"><Loading /></el-icon>
    </div>

    <el-empty v-else-if="configs.length === 0" description="暂无提示词配置" />

    <div v-else>
      <el-card v-for="cfg in configs" :key="cfg.id" shadow="hover" style="margin-bottom: 12px;">
        <div style="display: flex; justify-content: space-between; align-items: flex-start;">
          <div style="flex: 1; min-width: 0;">
            <div style="display: flex; align-items: center; gap: 8px; margin-bottom: 6px;">
              <span style="font-weight: 600; font-size: 15px;">{{ cfg.name }}</span>
              <el-tag v-if="cfg.is_default" size="small" type="success" effect="plain">默认</el-tag>
            </div>
            <div v-if="cfg.description" style="font-size: 13px; color: #909399; margin-bottom: 8px;">{{ cfg.description }}</div>
            <pre class="prompt-preview">{{ cfg.system_prompt }}</pre>
          </div>
          <div style="display: flex; gap: 8px; margin-left: 16px; flex-shrink: 0;">
            <el-button size="small" @click="openEdit(cfg)">编辑</el-button>
            <el-button size="small" type="danger" @click="deleteConfig(cfg)">删除</el-button>
          </div>
        </div>
      </el-card>
    </div>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑提示词' : '新建提示词'" width="640px" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="名称" required>
          <el-input v-model="form.name" placeholder="例如: 贸易合规审查专家" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" placeholder="简要说明该提示词的用途" />
        </el-form-item>
        <el-form-item label="系统提示词" required>
          <el-input v-model="form.system_prompt" type="textarea" :rows="8" placeholder="输入系统提示词，用于指导 LLM 进行意图分析和任务规划..." />
        </el-form-item>
        <el-form-item>
          <el-checkbox v-model="form.is_default">设为默认（新建计划时自动选中）</el-checkbox>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveConfig" :loading="saving">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'

const configs = ref([])
const loading = ref(true)
const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref(null)
const form = ref({ name: '', description: '', system_prompt: '', is_default: false })

async function fetchConfigs() {
  loading.value = true
  try {
    const res = await fetch('/api/prompt-configs')
    if (res.ok) configs.value = await res.json()
  } catch { /* ignore */ }
  loading.value = false
}

function openCreate() {
  editingId.value = null
  form.value = { name: '', description: '', system_prompt: '', is_default: false }
  dialogVisible.value = true
}

function openEdit(cfg) {
  editingId.value = cfg.id
  form.value = { name: cfg.name, description: cfg.description || '', system_prompt: cfg.system_prompt, is_default: cfg.is_default }
  dialogVisible.value = true
}

async function saveConfig() {
  if (!form.value.name || !form.value.system_prompt) return
  saving.value = true
  try {
    const url = editingId.value ? `/api/prompt-configs/${editingId.value}` : '/api/prompt-configs'
    const method = editingId.value ? 'PUT' : 'POST'
    const res = await fetch(url, {
      method,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(form.value),
    })
    if (res.ok) {
      dialogVisible.value = false
      fetchConfigs()
    }
  } catch { /* ignore */ }
  saving.value = false
}

async function deleteConfig(cfg) {
  try {
    await fetch(`/api/prompt-configs/${cfg.id}`, { method: 'DELETE' })
    fetchConfigs()
  } catch { /* ignore */ }
}

onMounted(fetchConfigs)
</script>

<style scoped>
.loading-wrap { display: flex; align-items: center; justify-content: center; padding: 60px 0; }
.prompt-preview { margin: 0; padding: 8px 12px; background: #f5f7fa; border-radius: 6px; font-size: 12px; white-space: pre-wrap; word-break: break-all; max-height: 80px; overflow: auto; color: #606266; }
</style>
