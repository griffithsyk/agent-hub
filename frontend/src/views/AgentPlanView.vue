<template>
  <div>
    <div style="margin-bottom: 24px;">
      <h2 style="margin: 0 0 4px;">{{ viewMode ? '计划详情' : '新建计划' }}</h2>
      <span style="color: var(--el-text-color-secondary); font-size: 13px;">{{ viewMode ? '查看执行计划的详细信息' : '提交意图，生成并执行任务计划' }}</span>
    </div>

    <template v-if="viewMode">
      <div v-if="submitting" class="loading-wrap">
        <el-icon class="is-loading" :size="28" color="#409EFF"><Loading /></el-icon>
        <span style="color: #909399; font-size: 13px;">加载中...</span>
      </div>
      <el-alert v-else-if="submitError" :title="submitError" type="error" show-icon :closable="false" style="margin-bottom: 16px;" />
    </template>

    <template v-if="!viewMode">
    <el-card shadow="hover" style="margin-bottom: 24px;">
      <el-form label-position="top" @submit.prevent="submitPlan">
        <el-form-item label="意图描述" required>
          <el-input v-model="intent" type="textarea" :rows="3" placeholder="描述你希望智能体完成的目标..." />
        </el-form-item>

        <div style="display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px;">
          <span style="font-size: 13px; font-weight: 600; color: #909399;">上下文参数</span>
          <el-button size="small" @click="addContextField">+ 添加字段</el-button>
        </div>
        <div v-for="(field, index) in contextFields" :key="index" class="context-field-row">
          <el-input v-model="field.key" placeholder="键名" class="context-key-input" />
          <el-input v-model="field.value" placeholder="值" />
          <el-button type="danger" size="small" @click="removeContextField(index)" :icon="Delete" circle />
        </div>

        <el-form-item v-if="modelConfigs.length > 0" label="LLM 模型配置">
          <el-select v-model="selectedModelConfigId" placeholder="选择模型配置" clearable style="width: 100%;">
            <el-option
              v-for="cfg in modelConfigs"
              :key="cfg.id"
              :label="cfg.name + ' (' + cfg.provider + ' - ' + cfg.model_name + ')' + (cfg.is_default ? ' ★' : '')"
              :value="cfg.id"
            />
          </el-select>
        </el-form-item>

        <el-form-item v-if="promptConfigs.length > 0" label="系统提示词">
          <el-select v-model="selectedPromptConfigId" placeholder="使用默认提示词" clearable style="width: 100%;">
            <el-option
              v-for="cfg in promptConfigs"
              :key="cfg.id"
              :label="cfg.name + (cfg.is_default ? ' (默认)' : '')"
              :value="cfg.id"
            />
          </el-select>
        </el-form-item>

        <el-button type="primary" :loading="submitting" native-type="submit" style="margin-top: 12px;">
          {{ submitting ? '提交中...' : '生成计划' }}
        </el-button>
      </el-form>
    </el-card>

    <el-alert v-if="submitError" :title="submitError" type="error" show-icon :closable="false" style="margin-bottom: 16px;" />
    </template>

    <template v-if="plan">
      <div class="plan-header">
        <div style="display: flex; align-items: center; gap: 12px;">
          <h3 style="margin: 0;">执行计划</h3>
          <el-tag :type="planStatusType" effect="dark">{{ plan.status }}</el-tag>
        </div>
        <span style="color: #909399; font-size: 12px;">计划 ID: {{ plan.plan_id }}</span>
      </div>

      <!-- PLANNING/CONVERSING 状态: 对话式交互 -->
      <div v-if="plan.status === 'PLANNING' || plan.status === 'CONVERSING'" class="conversation-section">
        <el-card v-if="plan.status === 'PLANNING'" shadow="hover" style="margin-bottom: 16px;">
          <div class="planning-step">
            <el-icon class="is-loading" :size="20" color="#409EFF"><Loading /></el-icon>
            <span style="font-weight: 600;">LLM 正在分析意图...</span>
          </div>
        </el-card>

        <template v-if="plan.messages && plan.messages.length > 0">
          <div class="chat-panel">
            <!-- Chat Header -->
            <div class="chat-panel-header">
              <div class="chat-panel-title">
                <el-icon :size="18" color="#409EFF"><ChatDotRound /></el-icon>
                <span>智能助手对话</span>
              </div>
              <el-tag v-if="plan.llm_model" size="small" type="info" effect="plain" round>{{ plan.llm_model }}</el-tag>
            </div>

            <!-- Chat Messages -->
            <div ref="chatContainerRef" class="chat-messages-container">
              <!-- User Intent Card -->
              <div class="chat-intent-card">
                <div class="chat-intent-label">你的需求</div>
                <div class="chat-intent-text">{{ plan.user_intent || intent }}</div>
              </div>

              <!-- Message Bubbles -->
              <div v-for="(msg, i) in plan.messages" :key="i" :class="['chat-msg-row', 'chat-msg-' + msg.role]">
                <div v-if="msg.role === 'assistant'" class="chat-avatar chat-avatar-assistant">
                  <el-icon :size="16"><Monitor /></el-icon>
                </div>
                <div :class="['chat-bubble', 'chat-bubble-' + msg.role]">
                  <div v-if="msg.role === 'system'" class="chat-bubble-system-icon">
                    <el-icon :size="12"><WarningFilled /></el-icon>
                  </div>
                  <div v-if="msg.content" class="chat-bubble-content">{{ msg.content }}</div>
                  <!-- File attachments in message -->
                  <div v-if="getMsgAttachments(i).length > 0" class="chat-attachments">
                    <div v-for="att in getMsgAttachments(i)" :key="att.file_id" class="chat-attachment-item">
                      <a v-if="isImageFile(att.extension)" :href="att.url" target="_blank" class="chat-attachment-image">
                        <img :src="att.url" :alt="att.original_name" />
                      </a>
                      <a v-else :href="att.url" target="_blank" class="chat-attachment-file">
                        <el-icon :size="16"><Document /></el-icon>
                        <span class="chat-attachment-name">{{ att.original_name }}</span>
                        <span class="chat-attachment-size">{{ formatFileSize(att.size) }}</span>
                      </a>
                    </div>
                  </div>
                  <div class="chat-bubble-time">{{ formatMsgTime(msg.timestamp) }}</div>
                </div>
                <div v-if="msg.role === 'user'" class="chat-avatar chat-avatar-user">
                  <el-icon :size="16"><User /></el-icon>
                </div>
              </div>

              <!-- Thinking indicator -->
              <div v-if="plan.llm_processing || chatSending" class="chat-msg-row chat-msg-assistant">
                <div class="chat-avatar chat-avatar-assistant">
                  <el-icon :size="16"><Monitor /></el-icon>
                </div>
                <div class="chat-bubble chat-bubble-assistant">
                  <div class="chat-typing-indicator">
                    <span></span><span></span><span></span>
                  </div>
                </div>
              </div>
            </div>

            <!-- Chat Input -->
            <div v-if="plan.status === 'CONVERSING' && !chatSending && !plan.llm_processing" class="chat-input-area">
              <!-- Pending attachments bar -->
              <div v-if="pendingFiles.length > 0" class="pending-files-bar">
                <div v-for="(f, idx) in pendingFiles" :key="f.file_id" class="pending-file-chip">
                  <el-icon :size="14"><Document /></el-icon>
                  <span class="pending-file-name">{{ f.original_name }}</span>
                  <span class="pending-file-size">{{ formatFileSize(f.size) }}</span>
                  <el-icon :size="12" class="pending-file-remove" @click="removePendingFile(idx)"><Close /></el-icon>
                </div>
              </div>
              <div class="chat-input-row">
                <input ref="fileInputRef" type="file" multiple style="display:none" @change="handleFileSelect" />
                <el-button :icon="Upload" circle size="small" @click="triggerFileUpload" :loading="uploadingFile" title="上传文件" />
                <el-input
                  v-model="chatInput"
                  type="textarea"
                  :autosize="{ minRows: 1, maxRows: 4 }"
                  placeholder="输入回复继续对话..."
                  @keydown.enter.exact.prevent="sendChat"
                  :disabled="chatSending"
                  resize="none"
                />
                <el-button type="primary" :icon="Promotion" circle @click="sendChat" :loading="chatSending" :disabled="!chatInput.trim() && pendingFiles.length === 0" />
              </div>
            </div>
            <div v-else-if="plan.status === 'CONVERSING'" class="chat-input-area chat-input-disabled">
              <div class="chat-waiting-hint">
                <el-icon class="is-loading" :size="14" color="#409EFF"><Loading /></el-icon>
                <span>助手正在思考，请稍候...</span>
              </div>
            </div>
          </div>
        </template>
      </div>

      <!-- PENDING_CONFIRMATION: 展示分析结果 + 确认按钮 -->
      <template v-if="plan.status === 'PENDING_CONFIRMATION'">
        <el-card shadow="hover" style="margin-bottom: 16px;">
          <div style="font-size: 12px; font-weight: 600; color: #909399; margin-bottom: 6px;">用户意图</div>
          <div style="font-size: 14px; line-height: 1.6;">{{ plan.user_intent || intent }}</div>
        </el-card>

        <el-card v-if="plan.intent_analysis" shadow="hover" style="margin-bottom: 16px;">
          <template #header>
            <span style="font-weight: 600;">意图分析</span>
          </template>
          <div style="font-size: 14px; line-height: 1.8; color: #303133;">{{ plan.intent_analysis }}</div>
        </el-card>

        <el-card v-if="plan.agent_selection_reasoning && Object.keys(plan.agent_selection_reasoning).length > 0" shadow="hover" style="margin-bottom: 16px;">
          <template #header>
            <div style="display: flex; justify-content: space-between; align-items: center;">
              <span style="font-weight: 600;">智能体选择依据</span>
              <el-tag v-if="plan.llm_model" size="small" type="info" effect="plain">{{ plan.llm_model }}</el-tag>
            </div>
          </template>
          <el-table :data="agentReasoningList" size="small" :header-cell-style="{ background: '#fafafa', color: '#606266' }">
            <el-table-column label="智能体能力" min-width="140">
              <template #default="{ row }">
                <span style="font-weight: 500;">{{ row.capability }}</span>
              </template>
            </el-table-column>
            <el-table-column label="选择理由" min-width="300">
              <template #default="{ row }">
                <span>{{ row.reason }}</span>
              </template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-card v-if="plan.tasks && plan.tasks.length > 0" shadow="hover" style="margin-bottom: 16px;">
          <template #header>
            <span style="font-weight: 600;">执行步骤预览</span>
          </template>
          <div v-for="(task, index) in plan.tasks" :key="task.task_id" class="confirm-task-item">
            <div style="display: flex; align-items: center; gap: 8px;">
              <span style="font-family: monospace; font-size: 12px; font-weight: 700; color: #409EFF;">{{ task.task_id }}</span>
              <span style="font-size: 13px;">{{ task.capability }}</span>
            </div>
            <div v-if="task.depends_on && task.depends_on.length > 0" style="font-size: 11px; color: #909399;">
              依赖: {{ task.depends_on.join(', ') }}
            </div>
          </div>
        </el-card>

        <div class="confirm-actions">
          <el-button type="primary" size="large" @click="confirmPlan" :loading="confirming">
            确认并收集材料
          </el-button>
          <el-button size="large" @click="rejectPlan">
            取消
          </el-button>
        </div>
      </template>

      <!-- COLLECTING: 材料收集表单 -->
      <template v-if="plan.status === 'COLLECTING'">
        <el-card shadow="hover" style="margin-bottom: 16px;">
          <div style="font-size: 12px; font-weight: 600; color: #909399; margin-bottom: 6px;">用户意图</div>
          <div style="font-size: 14px; line-height: 1.6;">{{ plan.user_intent || intent }}</div>
        </el-card>

        <el-card v-if="plan.agent_selection_reasoning && Object.keys(plan.agent_selection_reasoning).length > 0" shadow="hover" style="margin-bottom: 16px;">
          <template #header><span style="font-weight: 600;">已确认的智能体</span></template>
          <el-table :data="agentReasoningList" size="small" :header-cell-style="{ background: '#fafafa', color: '#606266' }">
            <el-table-column label="智能体能力" min-width="140">
              <template #default="{ row }"><span style="font-weight: 500;">{{ row.capability }}</span></template>
            </el-table-column>
            <el-table-column label="选择理由" min-width="300">
              <template #default="{ row }"><span>{{ row.reason }}</span></template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="hover" style="margin-bottom: 16px;">
          <template #header>
            <div style="display: flex; justify-content: space-between; align-items: center;">
              <span style="font-weight: 600;">补充材料</span>
              <el-tag size="small" type="warning">请填写以下信息</el-tag>
            </div>
          </template>
          <el-form :model="collectForm" label-width="140px" label-position="top" size="default">
            <el-form-item v-for="field in collectFields" :key="field.key" :label="field.label" :required="field.required">
              <el-input v-model="collectForm[field.key]" :placeholder="field.required ? '必填' : '选填'" />
            </el-form-item>
            <el-form-item label="补充文件">
              <div class="collect-upload-area">
                <input ref="collectFileInputRef" type="file" multiple style="display:none" @change="handleCollectFileSelect" />
                <el-button @click="collectFileInputRef?.click()" :icon="Upload" :loading="uploadingFile">上传文件</el-button>
                <div v-if="collectFiles.length > 0" class="collect-files-list">
                  <div v-for="(f, idx) in collectFiles" :key="f.file_id" class="collect-file-item">
                    <el-icon :size="14"><Document /></el-icon>
                    <span>{{ f.original_name }}</span>
                    <span style="color: #909399; font-size: 11px;">{{ formatFileSize(f.size) }}</span>
                    <el-icon :size="12" style="cursor: pointer; color: #f56c6c;" @click="collectFiles.splice(idx, 1)"><Close /></el-icon>
                  </div>
                </div>
              </div>
            </el-form-item>
          </el-form>
        </el-card>

        <div class="confirm-actions">
          <el-button type="primary" size="large" @click="submitCollectAndExecute" :loading="submittingCollect">
            提交材料并执行
          </el-button>
          <el-button size="large" @click="rejectPlan">
            取消
          </el-button>
        </div>
      </template>

      <!-- AWAITING_USER_INPUT: 执行中子智能体需要补充信息 或 任务失败交互 -->
      <template v-if="plan.status === 'AWAITING_USER_INPUT'">
        <!-- Task failed interactive card -->
        <el-card v-if="isFailedInteraction" shadow="hover" style="margin-bottom: 16px; border-left: 4px solid #f56c6c;">
          <template #header>
            <div style="display: flex; justify-content: space-between; align-items: center;">
              <div style="display: flex; align-items: center; gap: 8px;">
                <el-icon :size="18" color="#f56c6c"><CircleCloseFilled /></el-icon>
                <span style="font-weight: 600;">任务执行失败</span>
              </div>
              <el-tag type="danger" effect="dark" size="small">需要处理</el-tag>
            </div>
          </template>

          <div v-if="awaitingTask" style="margin-bottom: 16px;">
            <div style="font-size: 14px; color: #606266; margin-bottom: 8px;">
              任务「<strong>{{ awaitingTask.capability }}</strong>」执行失败
              <span v-if="awaitingTask.retry_count > 0" style="color: #909399;">（已重试 {{ awaitingTask.retry_count }} 次）</span>
            </div>
            <el-alert v-if="awaitingTask.error_msg" :title="awaitingTask.error_msg" type="error" show-icon :closable="false" style="margin-bottom: 12px;" />
          </div>

          <el-alert type="info" show-icon :closable="false" style="margin-bottom: 16px;">
            <template #title>
              您可以补充材料或信息后重试，也可以跳过此任务继续执行后续步骤。
            </template>
          </el-alert>

          <el-form label-position="top" size="default">
            <el-form-item label="补充信息（选填）">
              <el-input v-model="infoFreeText" type="textarea" :rows="3" placeholder="提供补充材料说明、纠正信息等..." />
            </el-form-item>
          </el-form>

          <div style="display: flex; gap: 12px; margin-top: 16px;">
            <el-button type="primary" @click="submitInfoAnswers" :loading="submittingInfo">
              补充信息并重试
            </el-button>
            <el-button type="warning" @click="submitCancelAction('skip')" :loading="submittingInfo">
              跳过此任务
            </el-button>
            <el-button type="danger" @click="submitCancelAction('cancel')" :loading="submittingInfo">
              取消计划
            </el-button>
          </div>
        </el-card>

        <!-- Needs info card (original) -->
        <el-card v-else shadow="hover" style="margin-bottom: 16px; border-left: 4px solid #e6a23c;">
          <template #header>
            <div style="display: flex; justify-content: space-between; align-items: center;">
              <div style="display: flex; align-items: center; gap: 8px;">
                <el-icon :size="18" color="#e6a23c"><WarningFilled /></el-icon>
                <span style="font-weight: 600;">执行中需要补充信息</span>
              </div>
              <el-tag type="warning" effect="dark" size="small">等待输入</el-tag>
            </div>
          </template>

          <div v-if="awaitingTask" style="margin-bottom: 16px;">
            <div style="font-size: 14px; color: #606266; margin-bottom: 8px;">
              任务「<strong>{{ awaitingTask.capability }}</strong>」在执行过程中需要额外信息（第 {{ awaitingTask.retry_count + 1 }} 次交互）
            </div>
            <div v-if="awaitingTask.error_msg" style="font-size: 12px; color: #f56c6c; margin-bottom: 8px;">
              {{ awaitingTask.error_msg }}
            </div>
          </div>

          <el-alert v-if="awaitingConversationalText" :title="awaitingConversationalText" type="info" show-icon :closable="false" style="margin-bottom: 16px;" />

          <el-form v-if="awaitingQuestions.length > 0" :model="infoForm" label-position="top" size="default">
            <el-form-item
              v-for="q in awaitingQuestions"
              :key="q.field"
              :label="q.question"
              :required="q.required"
            >
              <div v-if="q.reason" style="font-size: 12px; color: #909399; margin-bottom: 4px;">
                原因：{{ q.reason }}
              </div>
              <el-input
                v-if="q.input_type === 'text' || !q.input_type"
                v-model="infoForm[q.field]"
                :placeholder="q.required ? '必填' : '选填'"
              />
              <div v-else-if="q.input_type === 'file'" class="info-file-upload">
                <input :ref="el => { if (el) infoFileInputRefs[q.field] = el }" type="file" style="display:none" @change="handleInfoFileSelect(q.field, $event)" />
                <el-button @click="infoFileInputRefs[q.field]?.click()" :icon="Upload" size="small">选择文件</el-button>
                <span v-if="infoForm[q.field]" style="font-size: 12px; color: #67c23a; margin-left: 8px;">已上传</span>
              </div>
            </el-form-item>
          </el-form>

          <el-form v-else label-position="top" size="default">
            <el-form-item label="请提供所需信息">
              <el-input v-model="infoFreeText" type="textarea" :rows="3" placeholder="请输入相关信息..." />
            </el-form-item>
          </el-form>

          <div style="margin-top: 16px;">
            <el-button type="primary" @click="submitInfoAnswers" :loading="submittingInfo">
              提交信息并继续执行
            </el-button>
          </div>
        </el-card>

        <!-- Show task progress during AWAITING_USER_INPUT -->
        <el-card v-if="plan.tasks && plan.tasks.length > 0" shadow="hover" style="margin-bottom: 16px;">
          <template #header>
            <div style="display: flex; justify-content: space-between; align-items: center;">
              <span style="font-weight: 600;">执行进度</span>
              <span style="font-size: 12px; color: #909399;">{{ taskProgressText }}</span>
            </div>
          </template>
          <el-progress :percentage="taskProgressPct" :stroke-width="8" />
        </el-card>
      </template>

      <!-- EXECUTING / COMPLETED / FAILED: 展示完整信息 -->
      <template v-if="plan.status !== 'PLANNING' && plan.status !== 'PENDING_CONFIRMATION' && plan.status !== 'CONVERSING' && plan.status !== 'COLLECTING' && plan.status !== 'AWAITING_USER_INPUT'">
        <el-card shadow="hover" style="margin-bottom: 16px;">
          <div style="font-size: 12px; font-weight: 600; color: #909399; margin-bottom: 6px;">用户意图</div>
          <div style="font-size: 14px; line-height: 1.6;">{{ plan.user_intent || intent }}</div>
        </el-card>

        <!-- 对话历史回顾 -->
        <el-card v-if="plan.messages && plan.messages.length > 0" shadow="hover" style="margin-bottom: 16px;">
          <template #header>
            <span style="font-weight: 600;">需求确认对话</span>
          </template>
          <div class="chat-messages" style="max-height: 300px;">
            <div v-for="(msg, i) in plan.messages" :key="i" :class="'chat-bubble chat-' + msg.role">
              <div class="chat-role">{{ msg.role === 'user' ? '你' : msg.role === 'system' ? '系统' : '助手' }}</div>
              <div class="chat-text">{{ msg.content }}</div>
            </div>
          </div>
        </el-card>

        <el-card v-if="plan.intent_analysis" shadow="hover" style="margin-bottom: 16px;">
          <template #header>
            <span style="font-weight: 600;">意图分析</span>
          </template>
          <div style="font-size: 14px; line-height: 1.8; color: #303133;">{{ plan.intent_analysis }}</div>
        </el-card>

        <el-card v-if="plan.agent_selection_reasoning && Object.keys(plan.agent_selection_reasoning).length > 0" shadow="hover" style="margin-bottom: 16px;">
          <template #header>
            <div style="display: flex; justify-content: space-between; align-items: center;">
              <span style="font-weight: 600;">智能体选择依据</span>
              <el-tag v-if="plan.llm_model" size="small" type="info" effect="plain">{{ plan.llm_model }}</el-tag>
            </div>
          </template>
          <el-table :data="agentReasoningList" size="small" :header-cell-style="{ background: '#fafafa', color: '#606266' }">
            <el-table-column label="智能体能力" min-width="140">
              <template #default="{ row }">
                <span style="font-weight: 500;">{{ row.capability }}</span>
              </template>
            </el-table-column>
            <el-table-column label="选择理由" min-width="300">
              <template #default="{ row }">
                <span>{{ row.reason }}</span>
              </template>
            </el-table-column>
          </el-table>
        </el-card>

        <!-- 执行进度概览 -->
        <el-card v-if="plan.tasks && plan.tasks.length > 0" shadow="hover" style="margin-bottom: 16px;">
          <template #header>
            <div style="display: flex; justify-content: space-between; align-items: center;">
              <span style="font-weight: 600;">执行进度</span>
              <span style="font-size: 12px; color: #909399;">
                {{ taskProgressText }}
              </span>
            </div>
          </template>
          <el-progress :percentage="taskProgressPct" :status="plan.status === 'FAILED' ? 'exception' : plan.status === 'COMPLETED' ? 'success' : ''" :stroke-width="8" />
        </el-card>

        <el-card v-if="plan.llm_raw_response" shadow="hover" style="margin-bottom: 16px;">
          <el-collapse>
            <el-collapse-item title="LLM 原始响应" name="raw">
              <pre class="llm-response-block">{{ plan.llm_raw_response }}</pre>
            </el-collapse-item>
          </el-collapse>
        </el-card>
      </template>

      <!-- FAILED 状态 -->
      <el-alert v-if="plan.status === 'FAILED' && plan.error_msg" :title="plan.error_msg" type="error" show-icon :closable="false" style="margin-bottom: 16px;" />

      <!-- 重新规划按钮 -->
      <div v-if="plan.status === 'FAILED' || plan.status === 'CANCELLED'" style="margin-bottom: 24px;">
        <el-button type="primary" @click="rePlan">重新规划</el-button>
      </div>

      <!-- 任务流 -->
      <div v-if="plan.tasks && plan.tasks.length > 0" class="task-flow">
        <div v-for="(task, index) in plan.tasks" :key="task.task_id" class="task-node-wrapper">
          <el-card shadow="hover" :class="'task-status-' + (task.status || 'PENDING').toLowerCase()" class="task-card">
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px;">
              <span style="font-family: monospace; font-size: 13px; font-weight: 700;">{{ task.task_id }}</span>
              <el-tag :type="taskStatusType(task.status)" size="small">{{ task.status || 'PENDING' }}</el-tag>
            </div>
            <div style="font-size: 14px; color: #606266; margin-bottom: 6px;">{{ task.capability }}</div>
            <div v-if="getAgentReason(task.capability)" style="font-size: 12px; color: #409EFF; margin-bottom: 6px; padding: 4px 8px; background: #ecf5ff; border-radius: 4px;">
              {{ getAgentReason(task.capability) }}
            </div>
            <div v-if="task.assigned_agent_id" style="font-size: 12px;">
              <el-text type="info" size="small">智能体:</el-text> {{ task.assigned_agent_id }}
            </div>
            <div v-if="task.depends_on && task.depends_on.length > 0" style="font-size: 11px; color: #909399; margin-top: 6px;">
              依赖: {{ task.depends_on.join(', ') }}
            </div>
            <div style="font-size: 11px; color: #909399; margin-top: 4px;">
              <span v-if="task.created_at">{{ formatTaskTime(task.created_at) }} 开始</span>
              <span v-if="task.completed_at"> → {{ formatTaskTime(task.completed_at) }} 完成</span>
              <span v-if="task.created_at && task.completed_at" style="color: #606266; font-weight: 500;">
                （{{ calcDuration(task.created_at, task.completed_at) }}）
              </span>
            </div>
            <div v-if="task.output" style="margin-top: 8px; padding-top: 8px; border-top: 1px solid #f0f0f0; max-height: 120px; overflow: auto;">
              <pre style="margin: 0; font-size: 11px; white-space: pre-wrap;">{{ JSON.stringify(task.output, null, 2) }}</pre>
            </div>
            <div v-if="task.error_msg" style="margin-top: 6px; color: #f56c6c; font-size: 12px;">{{ task.error_msg }}</div>
          </el-card>
          <div v-if="index < plan.tasks.length - 1" class="task-arrow">
            <el-icon color="#909399"><ArrowDown /></el-icon>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, nextTick, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Delete, Promotion, ChatDotRound, Monitor, User, WarningFilled, Upload, Document, Picture, Close, CircleCloseFilled } from '@element-plus/icons-vue'

