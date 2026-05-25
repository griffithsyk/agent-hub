# Agent Hub — 通用多智能体编排平台

通用多智能体编排平台。Master Agent 零业务逻辑，所有能力由注册子智能体提供。平台负责规划、调度、监控。

## 系统架构总览

```
┌─────────────────────────────────────────────────────────────┐
│                        Frontend (Vue 3)                      │
│  仪表盘 │ 执行计划 │ 商户智能体 │ 能力目录 │ Dapr状态        │
│         SSE EventSource ←──── 实时事件推送                    │
└───────────────────────────┬─────────────────────────────────┘
                            │ HTTP / SSE
┌───────────────────────────▼─────────────────────────────────┐
│                    Spring Boot 2.7.18 (Java 8)               │
│                                                              │
│  ┌──────────────┐  ┌──────────────┐  ┌────────────────────┐ │
│  │ MasterAgent  │  │ RemoteAgent  │  │ Dashboard          │ │
│  │ Controller   │  │ Controller   │  │ Controller         │ │
│  │ /api/agent/* │  │ /api/agent/  │  │ /api/stats         │ │
│  │              │  │  register/*  │  │ /api/trigger        │ │
│  └──────┬───────┘  └──────┬───────┘  └────────────────────┘ │
│         │                 │                                   │
│  ┌──────▼─────────────────▼──────────────────────────────┐  │
│  │              MasterAgentService (核心编排引擎)           │  │
│  │                                                        │  │
│  │  createPlan() ──→ LLM规划 / 自动管道                    │  │
│  │  executePlan() ──→ 拓扑排序 ──→ 逐批执行                │  │
│  │  executeTask() ──→ 选择智能体 ──→ 三种派发模式           │  │
│  └────────┬──────────────┬───────────────┬───────────────┘  │
│           │              │               │                    │
│  ┌────────▼──┐  ┌────────▼──────┐  ┌────▼──────────────┐   │
│  │AgentRegistry│ │HeartbeatMonitor│ │SubAgentDispatcher │   │
│  │(注册中心)   │ │Service (心跳)  │ │(Dapr派发器)       │   │
│  │            │ │               │ │                    │   │
│  │· 注册/发现  │ │· 主动上报      │ │· CompletableFuture│   │
│  │· 规则匹配   │ │· 定时探测      │ │· 超时处理         │   │
│  │· 优先级排序  │ │· 状态汇总      │ │· 结果回调         │   │
│  │· 竞标机制   │ │               │ │                    │   │
│  └───────────┘ └───────────────┘ └────────────────────┘   │
│                                                              │
│  ┌──────────────────────────────────────────────────────┐   │
│  │                    数据持久层                          │   │
│  │  TaskStore(内存) │ RemoteAgentStore(JSON) │ Capability│   │
│  │  VerificationStore(内存) │ SSE Emitters              │   │
│  └──────────────────────────────────────────────────────┘   │
└──────────────────────────────────────────────────────────────┘
           │                    │                    │
   ┌───────▼──────┐  ┌─────────▼──────┐  ┌────────▼────────┐
   │ BUILTIN      │  │ Dapr Sidecar   │  │ REMOTE          │
   │ SubAgent接口  │  │ (pub/sub)      │  │ HTTP Callback   │
   │ 进程内Java Bean│  │ agent.task.    │  │ POST callbackUrl│
   │              │  │ dispatch/result│  │                 │
   │ · InvoiceOcr │  └────────────────┘  │ · 走出去商城     │
   │ · BlOcr      │                      │ · 其他商户...    │
   │ · CrossValid │                      └─────────────────┘
   │ · ReportGen  │
   └──────────────┘
```

## 核心流程

### 1. 计划创建 (`MasterAgentService.createPlan`)

```
用户提交意图 (intent + context)
       │
       ▼
  ┌─ LLM 规划启用? ─┐
  │ Yes              │ No
  ▼                  ▼
调用 LLM API       buildAutoPipeline()
(qwen-vl-plus)     (从注册表自动构建)
  │                  │
  │ 生成 steps JSON  │ 遍历所有AgentRegistration
  │ [{id, agent,     │ 通过 getRequiredCapabilities()
  │   input,         │ 构建依赖图
  │   depends_on}]   │
  │                  │
  └────────┬─────────┘
           ▼
    创建 AgentPlan (status=CREATED)
    保存到 TaskStore
```

