<template>
  <el-container class="app-container">
    <!-- 移动端顶栏 -->
    <div class="mobile-header">
      <el-button :icon="Expand" text @click="drawerVisible = true" />
      <h2 class="mobile-title">Agent Hub</h2>
      <el-tag :type="sseConnected ? 'success' : 'danger'" size="small" effect="dark" round>
        {{ sseConnected ? '已连接' : '已断开' }}
      </el-tag>
    </div>

    <!-- 桌面侧边栏 -->
    <el-aside width="220px" class="sidebar desktop-sidebar">
      <div class="logo-area">
        <el-icon :size="28" color="#409EFF"><Monitor /></el-icon>
        <div>
          <h2 class="logo-title">Agent Hub</h2>
          <span class="logo-sub">智能体编排平台</span>
        </div>
      </div>
      <el-menu
        :default-active="activeRoute"
        router
        background-color="transparent"
        text-color="#606266"
        active-text-color="#409EFF"
        class="sidebar-menu"
      >
        <el-menu-item index="/">
          <el-icon><DataBoard /></el-icon>
          <span>仪表盘</span>
        </el-menu-item>
        <el-menu-item index="/agent">
          <el-icon><List /></el-icon>
          <span>执行计划</span>
        </el-menu-item>
        <el-menu-item index="/agent/plan">
          <el-icon><CirclePlus /></el-icon>
          <span>新建计划</span>
        </el-menu-item>
        <el-menu-item index="/agent/capabilities">
          <el-icon><UserFilled /></el-icon>
          <span>商户智能体</span>
        </el-menu-item>
        <el-menu-item index="/capability-catalog">
          <el-icon><Menu /></el-icon>
          <span>能力目录</span>
        </el-menu-item>
        <el-menu-item index="/model-configs">
          <el-icon><Setting /></el-icon>
          <span>模型配置</span>
        </el-menu-item>
        <el-menu-item index="/prompt-configs">
          <el-icon><ChatDotRound /></el-icon>
          <span>提示词配置</span>
        </el-menu-item>
        <el-sub-menu index="/billing">
          <template #title>
            <el-icon><Wallet /></el-icon>
            <span>计费管理</span>
          </template>
          <el-menu-item index="/billing/account">账户管理</el-menu-item>
          <el-menu-item index="/billing/records">账单明细</el-menu-item>
          <el-menu-item index="/billing/pricing">定价管理</el-menu-item>
          <el-menu-item index="/billing/settlement">结算管理</el-menu-item>
        </el-sub-menu>
        <el-menu-item index="/dapr">
          <el-icon><Connection /></el-icon>
          <span>Dapr 状态</span>
        </el-menu-item>
      </el-menu>
      <div class="sidebar-footer">
        <el-tag :type="sseConnected ? 'success' : 'danger'" size="small" effect="dark" round>
          {{ sseConnected ? '已连接' : '已断开' }}
        </el-tag>
      </div>
    </el-aside>

    <!-- 移动端抽屉菜单 -->
    <el-drawer v-model="drawerVisible" direction="ltr" size="260px" :show-close="false" :with-header="false" class="mobile-drawer">
      <div class="logo-area">
        <el-icon :size="28" color="#409EFF"><Monitor /></el-icon>
        <div>
          <h2 class="logo-title">Agent Hub</h2>
          <span class="logo-sub">智能体编排平台</span>
        </div>
      </div>
      <el-menu
        :default-active="activeRoute"
        router
        background-color="transparent"
        text-color="#606266"
        active-text-color="#409EFF"
        class="sidebar-menu"
        @select="drawerVisible = false"
      >
        <el-menu-item index="/">
          <el-icon><DataBoard /></el-icon>
          <span>仪表盘</span>
        </el-menu-item>
        <el-menu-item index="/agent">
          <el-icon><List /></el-icon>
          <span>执行计划</span>
        </el-menu-item>
        <el-menu-item index="/agent/plan">
          <el-icon><CirclePlus /></el-icon>
          <span>新建计划</span>
        </el-menu-item>
        <el-menu-item index="/agent/capabilities">
          <el-icon><UserFilled /></el-icon>
          <span>商户智能体</span>
        </el-menu-item>
        <el-menu-item index="/capability-catalog">
          <el-icon><Menu /></el-icon>
          <span>能力目录</span>
        </el-menu-item>
        <el-menu-item index="/model-configs">
          <el-icon><Setting /></el-icon>
          <span>模型配置</span>
        </el-menu-item>
        <el-menu-item index="/prompt-configs">
          <el-icon><ChatDotRound /></el-icon>
          <span>提示词配置</span>
        </el-menu-item>
        <el-sub-menu index="/billing-mobile">
          <template #title>
            <el-icon><Wallet /></el-icon>
            <span>计费管理</span>
          </template>
          <el-menu-item index="/billing/account">账户管理</el-menu-item>
          <el-menu-item index="/billing/records">账单明细</el-menu-item>
          <el-menu-item index="/billing/pricing">定价管理</el-menu-item>
          <el-menu-item index="/billing/settlement">结算管理</el-menu-item>
        </el-sub-menu>
        <el-menu-item index="/dapr">
          <el-icon><Connection /></el-icon>
          <span>Dapr 状态</span>
        </el-menu-item>
      </el-menu>
    </el-drawer>

    <el-main class="main-content">
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRoute } from 'vue-router'
import { Expand } from '@element-plus/icons-vue'
import { useEventSource } from './composables/useEventSource.js'