const route = useRoute()

const intent = ref('')
const contextFields = ref([])
const submitting = ref(false)
const submitError = ref(null)
const plan = ref(null)
const refreshCountdown = ref(3)
const viewMode = computed(() => !!route.query.id)
const modelConfigs = ref([])
const selectedModelConfigId = ref('')
const promptConfigs = ref([])
const selectedPromptConfigId = ref('')
const confirming = ref(false)
const chatInput = ref('')
const chatSending = ref(false)
const submittingCollect = ref(false)
const collectForm = ref({})
const capabilityCatalog = ref([])
const chatContainerRef = ref(null)
const fileInputRef = ref(null)
const pendingFiles = ref([])
const uploadingFile = ref(false)
const collectFileInputRef = ref(null)
const collectFiles = ref([])
const submittingInfo = ref(false)
const infoForm = ref({})
const infoFreeText = ref('')
const infoFileInputRefs = ref({})

const selectedModelLabel = computed(() => {
  const cfg = modelConfigs.value.find(c => c.id === selectedModelConfigId.value)
  return cfg ? cfg.model_name : ''
})

const agentReasoningList = computed(() => {
  const reasoning = plan.value?.agent_selection_reasoning
  if (!reasoning) return []
  return Object.entries(reasoning).map(([capability, reason]) => ({ capability, reason }))
})