**LLM 规划**：构造 system prompt，把所有已注册智能体的能力描述发给 LLM，让 LLM 输出 JSON 格式的执行步骤（包含 id、capability、input、depends_on）。LLM 规划失败时自动降级为自动管道。

**自动管道**：遍历 `AgentRegistry.getAllAgents()`，每个智能体的 `getRequiredCapabilities()` 声明依赖关系，`getContextKeys()` 从用户 context 中提取初始输入。

### 2. 计划执行 (`MasterAgentService.executePlan`)

```
executePlan(plan)
       │
       ▼
  plan.status = EXECUTING
       │
       ▼
  ┌─── while 有未完成任务 ───┐
  │                           │
  │  findReadyTasks()         │ ← PENDING 且依赖已全部 SUCCESS
  │       │                   │
  │       ▼                   │
  │  for each ready task:     │
  │    injectDependencies()   │ ← 前置任务输出注入当前 input
  │       │                   │
  │       ▼                   │
  │    executeTask()          │
  │       │                   │
  │       ▼                   │
  │  ┌─── Agent 选择 ───────┐ │
  │  │ AgentRegistry.       │ │
  │  │   selectAgent(task)  │ │
  │  │       │              │ │
  │  │  规则匹配(能力)       │ │
  │  │  优先级排序(1-10)     │ │
  │  │  唯一候选?           │ │
  │  │  ├─Yes→ 直接指派     │ │
  │  │  └─No → 竞标机制     │ │
  │  │    Contract Net协议   │ │
  │  │    score = 0.4*信心  │ │
  │  │      + 0.3*负载评分  │ │
  │  │      + 0.3*时间评分  │ │
  │  └──────┬───────────────┘ │
  │         │                 │
  │         ▼                 │
  │  ┌─── 派发模式选择 ─────┐ │
  │  │ 有callbackUrl?       │ │
  │  │ ├─Yes→ HTTP POST     │ │
  │  │ │ Dapr启用?          │ │
  │  │ ├─Yes→ Dapr pub/sub  │ │
  │  │ │   CompletableFuture│ │
  │  │ └─No → 进程内调用    │ │
  │  │     SubAgent.execute()│ │
  │  └──────────────────────┘ │
  └───────────────────────────┘
       │
       ▼
  汇聚结果 aggregateResults()
  plan.status = COMPLETED / FAILED
```

### 3. 依赖注入机制

任务间数据传递通过 `outputKey` 实现：

```
Task A (invoice_ocr) ──output_key="invoice_result"──→ Task B (cross_validator)
                                                         │
                            Task A 的 output 注入到       │
                            Task B 的 input["invoice_result"]
```

`injectDependencies()` 遍历 `task.getDependsOn()`，找到前置任务的 output，用前置智能体的 `getOutputKey()` 作为 key 注入当前任务的 input map。

## 智能体体系

### 两类智能体

| | BUILTIN（内置） | REMOTE（远程/商户） |
|---|---|---|
| **实现方式** | Java Bean 实现 `SubAgent` 接口 | 外部 HTTP 服务 |
| **注册时机** | `AgentConfig.@PostConstruct` 自动注册 | REST API `/api/agent/register` |
| **持久化** | 无（每次启动重新注册） | `data/remote-agents.json` |
| **执行方式** | 进程内 `execute()` 或 Dapr | HTTP POST 到 `callbackUrl` |
| **审核** | 自动 APPROVED | PENDING → APPROVED/REJECTED |
| **心跳** | 始终 ONLINE | 双重检测（主动上报 + 平台探测） |

### SubAgent 渐进式披露接口

```java
public interface SubAgent {
    // Level 1 — 必须实现
    String getAgentId();
    String getName();
    String getCapability();
    String getDescription();
    int getPriority();
    Map<String, Object> execute(Map<String, Object> input);

    // Level 2 — 可选：输出字段名（用于下游依赖注入）
    default String getOutputKey() { return getCapability(); }

    // Level 3 — 可选：前置能力依赖（构建执行拓扑图）
    default List<String> getRequiredCapabilities() { return Collections.emptyList(); }

    // Level 4 — 可选：从用户 context 消费哪些字段
    default List<String> getContextKeys() { return Collections.emptyList(); }

    // Level 5 — 可选：Contract Net 竞标出价
    default AgentBid estimateBid(String taskId, Map<String, Object> input) { ... }
}
```

### AgentRegistration（统一元数据模型）

