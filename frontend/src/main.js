import { createApp } from 'vue'
import { createRouter, createWebHistory } from 'vue-router'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import 'element-plus/theme-chalk/dark/css-vars.css'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'
import App from './App.vue'
import DashboardView from './views/DashboardView.vue'
import DaprStatusView from './views/DaprStatusView.vue'
import AgentPlansView from './views/AgentPlansView.vue'
import AgentPlanView from './views/AgentPlanView.vue'
import AgentCapabilitiesView from './views/AgentCapabilitiesView.vue'
import CapabilityCatalogView from './views/CapabilityCatalogView.vue'
import ModelConfigView from './views/ModelConfigView.vue'
import PromptConfigView from './views/PromptConfigView.vue'
import AccountView from './views/AccountView.vue'
import BillingRecordsView from './views/BillingRecordsView.vue'
import MerchantPricingView from './views/MerchantPricingView.vue'
import SettlementAdminView from './views/SettlementAdminView.vue'
import './assets/style.css'

const routes = [
  { path: '/', component: DashboardView },
  { path: '/dapr', component: DaprStatusView },
  { path: '/agent', component: AgentPlansView },
  { path: '/agent/plan', component: AgentPlanView },
  { path: '/agent/capabilities', component: AgentCapabilitiesView },
  { path: '/capability-catalog', component: CapabilityCatalogView },
  { path: '/model-configs', component: ModelConfigView },
  { path: '/prompt-configs', component: PromptConfigView },
  { path: '/billing/account', component: AccountView },
  { path: '/billing/records', component: BillingRecordsView },
  { path: '/billing/pricing', component: MerchantPricingView },
  { path: '/billing/settlement', component: SettlementAdminView }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

const app = createApp(App)

for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}

app.use(router)
app.use(ElementPlus, { locale: zhCn })
app.mount('#app')