const collectFields = computed(() => {
  if (!plan.value?.tasks) return []
  const capabilities = [...new Set(plan.value.tasks.map(t => t.capability))]
  const fields = []
  const seen = new Set()
  for (const cap of capabilities) {
    const catalog = capabilityCatalog.value.find(c => c.code === cap)
    if (!catalog?.input_schema) continue
    let schema
    try { schema = JSON.parse(catalog.input_schema) } catch { continue }
    for (const [key, desc] of Object.entries(schema)) {
      if (seen.has(key)) continue
      seen.add(key)
      const required = String(desc).includes('required')
      const label = String(desc).replace(/\(required\)\s*-\s*/i, '').replace(/\(optional\)\s*-\s*/i, '').replace(/^string\s+/, '').replace(/^array<\w+>\s+/, '') || key
      fields.push({ key, label: `${label} (${key})`, required })
    }
  }
  return fields
})

const awaitingTask = computed(() => {
  if (plan.value?.status !== 'AWAITING_USER_INPUT') return null
  const taskId = plan.value.awaiting_task_id
  return plan.value.tasks?.find(t => t.task_id === taskId)
})

const awaitingQuestions = computed(() => {
  return awaitingTask.value?.questions || []
})

const awaitingConversationalText = computed(() => {
  if (!awaitingTask.value) return ''
  const questions = awaitingTask.value.questions
  if (!questions || questions.length === 0) return ''
  let text = `任务「${awaitingTask.value.capability}」需要以下额外信息：\n`
  for (const q of questions) {
    text += `• ${q.question}`
    if (q.reason) text += `（${q.reason}）`
    text += '\n'
  }
  return text.trim()
})

