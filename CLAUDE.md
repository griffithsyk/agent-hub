# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Run Commands

```bash
# Backend (from agent-hub/)
./gradlew bootJar -x test    # Build JAR, skip tests
./gradlew build              # Build with tests
./gradlew bootRun            # Run dev server on :8080

# Frontend (from agent-hub/frontend/)
cd frontend && npm run dev   # Vite dev server on :5173 (proxies /api → :8080)
cd frontend && npm run build # Build → src/main/resources/static/ (via --outDir)

# Run built JAR
java -jar build/libs/agent-hub-0.1.0-SNAPSHOT.jar

# Run with Dapr sidecar
dapr run --app-id agent-hub --app-port 8080 --dapr-http-port 3501 --resources-path dapr/components -- java -jar build/libs/agent-hub-0.1.0-SNAPSHOT.jar
```

### Docker Compose (from multi-agent-system/)

```bash
docker compose up --build          # 构建并启动所有服务
docker compose up -d               # 后台运行
docker compose logs -f agent-hub   # 查看日志
docker compose down                # 停止
docker compose down -v             # 停止并删除 volumes
```

容器架构: redis (pubsub) + placement (Dapr 服务发现) + agent-hub + agent-hub-dapr (sidecar) + overseas-agent + overseas-dapr (sidecar)

**Docker 构建注意**: 前端 Vite 输出路径是 `--outDir ../src/main/resources/static`（见 `package.json` build 脚本），Dockerfile `COPY --from=frontend-build /app/src/main/resources/static` 路径正确。修改前端后必须 `docker compose build --no-cache agent-hub`，Docker layer cache 可能导致前端代码不更新。

## Architecture

Generic multi-agent orchestration platform. The Master Agent has zero business logic — all capabilities come from registered sub-agents. UI is in Chinese (zh-CN).

### Core Flow

```
User Intent → POST /api/agent/plan → MasterAgentService.createPlan()
  → planAsync(): status=CONVERSING, sends user intent as first message
  → chatWithLLM(): multi-round conversation with LLM via ---PLAN---/---END_PLAN--- markers
  → LLM outputs conversational text + structured plan JSON
  → parsePlanFromLLM(): validates agents exist on platform (anti-hallucination)
  → status=PENDING_CONFIRMATION → user confirms → executePlan()
  → Topological sort by dependency graph → dispatches tasks to sub-agents

Sub-agent execution paths (chosen per-task):
  1. HTTP callback (remote agents with callbackUrl)
  2. Dapr pub/sub (when agent.dapr.enabled=true)
  3. In-process (Spring beans implementing SubAgent)
```

### Plan Status Lifecycle

```
PLANNING → CONVERSING → PENDING_CONFIRMATION → COLLECTING → EXECUTING → COMPLETED
                     ↘ (validation fail, stays CONVERSING for retry)
                                                    ↕ NEEDS_INFO (sub-agent needs user input)
                                               AWAITING_USER_INPUT → EXECUTING (resume)
                                                    ↘ FAILED
                                ↘ CANCELLED (user rejects)
```

Task states: `PENDING → RUNNING/DISPATCHED → SUCCESS → FAILED`, `NEEDS_INFO → PENDING (retry)`

### LLM Integration

- `chatWithLLM()` — core conversational method. Builds system prompt with agent descriptions + hard constraints (anti-hallucination). Parses `---PLAN---`/`---END_PLAN---` markers in LLM response.
- `resolveModelConfig()` — priority: specified modelConfigId → `ModelConfigStore.findDefault()` → application.yml fallback
- `buildAgentConstraints()` — generates prompt section listing valid capabilities, forbids fabrication
- `parsePlanFromLLM()` — validates all agent names against `AgentRegistry`. On validation failure, saves LLM text as conversation message instead of marking plan FAILED.

### Agent Registration (two types)

- **BUILTIN**: Java classes implementing `SubAgent` interface, registered at startup via `AgentConfig`. Always ONLINE.
- **REMOTE**: Registered via REST API (`/api/agent/register`) or web UI, persisted to `data/remote-agents.json`, executed via HTTP POST to callback URL. Must go through approve/reject review workflow.