一个 `AgentRegistration` 同时描述内置和远程智能体，关键字段：

- **身份**：agentId, name, capability, agentType (BUILTIN/REMOTE)
- **调度**：priority (1-10), outputKey, requiredCapabilities, contextKeys
- **运行指标**：avgResponseMs, successRate (0-100), currentLoad
- **远程特有**：callbackUrl, merchantName
- **审核**：reviewStatus (PENDING/APPROVED/REJECTED), reviewComment
- **心跳**：status (ONLINE/OFFLINE/UNKNOWN), lastHeartbeatAt, lastProbeAt, consecutiveFailures

## 心跳监控体系

```
┌─────────────────────────────────────────────────┐
│           HeartbeatProbeScheduler                │
│           @Scheduled(30s)                        │
│                 │                                │
│                 ▼                                │
│     HeartbeatMonitorService.probeAllRemoteAgents()│
│                 │                                │
│     ┌───────────┴───────────┐                    │
│     │                       │                    │
│     ▼                       ▼                    │
│  GET callbackUrl       POST /heartbeat           │
│  (平台主动探测)          (智能体主动上报)          │
│     │                       │                    │
│     ├─ 2xx → ONLINE         ├─ → ONLINE         │
│     └─ 异常 → failures++    │   reset failures   │
│         failures >= 3       │   更新心跳时间      │
│         → OFFLINE           │                    │
└─────────────────────────────────────────────────┘

状态流转：
  BUILTIN → 始终 ONLINE
  REMOTE 注册 → UNKNOWN
    探测成功 → ONLINE
    连续3次失败 → OFFLINE
    重新探测成功 → ONLINE
    主动POST心跳 → ONLINE
```

## 数据层

| Store | 存储方式 | 线程安全 | 说明 |
|-------|---------|---------|------|
| **TaskStore** | 内存 `ConcurrentHashMap` | synchronized List | 计划+任务+SSE推送 |
| **RemoteAgentStore** | JSON文件 `data/remote-agents.json` | synchronized | 远程智能体持久化 |
| **CapabilityDefinitionStore** | JSON文件 `data/capability-definitions.json` | synchronized | 能力目录（注册前置条件） |
| **VerificationStore** | 内存 | - | 旧版验证记录+统计 |

**注册前置条件**：远程智能体注册时，必须提供已发布（published=true）的能力编码。能力目录通过 `/api/capability-catalog` 管理，支持发布/取消发布。

## Dapr 集成

```
SubAgentDispatcher.dispatch(task)
       │
       ▼
DaprPublisherService.publishTaskDispatch(AclEnvelope)
       │
       ▼
Dapr Sidecar → pubsub topic: "agent.task.dispatch"
       │
       ▼
DaprPubSubController 接收 → 找到 SubAgent.execute()
       │
       ▼
DaprPublisherService → pubsub topic: "agent.task.result"
       │
       ▼
SubAgentDispatcher.completeTask() → CompletableFuture.complete()
```

使用 `AclEnvelope` 封装消息（ACL 标准格式），包含 performative、sender、receiver、content。先注册 Future 再发布消息，防止竞态条件。

## 前端架构

```
App.vue
 ├── 侧边栏菜单（桌面）/ 抽屉菜单（移动端）
 ├── SSE 连接状态指示器
 └── <router-view>
      ├── DashboardView        ← 仪表盘 + 心跳监控面板(10s刷新)
      ├── AgentPlansView       ← 执行计划列表
      ├── AgentPlanView        ← 新建计划 / 计划详情（路由区分）
      ├── AgentCapabilitiesView ← 商户智能体列表
      ├── CapabilityCatalogView ← 能力目录CRUD
      └── DaprStatusView       ← Dapr状态
```

两个 Composable：

- `useApi` — 基础 HTTP 客户端（`getStats`, `getDaprStatus`）
- `useEventSource` — SSE 封装，自动维护最近 50 条事件，支持 connect/disconnect 回调

## 技术约束

- **Java 8**：不能用 records、var、text blocks、sealed classes、pattern matching
- **Spring Boot 2.7.18**：只能用构造器注入
- **无数据库**：全部文件/内存存储
- **Dapr SDK 不兼容 Java 8**：Dapr 调用改用 RestTemplate 直接 HTTP
- **LLM**：通过 OpenAI 兼容 API 调用 qwen-vl-plus，配置在 `application.yml`

## 启动脚本

