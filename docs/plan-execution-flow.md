# 创建计划后的完整执行链

## 1. 接收请求（Controller）

`POST /api/agent/plan` → `MasterAgentController.submitPlan()`

- 提取 `intent`、`session_id`、`context`、`model_config_id`
- 调用 `createPlan()` 创建计划
- **立即返回计划信息给前端**（status=CREATED）
- 同时用 `CompletableFuture.runAsync()` **异步启动执行**

## 2. 创建计划（MasterAgentService.createPlan）

- 生成 planId 和 sessionId
- **如果 LLM 规划开启**（`agent.planning.enabled=true`）：
  - 收集所有注册智能体的能力描述，构建 system prompt
  - 调用 LLM（`callLLMInternal`），请求 LLM 返回 JSON 格式的任务步骤
  - 如果指定了 `model_config_id`，用该配置的 API URL/Key/Model；否则用 `application.yml` 默认值
  - LLM 失败时 **fallback 到 auto-pipeline**
- **auto-pipeline 模式**：
  - 遍历所有注册智能体，为每个智能体创建一个任务
  - 通过 `getRequiredCapabilities()` 构建任务间依赖关系
  - 通过 `getContextKeys()` 从用户 context 注入输入数据

## 3. 异步执行计划（MasterAgentService.executePlan）

循环调度，直到所有任务完成或死锁：

### a. 查找就绪任务（findReadyTasks）

- 状态为 PENDING 且所有依赖任务已完成（SUCCESS）

### b. 依赖注入（injectDependencies）

- 将前置任务的输出通过 `outputKey` 注入到当前任务的 input 中

### c. 选择智能体（AgentRegistry.selectAgent）

三阶段选择机制：

1. **规则匹配** — 按 capability 和 required_capabilities 过滤
2. **优先级排序** — 优先级高的优先（1-10 scale）
3. **竞标**（Contract Net）— 多个候选者时，调用 `estimateBid()` 提交标书，`evaluateBids()` 选出中标者

### d. 执行任务

三种模式，按优先级选择：

| 模式 | 条件 | 执行方式 |
|------|------|----------|
| HTTP 回调 | 智能体有 `callbackUrl` | POST 请求到远程服务 |
| Dapr 派发 | `agent.dapr.enabled=true` | 通过消息总线异步，等待 CompletableFuture |
| 进程内调用 | 兜底 | 直接调用 Spring Bean 的 `execute()` |

### e. 推送 SSE 事件

每个状态变更通过 `taskStore.pushSse()` 推送，前端通过 SSE 实时接收：

- `task_dispatched` — 任务已派发
- `task_started` — 任务开始执行
- `task_completed` — 任务执行完成
- `task_bidding` — 进入竞标阶段
- `bid_result` — 竞标结果

## 4. 汇聚结果

- 所有任务完成后，检查是否全部 SUCCESS
- 设置计划状态为 `COMPLETED` 或 `FAILED`
- 通过 `aggregateResults()` 收集所有任务输出
- 保存到 TaskStore

## 5. 前端轮询

前端在计划为 CREATED/EXECUTING 状态时，每 3 秒调用 `GET /api/agent/plans/{id}` 刷新状态，直到状态变为终态。

## 关键配置

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `agent.planning.enabled` | `true` | 是否启用 LLM 智能规划 |
| `agent.dapr.enabled` | `true` | 是否启用 Dapr 消息派发 |
| `agent.dapr.dispatch-timeout-seconds` | `60` | Dapr 任务超时时间 |
| `vlm.extractor.api-url` | `http://localhost:8000/v1/chat/completions` | 默认 LLM API 地址 |
| `vlm.extractor.api-key` | `sk-placeholder` | 默认 LLM API Key |
| `vlm.extractor.model` | `qwen-vl-plus` | 默认 LLM 模型 |
