<template>
  <div>
    <div style="margin-bottom: 24px;">
      <h2 style="margin: 0 0 4px;">账户管理</h2>
      <span style="color: var(--el-text-color-secondary); font-size: 13px;">余额与充值</span>
    </div>

    <el-row :gutter="16" style="margin-bottom: 24px;">
      <el-col :span="8">
        <el-card shadow="hover">
          <el-statistic title="账户总数" :value="accounts.length" />
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover">
          <el-statistic title="商户数" :value="accounts.filter(a => a.role === 'MERCHANT').length" />
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover">
          <el-statistic title="平台总余额" :value="totalBalance / 100" :precision="2" suffix="元" />
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="24">
      <el-col :span="12">
        <el-card shadow="hover" style="margin-bottom: 24px;">
          <template #header><span style="font-weight: 600;">创建账户</span></template>
          <el-form label-position="top" @submit.prevent="createAccount">
            <el-form-item label="用户名" required>
              <el-input v-model="newAccount.userName" placeholder="输入账户名称" />
            </el-form-item>
            <el-form-item label="角色">
              <el-select v-model="newAccount.role" style="width: 100%;">
                <el-option label="用户" value="USER" />
                <el-option label="商户" value="MERCHANT" />
                <el-option label="管理员" value="ADMIN" />
              </el-select>
            </el-form-item>
            <el-form-item v-if="newAccount.role === 'MERCHANT'" label="商户名称">
              <el-input v-model="newAccount.merchantName" placeholder="输入商户名称" />
            </el-form-item>
            <el-button type="primary" native-type="submit">创建账户</el-button>
          </el-form>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="hover" style="margin-bottom: 24px;">
          <template #header><span style="font-weight: 600;">充值</span></template>
          <el-form label-position="top" @submit.prevent="doRecharge">
            <el-form-item label="选择账户" required>
              <el-select v-model="rechargeForm.accountId" placeholder="选择账户" style="width: 100%;" filterable>
                <el-option v-for="acc in accounts" :key="acc.account_id"
                  :label="acc.user_name + ' (' + acc.role + ') - ' + (acc.balance / 100).toFixed(2) + '元'"
                  :value="acc.account_id" />
              </el-select>
            </el-form-item>
            <el-form-item label="充值金额（元）" required>
              <el-input-number v-model="rechargeForm.amountYuan" :min="0.01" :step="10" :precision="2" style="width: 100%;" />
            </el-form-item>
            <el-button type="primary" native-type="submit" :disabled="!rechargeForm.accountId">充值</el-button>
          </el-form>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="hover">
      <template #header><span style="font-weight: 600;">账户列表</span></template>
      <el-table :data="accounts" stripe style="width: 100%;">
        <el-table-column prop="account_id" label="账户 ID" width="280" />
        <el-table-column prop="user_name" label="用户名" />
        <el-table-column prop="role" label="角色" width="100">
          <template #default="{ row }">
            <el-tag :type="row.role === 'ADMIN' ? 'danger' : row.role === 'MERCHANT' ? 'warning' : 'info'" size="small">{{ row.role }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="余额" width="120">
          <template #default="{ row }">
            <span style="font-weight: 600;">{{ (row.balance / 100).toFixed(2) }} 元</span>
          </template>
        </el-table-column>
        <el-table-column prop="merchant_name" label="商户名" />
        <el-table-column prop="status" label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'danger'" size="small">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="created_at" label="创建时间" width="180" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

const accounts = ref([])
const newAccount = ref({ userName: '', role: 'USER', merchantName: '' })
const rechargeForm = ref({ accountId: '', amountYuan: 100 })

const totalBalance = computed(() => accounts.value.reduce((sum, a) => sum + a.balance, 0))

async function fetchAccounts() {
  try {
    const res = await fetch('/api/billing/accounts')
    if (res.ok) accounts.value = await res.json()
  } catch { /* keep previous */ }
}

async function createAccount() {
  if (!newAccount.value.userName) { ElMessage.warning('请输入用户名'); return }
  try {
    const body = { user_name: newAccount.value.userName, role: newAccount.value.role }
    if (newAccount.value.role === 'MERCHANT') body.merchant_name = newAccount.value.merchantName
    const res = await fetch('/api/billing/accounts', {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body)
    })
    if (!res.ok) { const err = await res.json(); throw new Error(err.error || '创建失败') }
    ElMessage.success('账户创建成功')
    newAccount.value = { userName: '', role: 'USER', merchantName: '' }
    fetchAccounts()
  } catch (e) { ElMessage.error(e.message) }
}

async function doRecharge() {
  if (!rechargeForm.value.accountId) { ElMessage.warning('请选择账户'); return }
  const acc = accounts.value.find(a => a.account_id === rechargeForm.value.accountId)
  const amountStr = rechargeForm.value.amountYuan.toFixed(2)
  try {
    await ElMessageBox.confirm(
      `确认向 ${acc.user_name} 充值 ${amountStr} 元？`, '确认充值', { type: 'warning' })
    const amountFen = Math.round(rechargeForm.value.amountYuan * 100)
    const res = await fetch(`/api/billing/accounts/${rechargeForm.value.accountId}/recharge`, {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ amount_in_fen: amountFen })
    })
    if (!res.ok) { const err = await res.json(); throw new Error(err.error || '充值失败') }
    ElMessage.success(`充值成功: ${amountStr} 元`)
    fetchAccounts()
  } catch (e) { if (e !== 'cancel') ElMessage.error(e.message) }
}

onMounted(fetchAccounts)
</script>