const isFailedInteraction = computed(() => {
  if (!awaitingTask.value) return false
  return awaitingTask.value.status === 'FAILED' || (awaitingTask.value.error_msg && !awaitingTask.value.questions)
})

const taskProgressPct = computed(() => {
  const tasks = plan.value?.tasks
  if (!tasks || tasks.length === 0) return 0
  const done = tasks.filter(t => t.status === 'SUCCESS' || t.status === 'FAILED' || t.status === 'COMPLETED').length
  return Math.round(done / tasks.length * 100)
})

const taskProgressText = computed(() => {
  const tasks = plan.value?.tasks
  if (!tasks || tasks.length === 0) return ''
  const success = tasks.filter(t => t.status === 'SUCCESS' || t.status === 'COMPLETED').length
  const failed = tasks.filter(t => t.status === 'FAILED').length
  const running = tasks.filter(t => t.status === 'RUNNING' || t.status === 'DISPATCHED').length
  const pending = tasks.filter(t => t.status === 'PENDING' || !t.status).length
  const waitingInfo = tasks.filter(t => t.status === 'NEEDS_INFO').length
  const parts = []
  if (success) parts.push('成功 ' + success)
  if (failed) parts.push('失败 ' + failed)
  if (running) parts.push('运行中 ' + running)
  if (waitingInfo) parts.push('等待输入 ' + waitingInfo)
  if (pending) parts.push('待执行 ' + pending)
  return parts.join(' / ') + '  (共 ' + tasks.length + ' 个)'
})

