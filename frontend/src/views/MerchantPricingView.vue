<template>
  <div>
    <div style="margin-bottom: 24px;">
      <h2 style="margin: 0 0 4px;">定价管理</h2>
      <span style="color: var(--el-text-color-secondary); font-size: 13px;">商户设置智能体调用价格</span>
    </div>

    <el-card shadow="hover" style="margin-bottom: 24px;">
      <template #header><span style="font-weight: 600;">设置定价</span></template>
      <el-form label-position="top" @submit.prevent="setPricing" :inline="false" style="max-width: 600px;">
        <div style="display: flex; gap: 12px; flex-wrap: wrap;">
          <el-form-item label="商户账户" style="flex: 1; min-width: 200px;">
            <el-select v-model="pricingForm.merchantAccountId" placeholder="选择商户" filterable style="width: 100%;">
              <el-option v-for="acc in merchants" :key="acc.account_id"
                :label="acc.user_name + (acc.merchant_name ? ' (' + acc.merchant_name + ')' : '')"
                :value="acc.account_id" />
            </el-select>
          </el-form-item>
          <el-form-item label="智能体 ID" style="flex: 1; min-width: 200px;">
            <el-select v-model="pricingForm.agentId" placeholder="选择智能体" filterable style="width: 100%;">
              <el-option v-for="agent in agents" :key="agent.agent_id"
                :label="agent.name + ' (' + agent.agent_id + ')'"
                :value="agent.agent_id" />
            </el-select>
          </el-form-item>
          <el-form-item label="单次调用价格（元）" style="min-width: 160px;">
            <el-input-number v-model="pricingForm.priceYuan" :min="0.01" :step="0.1" :precision="2" />
          </el-form-item>
        </div>
        <el-button type="primary" native-type="submit" style="margin-top: 8px;">保存定价</el-button>
      </el-form>
    </el-card>

    <el-card shadow="hover">
      <template #header><span style="font-weight: 600;">当前生效定价</span></template>
      <el-table :data="pricingList" stripe style="width: 100%;">
        <el-table-column prop="pricing_id" label="定价 ID" width="260" show-overflow-tooltip />
        <el-table-column prop="agent_id" label="智能体 ID" width="180" />
        <el-table-column prop="merchant_account_id" label="商户账户 ID" width="260" show-overflow-tooltip />
        <el-table-column label="单次价格" width="120">
          <template #default="{ row }">
            <span style="font-weight: 600; color: #e6a23c;">{{ (row.per_call_price / 100).toFixed(2) }} 元</span>
          </template>
        </el-table-column>
        <el-table-column prop="effective_from" label="生效时间" width="180" />
        <el-table-column prop="effective_to" label="失效时间" width="180">
          <template #default="{ row }">
            <span v-if="row.effective_to">{{ row.effective_to }}</span>
            <el-tag v-else type="success" size="small">生效中</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'

const merchants = ref([])
const agents = ref([])
const pricingList = ref([])
const pricingForm = ref({ merchantAccountId: '', agentId: '', priceYuan: 1 })

async function fetchMerchants() {
  try {
    const res = await fetch('/api/billing/accounts')
    if (res.ok) {
      const all = await res.json()
      merchants.value = all.filter(a => a.role === 'MERCHANT')
    }
  } catch { /* keep previous */ }
}

async function fetchAgents() {
  try {
    const res = await fetch('/api/agent/capabilities')
    if (res.ok) { const data = await res.json(); agents.value = data.agents || [] }
  } catch { /* keep previous */ }
}

async function fetchPricing() {
  try {
    const res = await fetch('/api/billing/pricing')
    if (res.ok) pricingList.value = await res.json()
  } catch { /* keep previous */ }
}

async function setPricing() {
  if (!pricingForm.value.merchantAccountId || !pricingForm.value.agentId) {
    ElMessage.warning('请选择商户和智能体'); return
  }
  try {
    const priceFen = Math.round(pricingForm.value.priceYuan * 100)
    const res = await fetch('/api/billing/pricing', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        agent_id: pricingForm.value.agentId,
        merchant_account_id: pricingForm.value.merchantAccountId,
        per_call_price: priceFen
      })
    })
    if (!res.ok) { const err = await res.json(); throw new Error(err.error || '设置失败') }
    ElMessage.success('定价设置成功')
    fetchPricing()
  } catch (e) { ElMessage.error(e.message) }
}

onMounted(() => { fetchMerchants(); fetchAgents(); fetchPricing() })
</script>
