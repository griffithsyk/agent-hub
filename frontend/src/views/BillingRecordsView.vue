<template>
  <div>
    <div style="margin-bottom: 24px;">
      <h2 style="margin: 0 0 4px;">账单明细</h2>
      <span style="color: var(--el-text-color-secondary); font-size: 13px;">交易记录查询</span>
    </div>

    <el-card shadow="hover" style="margin-bottom: 24px;">
      <div style="display: flex; gap: 12px; align-items: center; flex-wrap: wrap;">
        <el-select v-model="filter.accountId" placeholder="选择账户" clearable filterable style="width: 240px;" @change="fetchTransactions">
          <el-option v-for="acc in accounts" :key="acc.account_id" :label="acc.user_name" :value="acc.account_id" />
        </el-select>
        <el-select v-model="filter.type" placeholder="交易类型" clearable style="width: 140px;" @change="fetchTransactions">
          <el-option label="扣费" value="CHARGE" />
          <el-option label="充值" value="RECHARGE" />
          <el-option label="商户入账" value="MERCHANT_PAYOUT" />
        </el-select>
        <el-button type="primary" @click="fetchTransactions">查询</el-button>
      </div>
    </el-card>

    <el-card shadow="hover">
      <el-table :data="pagedTransactions" stripe style="width: 100%;">
        <el-table-column prop="transaction_id" label="交易 ID" width="260" show-overflow-tooltip />
        <el-table-column label="类型" width="100">
          <template #default="{ row }">
            <el-tag :type="typeTag(row.type)" size="small">{{ typeLabel(row.type) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="120">
          <template #default="{ row }">
            <span :style="{ color: row.amount >= 0 ? '#67c23a' : '#f56c6c', fontWeight: 600 }">
              {{ row.amount >= 0 ? '+' : '' }}{{ (row.amount / 100).toFixed(2) }} 元
            </span>
          </template>
        </el-table-column>
        <el-table-column label="余额(变动后)" width="120">
          <template #default="{ row }">
            <span>{{ (row.balance_after / 100).toFixed(2) }} 元</span>
          </template>
        </el-table-column>
        <el-table-column prop="plan_id" label="关联计划" width="260" show-overflow-tooltip />
        <el-table-column prop="description" label="描述" min-width="180" show-overflow-tooltip />
        <el-table-column prop="created_at" label="时间" width="180" />
      </el-table>
      <div style="display: flex; justify-content: center; margin-top: 16px;">
        <el-pagination
          v-model:current-page="currentPage"
          :page-size="pageSize"
          :total="transactions.length"
          layout="prev, pager, next, total"
        />
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'

const accounts = ref([])
const transactions = ref([])
const filter = ref({ accountId: '', type: '' })
const currentPage = ref(1)
const pageSize = 20

const pagedTransactions = computed(() => {
  const start = (currentPage.value - 1) * pageSize
  return transactions.value.slice(start, start + pageSize)
})

function typeLabel(type) {
  const map = { CHARGE: '扣费', RECHARGE: '充值', MERCHANT_PAYOUT: '商户入账', COMMISSION_IN: '佣金', REFUND: '退款' }
  return map[type] || type
}
function typeTag(type) {
  const map = { CHARGE: 'danger', RECHARGE: 'success', MERCHANT_PAYOUT: 'warning' }
  return map[type] || 'info'
}

async function fetchAccounts() {
  try {
    const res = await fetch('/api/billing/accounts')
    if (res.ok) accounts.value = await res.json()
  } catch { /* keep previous */ }
}

async function fetchTransactions() {
  if (!filter.value.accountId) {
    try {
      const res = await fetch('/api/billing/transactions')
      if (res.ok) transactions.value = await res.json()
    } catch { /* keep previous */ }
    return
  }
  try {
    let url = `/api/billing/transactions/account/${filter.value.accountId}`
    if (filter.value.type) url += `/type/${filter.value.type}`
    const res = await fetch(url)
    if (res.ok) transactions.value = await res.json()
  } catch { /* keep previous */ }
}

onMounted(() => { fetchAccounts(); fetchTransactions() })
</script>