let refreshTimer = null
let countdownTimer = null
let eventSource = null

const planStatusType = computed(() => {
  const status = plan.value?.status
  if (status === 'COMPLETED' || status === 'SUCCESS') return 'success'
  if (status === 'FAILED') return 'danger'
  if (status === 'CANCELLED') return 'info'
  if (status === 'EXECUTING' || status === 'PLANNING' || status === 'CONVERSING' || status === 'AWAITING_USER_INPUT') return 'warning'
  if (status === 'PENDING_CONFIRMATION') return ''
  if (status === 'COLLECTING') return 'warning'
  return 'info'
})

function addContextField() { contextFields.value.push({ key: '', value: '' }) }
function removeContextField(index) { contextFields.value.splice(index, 1) }

function buildContext() {
  const ctx = {}
  for (const field of contextFields.value) {
    if (field.key && field.value) ctx[field.key] = field.value
  }
  return ctx
}

function taskStatusType(status) {
  const normalized = (status || 'PENDING').toUpperCase()
  if (normalized === 'SUCCESS' || normalized === 'COMPLETED') return 'success'
  if (normalized === 'FAILED') return 'danger'
  if (normalized === 'RUNNING' || normalized === 'DISPATCHED') return 'warning'
  return 'info'
}

function getAgentReason(capability) {
  return plan.value?.agent_selection_reasoning?.[capability] || ''
}

function rePlan() {
  plan.value = null
  submitError.value = null
  stopAutoRefresh()
  intent.value = ''
  contextFields.value = []
}