### Progressive Disclosure Pattern

`SubAgent` interface uses default methods for capability declaration:
- Level 1 (required): `getAgentId()`, `getCapability()`, `execute()`
- Level 2 (optional): `getOutputKey()` — field name for dependency injection
- Level 3 (optional): `getRequiredCapabilities()` — declares dependencies
- Level 4 (optional): `getContextKeys()` — consumes from user context

`AgentRegistration` stores all metadata for both builtin and remote agents. `buildAutoPipeline()` builds the execution graph from `AgentRegistry.getAllAgents()`, not from Spring beans directly.

### Agent Selection (Contract Net Protocol)

`AgentRegistry.selectAgent(task)` uses a three-stage selection:
1. **Rule matching** — filter by capability and required_capabilities
2. **Priority** — higher priority agents preferred (1-10 scale)
3. **Bidding** — when multiple candidates exist, Contract Net protocol (submitBid/evaluateBids)

### Heartbeat Monitoring

Dual detection mechanism for remote agent health:
- **Active probe**: `HeartbeatProbeScheduler` runs every 30s, GETs each remote agent's `callbackUrl`. 3 consecutive failures → OFFLINE.
- **Self-report**: Remote agents POST `/api/agent/register/{agentId}/heartbeat` → ONLINE.
- Built-in agents always ONLINE. Remote agents start as UNKNOWN on server restart.
- Config in `application.yml`: `agent.heartbeat.probe-interval-ms`, `probe-timeout-ms`, `offline-threshold`.

### Billing System

Prepaid account model with per-task charging:
- `AccountService` — account CRUD, balance management, freeze/unfreeze
- `BillingService` — charge for successful tasks, handle failed tasks
- `SettlementService` — settle agent earnings
- Stores: `AccountStore`, `BillingTransactionStore`, `AgentPricingStore`, `PlatformBillingConfigStore`, `SettlementStore`

### Data Persistence

File-based JSON in `data/`:
- `capability-definitions.json`, `remote-agents.json`, `model-configs.json`, `prompt-configs.json` — config stores
- `accounts.json`, `billing-transactions.json`, `agent-pricing.json`, `platform-billing-config.json`, `settlement-records.json` — billing stores

In-memory only: `TaskStore` (plans/tasks + SSE emitters), `VerificationStore`

`StoreConfig` creates all store beans and triggers `load()` on startup. All stores use `synchronized` methods.

### SPA Routing

`SpaForwardController` forwards all frontend route paths (`/`, `/agent/**`, `/billing/**`, etc.) to `index.html`. API routes (`/api/**`) are not intercepted. This prevents 404 on browser refresh.

### SSE (Server-Sent Events)

`TaskStore.pushSse()` broadcasts plan/task events to connected browsers. Uses snapshot copy (`new ArrayList<>(emitters)`) to avoid `ConcurrentModificationException` when emitters are removed concurrently by timeout callbacks.

### Key Classes

| Class | Role |
|-------|------|
| `MasterAgentService` | Multi-round LLM planning, topological execution, three dispatch modes, anti-hallucination validation |
| `AgentRegistry` | Single source of truth for all agents, selection/bidding, approve/reject |
| `MasterAgentController` | Plan CRUD, confirm/reject, chat endpoint |
| `SpaForwardController` | SPA route forwarding to index.html |
| `TaskStore` | In-memory plan/task storage, SSE emitters (snapshot-based push) |
| `ModelConfigStore` | File-persisted LLM configs with `findDefault()`/`setDefault()` |
| `PromptConfigStore` | File-persisted system prompts with default support |

### Frontend Structure