项目提供 Linux 和 Windows 两套脚本，用于管理后端服务和 Cloudflared 远程隧道。

### 服务管理

```bash
# Linux / macOS / Git Bash
./agent-hub.sh start     # 启动服务（自动检测 Java，无 JAR 则构建）
./agent-hub.sh stop      # 停止服务（通过端口精确 kill）
./agent-hub.sh restart   # 重启服务
./agent-hub.sh status    # 查看运行状态 + HTTP 健康检查
./agent-hub.sh build     # 仅构建 JAR
```
```cmd
REM Windows
agent-hub.bat start      REM 启动服务
agent-hub.bat stop       REM 停止服务
agent-hub.bat restart    REM 重启服务
agent-hub.bat status     REM 查看运行状态
agent-hub.bat build      REM 仅构建 JAR
```

可配置环境变量：

| 变量 | 默认值 | 说明 |
|------|--------|------|
| `APP_PORT` | `8080` | 服务端口 |
| `JVM_OPTS` | `-Xms256m -Xmx512m` | JVM 参数 |
| `APP_NAME` | `agent-hub` | 应用名称 |

```bash
# 示例：自定义端口和内存
APP_PORT=9090 JVM_OPTS="-Xms512m -Xmx1024m" ./agent-hub.sh start
```

### 远程隧道管理

基于 Cloudflared Tunnel 实现无需公网 IP 的远程访问。

```bash
# Linux / macOS / Git Bash
./tunnel.sh start     # 启动隧道，自动获取并保存公网 URL
./tunnel.sh stop      # 停止隧道
./tunnel.sh restart   # 重启隧道（URL 会变化）
./tunnel.sh status    # 查看隧道状态和访问地址
./tunnel.sh url       # 仅输出当前访问地址
```
```cmd
REM Windows
tunnel.bat start      REM 启动隧道
tunnel.bat stop       REM 停止隧道
tunnel.bat restart    REM 重启隧道
tunnel.bat status     REM 查看隧道状态
tunnel.bat url        REM 仅输出访问地址
```

```bash
# 示例输出
$ ./tunnel.sh status
[OK]    Tunnel is running
[INFO]  Remote URL: https://xxx.trycloudflare.com
```

隧道 URL 自动保存到 `cloudflared.url` 文件，status/url 命令直接读取。Tunnel 重启后 URL 会变化，脚本自动更新。

### 一键启动

```bash
# 启动后端 + 隧道
./agent-hub.sh start && ./tunnel.sh start

# 全部停止
./tunnel.sh stop && ./agent-hub.sh stop

# 全部重启
./agent-hub.sh restart && ./tunnel.sh restart
```

## 开发构建

```bash
# Backend (from agent-hub/)
./gradlew bootJar -x test    # Build JAR, skip tests
./gradlew build              # Build with tests
./gradlew bootRun            # Run dev server on :8080

# Frontend (from agent-hub/frontend/)
cd frontend && npm run dev   # Vite dev server on :5173 (proxies /api → :8080)
cd frontend && npm run build # Build → src/main/resources/static/

# Run with Dapr sidecar
dapr run --app-id agent-hub --app-port 8080 --dapr-http-port 3501 \
  --resources-path dapr/components -- \
  java -jar build/libs/agent-hub-0.1.0-SNAPSHOT.jar
```

## API Endpoints

| Endpoint | Description |
|----------|-------------|
| `POST /api/agent/plan` | Create execution plan from intent |
| `GET /api/agent/plans` | List all plans |
| `GET /api/agent/plans/{id}` | Get plan with task details |
| `GET /api/agent/capabilities` | List all registered agents |
| `POST /api/agent/register` | Register remote agent (requires published capability) |
| `DELETE /api/agent/register/{id}` | Unregister remote agent |
| `PATCH /api/agent/register/{id}/approve` | Approve pending agent |
| `PATCH /api/agent/register/{id}/reject` | Reject pending agent |
| `POST /api/agent/register/{id}/heartbeat` | Agent self-reported heartbeat |
| `GET /api/agent/heartbeat/status` | All agents heartbeat status + summary |
| `GET /api/agent/events` | SSE event stream |
| `GET /api/capability-catalog` | List capability definitions |
| `POST /api/capability-catalog` | Create capability definition |
| `PATCH /api/capability-catalog/{code}/publish` | Publish/unpublish capability |
| `GET /api/stats` | Dashboard stats |
| `GET /api/dapr-status` | Dapr sidecar health |