async function confirmPlan() {
  if (!plan.value?.plan_id) return
  confirming.value = true
  try {
    const res = await fetch(`/api/agent/plans/${plan.value.plan_id}/confirm`, { method: 'POST' })
    if (!res.ok) {
      const msg = await res.text().catch(() => res.statusText)
      throw new Error(msg)
    }
    const updated = await res.json()
    plan.value = updated
    // Pre-fill collect form with already collected context
    const prefill = updated.collected_context || {}
    collectForm.value = { ...prefill }
  } catch (err) {
    submitError.value = '确认失败: ' + (err.message || '未知错误')
  } finally {
    confirming.value = false
  }
}

async function submitCollectAndExecute() {
  if (!plan.value?.plan_id) return
  submittingCollect.value = true
  try {
    const fileUrls = collectFiles.value.map(f => f.url)
    const res = await fetch(`/api/agent/plans/${plan.value.plan_id}/execute`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ context: { ...collectForm.value, _file_urls: fileUrls } }),
    })
    if (!res.ok) {
      const msg = await res.text().catch(() => res.statusText)
      throw new Error(msg)
    }
    startAutoRefresh()
  } catch (err) {
    submitError.value = '提交失败: ' + (err.message || '未知错误')
  } finally {
    submittingCollect.value = false
  }
}

async function rejectPlan() {
  if (!plan.value?.plan_id) return
  try {
    await fetch(`/api/agent/plans/${plan.value.plan_id}/reject`, { method: 'POST' })
    fetchPlanStatus()
    stopAutoRefresh()
  } catch { /* ignore */ }
}

async function sendChat() {
  const msg = chatInput.value.trim()
  const files = [...pendingFiles.value]
  if ((!msg && files.length === 0) || !plan.value?.plan_id || chatSending.value) return
  chatSending.value = true
  chatInput.value = ''
  const attachments = files.map(f => ({
    file_id: f.file_id,
    original_name: f.original_name,
    url: f.url,
    content_type: f.content_type,
    size: f.size,
    extension: f.extension
  }))
  pendingFiles.value = []
  try {
    const res = await fetch(`/api/agent/plans/${plan.value.plan_id}/chat`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        message: msg || '(已上传文件)',
        attachments
      }),
    })
    if (!res.ok) {
      const text = await res.text().catch(() => res.statusText)
      throw new Error(text)
    }
    const updated = await res.json()
    plan.value = updated
    if (updated.status === 'PENDING_CONFIRMATION') {
      stopAutoRefresh()
      connectSSE()
    }
  } catch (err) {
    submitError.value = '发送消息失败: ' + (err.message || '未知错误')
  } finally {
    chatSending.value = false
  }
}

async function submitPlan() {
  submitError.value = null
  plan.value = null
  submitting.value = true

  try {
    const response = await fetch('/api/agent/plan', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ intent: intent.value, context: buildContext(), model_config_id: selectedModelConfigId.value || '', prompt_config_id: selectedPromptConfigId.value || '' }),
    })
    if (!response.ok) {
      const message = await response.text().catch(() => response.statusText)
      throw new Error(`API ${response.status}: ${message}`)
    }
    plan.value = await response.json()
    startPolling()
  } catch (err) {
    submitError.value = err.message || '计划生成失败'
  } finally {
    submitting.value = false
  }
}

async function fetchPlanStatus() {
  if (!plan.value?.plan_id) return
  try {
    const response = await fetch(`/api/agent/plans/${plan.value.plan_id}`)
    if (!response.ok) return
    const updated = await response.json()
    plan.value = updated
    if (updated.status !== 'EXECUTING' && updated.status !== 'CREATED' && updated.status !== 'PLANNING' && updated.status !== 'PENDING_CONFIRMATION' && updated.status !== 'CONVERSING' && updated.status !== 'COLLECTING' && updated.status !== 'AWAITING_USER_INPUT') { stopAutoRefresh() }
  } catch { /* keep previous */ }
}

function startAutoRefresh() {
  stopAutoRefresh()
  refreshCountdown.value = 3
  countdownTimer = setInterval(() => { refreshCountdown.value = refreshCountdown.value <= 0 ? 3 : refreshCountdown.value - 1 }, 1000)
  refreshTimer = setInterval(() => { fetchPlanStatus() }, 2000)
}

function startPolling() {
  stopAutoRefresh()
  refreshTimer = setInterval(() => { fetchPlanStatus() }, 2000)
  connectSSE()
}

function stopAutoRefresh() {
  if (refreshTimer) { clearInterval(refreshTimer); refreshTimer = null }
  if (countdownTimer) { clearInterval(countdownTimer); countdownTimer = null }
  disconnectSSE()
}

function connectSSE() {
  if (eventSource) return
  eventSource = new EventSource('/api/agent/events')
  eventSource.onmessage = (e) => {
    if (!plan.value?.plan_id) return
    try {
      const data = JSON.parse(e.data)
      if (data.plan_id === plan.value.plan_id || data.task_id) {
        fetchPlanStatus()
      }
    } catch { /* ignore */ }
  }
  eventSource.onerror = () => { disconnectSSE() }
}

function disconnectSSE() {
  if (eventSource) { eventSource.close(); eventSource = null }
}

function formatTaskTime(iso) {
  if (!iso) return ''
  return new Date(iso).toLocaleTimeString('zh-CN', { hour12: false })
}

function formatMsgTime(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  return d.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false })
}

function scrollChatToBottom() {
  nextTick(() => {
    const el = chatContainerRef.value
    if (el) el.scrollTop = el.scrollHeight
  })
}

function triggerFileUpload() {
  fileInputRef.value?.click()
}

async function handleFileSelect(event) {
  const files = event.target.files
  if (!files || files.length === 0) return
  uploadingFile.value = true
  try {
    for (const file of files) {
      const formData = new FormData()
      formData.append('file', file)
      if (plan.value?.plan_id) formData.append('plan_id', plan.value.plan_id)
      const res = await fetch('/api/files/upload', { method: 'POST', body: formData })
      if (!res.ok) {
        const err = await res.text().catch(() => res.statusText)
        throw new Error(err)
      }
      const info = await res.json()
      pendingFiles.value.push(info)
    }
  } catch (err) {
    submitError.value = '文件上传失败: ' + (err.message || '未知错误')
  } finally {
    uploadingFile.value = false
    event.target.value = ''
  }
}

function removePendingFile(index) {
  pendingFiles.value.splice(index, 1)
}

function formatFileSize(bytes) {
  if (!bytes) return ''
  if (bytes < 1024) return bytes + ' B'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
  return (bytes / (1024 * 1024)).toFixed(1) + ' MB'
}

function isImageFile(ext) {
  return ['jpg', 'jpeg', 'png', 'gif', 'bmp', 'webp'].includes((ext || '').toLowerCase())
}

