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
cd frontend && npm run build # Build → src/main/resources/static/

# Run built JAR
java -jar build/libs/agent-hub-0.1.0-SNAPSHOT.jar

# Run with Dapr sidecar
dapr run --app-id agent-hub --app-port 8080 --dapr-http-port 3501 --resources-path dapr/components -- java -jar build/libs/agent-hub-0.1.0-SNAPSHOT.jar
```

## Architecture

Generic multi-agent orchestration platform. The Master Agent has zero business logic — all capabilities come from registered sub-agents. UI is in Chinese (zh-CN).

### Core Flow

```
User Intent → MasterAgentService.createPlan()
  → LLM planning (qwen-vl-plus via OpenAI-compatible API) or auto-pipeline from agent declarations
  → Topological sort by dependency graph
  → executePlan() dispatches tasks to sub-agents

Sub-agent execution paths (chosen per-task):
  1. HTTP callback (remote agents with callbackUrl)
  2. Dapr pub/sub (when agent.dapr.enabled=true)
  3. In-process (Spring beans implementing SubAgent)
```

### Agent Registration (two types)

- **BUILTIN**: Java classes implementing `SubAgent` interface, registered at startup via `AgentConfig`. Default `status=ONLINE`.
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

### Data Persistence

All data is file-based JSON in `data/`:
- `capability-definitions.json` — published capability catalog (must exist before remote agents register)
- `remote-agents.json` — registered remote agents
- Other stores (TaskStore, VerificationStore) are in-memory only

`StoreConfig` creates all store beans and triggers `load()` on startup.

### Key Classes

| Class | Role |
|-------|------|
| `MasterAgentService` | Plan creation, topological execution, three dispatch modes |
| `AgentRegistry` | Single source of truth for all agents, selection/bidding, approve/reject |
| `HeartbeatMonitorService` | Heartbeat status tracking, probe logic, status aggregation |
| `HeartbeatProbeScheduler` | `@Scheduled` periodic probe of remote agents |
| `RemoteAgentStore` | File-based JSON persistence for remote agents |
| `CapabilityDefinitionStore` | File-based JSON persistence for capability catalog |
| `SubAgentDispatcher` | Dapr async dispatch with CompletableFuture |
| `TaskStore` | In-memory plan/task storage, SSE emitters |
| `GlobalExceptionHandler` | Catches all unhandled exceptions, returns JSON error |

### Frontend Structure

Vue 3 + Element Plus (light theme). Views:
- **DashboardView** — Stats cards, heartbeat monitoring panel (10s auto-refresh), trend chart, SSE event stream
- **AgentPlansView** — Plan list with loading state
- **AgentPlanView** — Dual mode: plan creation (`/agent/plan`) or plan detail (`/agent/plan?id=xxx`)
- **AgentCapabilitiesView** — Registered agents (renamed to "商户智能体"), shows merchant name
- **CapabilityCatalogView** — CRUD for capability definitions with publish/unpublish
- **DaprStatusView** — Dapr sidecar health

Composables: `useApi` (HTTP client), `useEventSource` (SSE with max 50 events history).

## Constraints

- **Java 8**: No records, no var, no text blocks, no sealed classes, no pattern matching
- **Spring Boot 2.7.18**: Constructor injection only, no field injection
- Dapr SDK requires Java 11+, so Dapr calls use raw HTTP via `RestTemplate`
- LLM config uses OpenAI-compatible endpoint (qwen-vl-plus model) configured in `application.yml`
- All JSON persistence uses Jackson `ObjectMapper`; stores are `synchronized` for thread safety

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