const route = useRoute()
const sseConnected = ref(false)
const drawerVisible = ref(false)
const { connect, disconnect } = useEventSource()

const activeRoute = computed(() => route.path)

onMounted(() => {
  connect(() => { sseConnected.value = true }, () => { sseConnected.value = false })
})

onUnmounted(() => {
  disconnect()
})
</script>

<style scoped>
.app-container {
  min-height: 100vh;
}

/* 移动端顶栏 */
.mobile-header {
  display: none;
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  height: 52px;
  background: #ffffff;
  border-bottom: 1px solid #e4e7ed;
  z-index: 100;
  align-items: center;
  padding: 0 12px;
  justify-content: space-between;
}

.mobile-title {
  font-size: 16px;
  font-weight: 700;
  color: #303133;
  margin: 0;
}

/* 桌面侧边栏 */
.sidebar {
  background: #ffffff;
  display: flex;
  flex-direction: column;
  border-right: 1px solid #e4e7ed;
  overflow: hidden;
}

.logo-area {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 20px 16px 16px;
  border-bottom: 1px solid #f0f0f0;
}

.logo-title {
  font-size: 18px;
  font-weight: 700;
  color: #303133;
  margin: 0;
  line-height: 1.2;
}

.logo-sub {
  font-size: 11px;
  color: #909399;
}

.sidebar-menu {
  border-right: none;
  flex: 1;
}

.sidebar-menu .el-menu-item {
  margin: 4px 8px;
  border-radius: 8px;
}

.sidebar-menu .el-menu-item.is-active {
  background-color: rgba(64, 158, 255, 0.1) !important;
}

.sidebar-footer {
  padding: 16px;
  border-top: 1px solid #f0f0f0;
  text-align: center;
}

.main-content {
  background: #f2f3f5;
  min-height: 100vh;
  padding: 24px 32px;
}

/* 移动端抽屉样式 */
.mobile-drawer :deep(.el-drawer__body) {
  background: #ffffff;
  padding: 0;
}

/* 移动端适配 */
@media (max-width: 768px) {
  .mobile-header {
    display: flex;
  }

  .desktop-sidebar {
    display: none !important;
  }

  .main-content {
    padding: 64px 12px 24px;
  }
}
</style>

<style>
.sidebar-menu .el-sub-menu .el-sub-menu__title {
  margin: 4px 8px;
  border-radius: 8px;
}
</style>