function getMsgAttachments(msgIndex) {
  const files = plan.value?.uploaded_files
  if (!files || files.length === 0) return []
  return files.filter(f => f.message_index === msgIndex)
}

async function handleCollectFileSelect(event) {
  const files = event.target.files
  if (!files || files.length === 0) return
  uploadingFile.value = true
  try {
    for (const file of files) {
      const formData = new FormData()
      formData.append('file', file)
      if (plan.value?.plan_id) formData.append('plan_id', plan.value.plan_id)
      const res = await fetch('/api/files/upload', { method: 'POST', body: formData })
      if (!res.ok) throw new Error(await res.text().catch(() => res.statusText))
      collectFiles.value.push(await res.json())
    }
  } catch (err) {
    submitError.value = '文件上传失败: ' + (err.message || '未知错误')
  } finally {
    uploadingFile.value = false
    event.target.value = ''
  }
}

async function submitInfoAnswers() {
  if (!plan.value?.plan_id) return
  submittingInfo.value = true
  try {
    let payload
    if (awaitingQuestions.value.length > 0) {
      const answers = {}
      for (const [k, v] of Object.entries(infoForm.value)) {
        if (v !== null && v !== undefined && v !== '') answers[k] = v
      }
      payload = { answers }
    } else {
      payload = { message: infoFreeText.value }
    }
    const res = await fetch(`/api/agent/plans/${plan.value.plan_id}/provide-info`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    })
    if (!res.ok) throw new Error(await res.text().catch(() => res.statusText))
    infoForm.value = {}
    infoFreeText.value = ''
    startAutoRefresh()
  } catch (err) {
    submitError.value = '提交失败: ' + (err.message || '未知错误')
  } finally {
    submittingInfo.value = false
  }
}

async function submitCancelAction(action) {
  if (!plan.value?.plan_id) return
  submittingInfo.value = true
  try {
    const res = await fetch(`/api/agent/plans/${plan.value.plan_id}/provide-info`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ _action: action }),
    })
    if (!res.ok) throw new Error(await res.text().catch(() => res.statusText))
    infoFreeText.value = ''
    startAutoRefresh()
  } catch (err) {
    submitError.value = '操作失败: ' + (err.message || '未知错误')
  } finally {
    submittingInfo.value = false
  }
}

async function handleInfoFileSelect(field, event) {
  const file = event.target.files?.[0]
  if (!file) return
  uploadingFile.value = true
  try {
    const formData = new FormData()
    formData.append('file', file)
    if (plan.value?.plan_id) formData.append('plan_id', plan.value.plan_id)
    const res = await fetch('/api/files/upload', { method: 'POST', body: formData })
    if (!res.ok) throw new Error(await res.text().catch(() => res.statusText))
    const info = await res.json()
    infoForm.value[field] = info.url
  } catch (err) {
    submitError.value = '文件上传失败: ' + (err.message || '未知错误')
  } finally {
    uploadingFile.value = false
    event.target.value = ''
  }
}

function calcDuration(startIso, endIso) {
  const ms = new Date(endIso) - new Date(startIso)
  if (ms < 1000) return ms + 'ms'
  if (ms < 60000) return (ms / 1000).toFixed(1) + 's'
  return (ms / 60000).toFixed(1) + 'min'
}

async function fetchModelConfigs() {
  try {
    const res = await fetch('/api/model-configs')
    if (res.ok) {
      modelConfigs.value = await res.json()
      const defaultCfg = modelConfigs.value.find(c => c.is_default)
      if (defaultCfg) selectedModelConfigId.value = defaultCfg.id
    }
  } catch { /* keep empty list */ }
}

async function fetchPromptConfigs() {
  try {
    const res = await fetch('/api/prompt-configs')
    if (res.ok) {
      promptConfigs.value = await res.json()
      const defaultCfg = promptConfigs.value.find(c => c.is_default)
      if (defaultCfg) selectedPromptConfigId.value = defaultCfg.id
    }
  } catch { /* keep empty list */ }
}

async function fetchCapabilityCatalog() {
  try {
    const res = await fetch('/api/capability-catalog')
    if (res.ok) capabilityCatalog.value = await res.json()
  } catch { /* keep empty */ }
}

watch(() => plan.value?.messages?.length, () => { scrollChatToBottom() })
watch(() => plan.value?.llm_processing, () => { scrollChatToBottom() })

onMounted(() => {
  fetchModelConfigs()
  fetchPromptConfigs()
  fetchCapabilityCatalog()
  const planId = route.query.id
  if (planId) {
    submitting.value = true
    fetch(`/api/agent/plans/${planId}`)
      .then(r => { if (!r.ok) throw new Error(`API ${r.status}`); return r.json() })
      .then(data => {
        plan.value = data
        if (data.status === 'EXECUTING' || data.status === 'CREATED' || data.status === 'PLANNING' || data.status === 'CONVERSING') startPolling()
        if (data.status === 'PENDING_CONFIRMATION' || data.status === 'COLLECTING' || data.status === 'AWAITING_USER_INPUT') connectSSE()
        if (data.collected_context) collectForm.value = { ...data.collected_context }
      })
      .catch(err => { submitError.value = err.message || '加载计划失败' })
      .finally(() => { submitting.value = false })
  }
})

onUnmounted(() => { stopAutoRefresh() })
</script>