Vue 3 + Element Plus (light theme, Chinese UI). Views:
- **DashboardView** — Stats cards, heartbeat panel, SSE event stream
- **AgentPlanView** — Dual mode: creation (`/agent/plan`) or detail (`/agent/plan?id=xxx`). Conversation UI for multi-round LLM dialog, execution progress bar, task flow cards.
- **AgentPlansView** — Plan list
- **AgentCapabilitiesView** — Registered agents ("商户智能体")
- **CapabilityCatalogView** — CRUD for capability definitions
- **ModelConfigView** — CRUD for LLM configs with "set as default" support
- **PromptConfigView** — CRUD for system prompts
- **Billing views** — AccountView, BillingRecordsView, MerchantPricingView, SettlementAdminView
- **DaprStatusView** — Dapr sidecar health

Composables: `useApi` (HTTP client), `useEventSource` (SSE with max 50 events history).

Frontend build: `package.json` scripts use `vite build --outDir ../src/main/resources/static --emptyOutDir` to output directly into the static resources directory.

## Constraints

- **Java 8**: No records, no var, no text blocks, no sealed classes, no pattern matching
- **Spring Boot 2.7.18**: Constructor injection only, no field injection
- Dapr SDK requires Java 11+, so Dapr calls use raw HTTP via `RestTemplate`
- LLM uses OpenAI-compatible chat completion API. Default model config comes from `ModelConfigStore.findDefault()`, not application.yml
- All JSON persistence uses Jackson `ObjectMapper`; stores are `synchronized` for thread safety
- `ModelConfig.isDefault` getter/setter must have `@JsonProperty("is_default")` on both to avoid duplicate JSON keys

## API Endpoints

| Endpoint | Description |
|----------|-------------|
| `POST /api/agent/plan` | Create plan (status PLANNING → CONVERSING async) |
| `POST /api/agent/plans/{id}/chat` | Multi-round conversation with LLM |
| `POST /api/agent/plans/{id}/confirm` | Confirm plan, enter COLLECTING phase |
| `POST /api/agent/plans/{id}/execute` | Submit materials, start execution (COLLECTING → EXECUTING) |
| `POST /api/agent/plans/{id}/reject` | Cancel plan |
| `GET /api/agent/plans` | List all plans |
| `GET /api/agent/plans/{id}` | Get plan with task details |
| `GET /api/agent/capabilities` | List all registered agents |
| `POST /api/agent/register` | Register remote agent |
| `DELETE /api/agent/register/{id}` | Unregister remote agent |
| `PATCH /api/agent/register/{id}/approve` | Approve pending agent |
| `PATCH /api/agent/register/{id}/reject` | Reject pending agent |
| `POST /api/agent/register/{id}/heartbeat` | Agent self-reported heartbeat |
| `GET /api/agent/heartbeat/status` | All agents heartbeat status |
| `GET /api/agent/events` | SSE event stream |
| `POST /api/files/upload` | Upload file (multipart, stored in data/uploads/{planId}/) |
| `GET /api/files/download/{filename}` | Download uploaded file |
| `GET /api/capability-catalog` | List capability definitions |
| `POST /api/capability-catalog` | Create capability definition |
| `PATCH /api/capability-catalog/{code}/publish` | Publish/unpublish capability |
| `GET /api/model-configs` | List model configs |
| `POST /api/model-configs` | Create model config |
| `PUT /api/model-configs/{id}` | Update model config |
| `DELETE /api/model-configs/{id}` | Delete model config |
| `PATCH /api/model-configs/{id}/set-default` | Set as default model |
| `GET /api/prompt-configs` | List prompt configs |
| `POST /api/prompt-configs` | Create prompt config |
| `PUT /api/prompt-configs/{id}` | Update prompt config |
| `DELETE /api/prompt-configs/{id}` | Delete prompt config |
| `GET /api/billing/**` | Billing endpoints (accounts, records, pricing, settlement) |
| `GET /api/stats` | Dashboard stats |
| `GET /api/dapr-status` | Dapr sidecar health |

## Agent skills

### Issue tracker

Issues are tracked in GitHub Issues at `griffithsyk/agent-hub`. Uses the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

Default label vocabulary: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context layout. One `CONTEXT.md` + `docs/adr/` at the repo root. See `docs/agents/domain.md`.
