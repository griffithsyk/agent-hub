<template>
  <div>
    <div style="margin-bottom: 24px;">
      <h2 style="margin: 0 0 4px;">结算管理</h2>
      <span style="color: var(--el-text-color-secondary); font-size: 13px;">平台佣金结算</span>
    </div>

    <el-row :gutter="16" style="margin-bottom: 24px;">
      <el-col :span="6">
        <el-card shadow="hover">
          <el-statistic title="佣金率" :value="config.commission_rate" suffix="%" />
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover">
          <el-statistic title="LLM 规划费" :value="config.llm_planning_fee / 100" :precision="2" suffix="元" />
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover">
          <el-statistic title="待结算" :value="pendingCount" />
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover">
          <el-statistic title="总扣费笔数" :value="dashboardStats.charge_count || 0" />
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="24" style="margin-bottom: 24px;">
      <el-col :span="12">
        <el-card shadow="hover">
          <template #header><span style="font-weight: 600;">平台配置</span></template>
          <el-form label-position="top" @submit.prevent="updateConfig">
            <el-form-item label="佣金率（%）">
              <el-input-number v-model="configForm.commissionRate" :min="0" :max="100" :step="1" style="width: 100%;" />
            </el-form-item>
            <el-form-item label="LLM 规划费（元）">
              <el-input-number v-model="configForm.llmFeeYuan" :min="0" :step="0.5" :precision="2" style="width: 100%;" />
            </el-form-item>
            <el-button type="primary" native-type="submit">保存配置</el-button>
          </el-form>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="hover">
          <template #header><span style="font-weight: 600;">执行结算</span></template>
          <el-form label-position="top" @submit.prevent="runSettlement">
            <el-form-item label="结算周期">
              <el-date-picker v-model="settlementPeriod" type="daterange" range-separator="至"
                start-placeholder="开始日期" end-placeholder="结束日期" value-format="YYYY-MM-DDTHH:mm:ssZ" style="width: 100%;" />
            </el-form-item>
            <el-button type="warning" native-type="submit" :disabled="!settlementPeriod">执行结算</el-button>
          </el-form>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="hover">
      <template #header><span style="font-weight: 600;">结算记录</span></template>
      <el-table :data="settlements" stripe style="width: 100%;">
        <el-table-column prop="settlement_id" label="结算 ID" width="260" show-overflow-tooltip />
        <el-table-column prop="merchant_account_id" label="商户" width="260" show-overflow-tooltip />
        <el-table-column prop="total_calls" label="调用次数" width="100" />
        <el-table-column label="总流水" width="120">
          <template #default="{ row }">{{ (row.gross_revenue / 100).toFixed(2) }} 元</template>
        </el-table-column>
        <el-table-column label="佣金率" width="80">
          <template #default="{ row }">{{ row.commission_rate }}%</template>
        </el-table-column>
        <el-table-column label="佣金" width="120">
          <template #default="{ row }">
            <span style="color: #e6a23c;">{{ (row.commission_amount / 100).toFixed(2) }} 元</span>
          </template>
        </el-table-column>
        <el-table-column label="应付商户" width="120">
          <template #default="{ row }">
            <span style="color: #67c23a; font-weight: 600;">{{ (row.net_payout / 100).toFixed(2) }} 元</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="row.status === 'PAID' ? 'success' : 'warning'" size="small">{{ row.status === 'PAID' ? '已付' : '待付' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button v-if="row.status === 'PENDING'" type="success" size="small" @click="paySettlement(row.settlement_id)">确认支付</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

const config = ref({ commission_rate: 10, llm_planning_fee: 100 })
const configForm = ref({ commissionRate: 10, llmFeeYuan: 1 })
const settlements = ref([])
const settlementPeriod = ref(null)
const dashboardStats = ref({})

const pendingCount = computed(() => settlements.value.filter(s => s.status === 'PENDING').length)

async function fetchConfig() {
  try {
    const res = await fetch('/api/billing/config')
    if (res.ok) {
      config.value = await res.json()
      configForm.value.commissionRate = config.value.commission_rate
      configForm.value.llmFeeYuan = config.value.llm_planning_fee / 100
    }
  } catch { /* keep previous */ }
}

async function fetchSettlements() {
  try {
    const res = await fetch('/api/billing/settlements')
    if (res.ok) settlements.value = await res.json()
  } catch { /* keep previous */ }
}

async function fetchDashboard() {
  try {
    const res = await fetch('/api/billing/dashboard')
    if (res.ok) dashboardStats.value = await res.json()
  } catch { /* keep previous */ }
}

async function updateConfig() {
  try {
    const res = await fetch('/api/billing/config', {
      method: 'PUT', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        commission_rate: configForm.value.commissionRate,
        llm_planning_fee: Math.round(configForm.value.llmFeeYuan * 100)
      })
    })
    if (!res.ok) { const err = await res.json(); throw new Error(err.error || '更新失败') }
    ElMessage.success('配置已更新')
    fetchConfig()
  } catch (e) { ElMessage.error(e.message) }
}

async function runSettlement() {
  if (!settlementPeriod.value || settlementPeriod.value.length < 2) {
    ElMessage.warning('请选择结算周期'); return
  }
  try {
    await ElMessageBox.confirm('确认执行结算？将汇总选定周期内的所有交易。', '确认', { type: 'warning' })
    const res = await fetch('/api/billing/settlements/run', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ period_start: settlementPeriod.value[0], period_end: settlementPeriod.value[1] })
    })
    if (!res.ok) { const err = await res.json(); throw new Error(err.error || '结算失败') }
    const data = await res.json()
    ElMessage.success(`结算完成，生成 ${data.settlement_count} 条记录`)
    fetchSettlements()
  } catch (e) { if (e !== 'cancel') ElMessage.error(e.message) }
}

async function paySettlement(id) {
  try {
    await ElMessageBox.confirm('确认支付该结算？', '确认支付', { type: 'warning' })
    const res = await fetch(`/api/billing/settlements/${id}/pay`, { method: 'POST' })
    if (!res.ok) { const err = await res.json(); throw new Error(err.error || '支付失败') }
    ElMessage.success('支付成功')
    fetchSettlements()
  } catch (e) { if (e !== 'cancel') ElMessage.error(e.message) }
}

onMounted(() => { fetchConfig(); fetchSettlements(); fetchDashboard() })
</script>