<style scoped>
.loading-wrap { display: flex; align-items: center; gap: 8px; justify-content: center; padding: 60px 0; }
.task-flow { display: flex; flex-direction: column; gap: 0; margin-bottom: 24px; }
.task-node-wrapper { display: flex; flex-direction: column; align-items: center; }
.task-card { width: 100%; max-width: 600px; transition: border-color 0.2s; }
.task-card.task-status-success { border-left: 3px solid #67c23a; }
.task-card.task-status-failed { border-left: 3px solid #f56c6c; }
.task-card.task-status-running, .task-card.task-status-dispatched { border-left: 3px solid #e6a23c; }
.task-arrow { padding: 4px 0; }
.context-field-row { display: flex; gap: 8px; margin-bottom: 8px; }
.context-key-input { width: 180px; }
.plan-header { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; flex-wrap: wrap; }
.planning-section { margin-bottom: 24px; }
.planning-step { display: flex; align-items: center; gap: 12px; }
.confirm-actions { display: flex; gap: 12px; margin-bottom: 24px; }
.confirm-task-item { padding: 8px 0; border-bottom: 1px solid #f0f0f0; }
.confirm-task-item:last-child { border-bottom: none; }
.llm-response-block { margin: 0; padding: 12px; background: #f5f7fa; border-radius: 6px; font-size: 12px; white-space: pre-wrap; word-break: break-all; max-height: 300px; overflow: auto; }
@media (max-width: 768px) {
  .context-field-row { flex-wrap: wrap; }
  .context-key-input { width: 100%; }
}
.conversation-section { margin-bottom: 24px; }
.chat-panel { background: #fff; border: 1px solid #e4e7ed; border-radius: 12px; overflow: hidden; display: flex; flex-direction: column; }
.chat-panel-header { display: flex; align-items: center; justify-content: space-between; padding: 14px 18px; border-bottom: 1px solid #f0f0f0; background: #fafbfc; }
.chat-panel-title { display: flex; align-items: center; gap: 8px; font-weight: 600; font-size: 14px; color: #303133; }
.chat-messages-container { height: 480px; overflow-y: auto; padding: 16px 18px; display: flex; flex-direction: column; gap: 16px; scroll-behavior: smooth; }
.chat-intent-card { background: linear-gradient(135deg, #ecf5ff 0%, #f0f9eb 100%); border: 1px solid #d9ecff; border-radius: 10px; padding: 12px 16px; margin-bottom: 4px; }
.chat-intent-label { font-size: 11px; font-weight: 600; color: #909399; letter-spacing: 0.5px; margin-bottom: 4px; }
.chat-intent-text { font-size: 14px; line-height: 1.6; color: #303133; }
.chat-msg-row { display: flex; align-items: flex-start; gap: 10px; }
.chat-msg-user { flex-direction: row-reverse; }
.chat-msg-system { justify-content: center; }
.chat-avatar { width: 32px; height: 32px; border-radius: 50%; display: flex; align-items: center; justify-content: center; flex-shrink: 0; margin-top: 2px; }
.chat-avatar-assistant { background: linear-gradient(135deg, #409EFF, #66b1ff); color: #fff; }
.chat-avatar-user { background: linear-gradient(135deg, #67c23a, #85ce61); color: #fff; }
.chat-bubble { max-width: 72%; padding: 10px 14px; border-radius: 14px; position: relative; }
.chat-bubble-user { background: #409EFF; color: #fff; border-bottom-right-radius: 4px; }
.chat-bubble-assistant { background: #f4f4f5; color: #303133; border-bottom-left-radius: 4px; }
.chat-bubble-system { background: #fdf6ec; color: #e6a23c; border-radius: 10px; max-width: 88%; font-size: 13px; display: flex; align-items: flex-start; gap: 6px; }
.chat-bubble-system-icon { flex-shrink: 0; margin-top: 2px; }
.chat-bubble-content { font-size: 14px; line-height: 1.7; white-space: pre-wrap; word-break: break-word; }
.chat-bubble-time { font-size: 10px; margin-top: 4px; opacity: 0.5; text-align: right; }
.chat-bubble-user .chat-bubble-time { color: rgba(255,255,255,0.7); }
.chat-bubble-assistant .chat-bubble-time { color: #909399; }
.chat-typing-indicator { display: flex; gap: 4px; padding: 4px 0; }
.chat-typing-indicator span { width: 7px; height: 7px; border-radius: 50%; background: #c0c4cc; animation: chat-typing 1.4s infinite ease-in-out; }
.chat-typing-indicator span:nth-child(2) { animation-delay: 0.2s; }
.chat-typing-indicator span:nth-child(3) { animation-delay: 0.4s; }
@keyframes chat-typing { 0%, 80%, 100% { transform: scale(0.6); opacity: 0.4; } 40% { transform: scale(1); opacity: 1; } }
.chat-input-area { display: flex; flex-direction: column; gap: 8px; padding: 12px 18px; border-top: 1px solid #f0f0f0; background: #fafbfc; }
.chat-input-row { display: flex; align-items: flex-end; gap: 8px; }
.chat-input-row .el-textarea { flex: 1; }
.chat-input-row .el-button { flex-shrink: 0; }
.chat-input-row .el-button:last-child { width: 40px; height: 40px; }
.chat-input-disabled { justify-content: center; }
.chat-waiting-hint { display: flex; align-items: center; gap: 8px; font-size: 13px; color: #909399; padding: 8px 0; }
.chat-messages { max-height: 300px; overflow-y: auto; padding: 8px 0; display: flex; flex-direction: column; gap: 12px; }
.chat-text { font-size: 14px; line-height: 1.6; white-space: pre-wrap; word-break: break-word; }
.chat-role { font-size: 11px; font-weight: 600; margin-bottom: 4px; opacity: 0.7; }
.pending-files-bar { display: flex; flex-wrap: wrap; gap: 6px; padding: 4px 0; }
.pending-file-chip { display: flex; align-items: center; gap: 4px; padding: 4px 10px; background: #ecf5ff; border: 1px solid #d9ecff; border-radius: 6px; font-size: 12px; }
.pending-file-name { max-width: 120px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pending-file-size { color: #909399; font-size: 11px; }
.pending-file-remove { cursor: pointer; color: #909399; margin-left: 2px; }
.pending-file-remove:hover { color: #f56c6c; }
.chat-attachments { display: flex; flex-direction: column; gap: 6px; margin-top: 8px; }
.chat-attachment-item { }
.chat-attachment-image { display: inline-block; max-width: 200px; border-radius: 6px; overflow: hidden; border: 1px solid #ebeef5; }
.chat-attachment-image img { width: 100%; display: block; }
.chat-attachment-file { display: inline-flex; align-items: center; gap: 6px; padding: 6px 12px; background: #f5f7fa; border: 1px solid #e4e7ed; border-radius: 6px; font-size: 12px; color: #606266; text-decoration: none; transition: all 0.2s; }
.chat-attachment-file:hover { background: #ecf5ff; border-color: #b3d8ff; }
.chat-attachment-name { max-width: 160px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.chat-attachment-size { color: #909399; font-size: 11px; }
.chat-bubble-user .chat-attachment-file { background: rgba(255,255,255,0.15); border-color: rgba(255,255,255,0.25); color: #fff; }
.chat-bubble-user .chat-attachment-file:hover { background: rgba(255,255,255,0.25); }
.chat-bubble-user .chat-attachment-size { color: rgba(255,255,255,0.7); }
.collect-upload-area { display: flex; flex-direction: column; gap: 8px; width: 100%; }
.collect-files-list { display: flex; flex-direction: column; gap: 4px; }
.collect-file-item { display: flex; align-items: center; gap: 6px; font-size: 13px; padding: 4px 8px; background: #f5f7fa; border-radius: 4px; }
.info-file-upload { display: flex; align-items: center; gap: 8px; }
</style>
