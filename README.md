# 智慧医院三维可视化运营与 AI 辅助决策平台

以医院真实业务流程为原型的全栈系统，覆盖门诊、急诊、住院、检验、影像、药房、手术麻醉、ICU、护理、互联网医院与运营分析等 **10+ 业务域**。业务数据通过 **Three.js 三维场景**呈现，AI 侧提供心电判读、病历生成、康复计划、资源预测与 **LangGraph 智能随访工作流**。

- 后端：**40 个控制器 / 243 个 REST 接口 / 51 个业务实体**
- AI 侧：**19 个 AI 与智能体接口**，双服务拆分部署
- 三维：**68 个房间 / 24 张床位**，与后端状态 10 秒轮询联动

---

## 技术栈

| 层 | 技术 |
|----|------|
| 前端 | React 18 · TypeScript · Ant Design 5 · Vite 5 · Three.js |
| 后端 | Spring Boot 2.7.18 · Java 8 · Spring Data JPA · springdoc-openapi |
| AI 模型服务 | Python · FastAPI · PyTorch · statsmodels（端口 8000） |
| AI 智能体服务 | Python 3.11 · FastAPI · LangGraph（端口 8001） |
| 存储 | PostgreSQL 15 · Redis 7 · H2（本地默认，PostgreSQL 兼容模式） |
| 编排 | Docker Compose |

---

## 目录结构

```
hospital/
├── backend/                 # Spring Boot 业务后端（:8080）
│   └── src/main/java/com/hospital/
│       ├── controller/      # 40 个 REST 控制器
│       ├── service/         # 业务服务
│       ├── domain/          # 51 个 JPA 实体
│       └── repository/
├── frontend/                # React + TypeScript 前端（:5173）
│   └── src/pages/DigitalTwin/   # Three.js 三维场景
├── ai-service/              # AI 服务
│   ├── main.py              # 模型/规则服务（:8000）
│   ├── app/main.py          # 预测、模型注册、病历、康复计划
│   ├── agent_main.py        # LangGraph 智能体服务（:8001）
│   └── app/agents/          # supervisor + followup_graph
├── spatial/                 # 三维空间模型与设计文档
├── docs/                    # 架构与阶段设计文档
└── docker-compose.yml       # 五服务编排
```

---

## 架构概览

```
浏览器 (React + Three.js)
        │  /api/**
        ▼
Spring Boot 后端 (:8080)
   ├── 业务接口 243 个
   └── /api/ai/* 网关 ──┬──> FastAPI 模型服务 (:8000)
                        └──> LangGraph 智能体服务 (:8001)
```

后端对 AI 调用统一设置 5s 连接 / 30s 读取超时，失败返回 503 并携带原因，**不阻断病历保存等主业务流程**。

---

## AI 能力

| 能力 | 实现 | 说明 |
|------|------|------|
| 心电判读 | PyTorch 双分支网络 | 时域信号 + 时频图双输入，PTB-XL 五分类（NORM/MI/STTC/CD/HYP），输出各类概率与置信度 |
| 病历生成 | DeepSeek + 规则回退 | 依据主诉/现病史生成结构化病历草稿，含质控评分 |
| 康复计划 | 规则模板 + LLM | 按出院诊断匹配康复方案、复诊科室与注意事项 |
| 资源预测 | ARIMA + Holt-Winters | 门诊量、床位、药品需求预测，输出置信区间 |
| 智能随访 | **LangGraph StateGraph** | 风险分层 → 康复计划 → 动态问卷 → 分层随访任务，高危自动人工升级 |
| 多智能体路由 | LangGraph Supervisor | 意图识别后调度 ECG / 病历 / 随访三个 Agent |

### 智能随访工作流

`ai-service/app/agents/followup_graph.py` 使用 `StateGraph` + 条件边 + `thread_id` 检查点：

```
start ──> route_mode ──> assess_risk ──> generate_plan ──> build_questionnaire
                │                                    │
                │ (已有反馈)                          ├─ 高危 ──> escalate (人工复核 + 2h SLA)
                ▼                                    └─ 其余 ──> create_tasks
          check_feedback ──> (异常) escalate                         │
                          └─ (正常) create_tasks ───────────────> finalize
```

- 风险评分融合诊断等级、年龄、合并症与反馈异常，分 high / medium / low 三档
- 随访任务线按风险生成：high `[1,3,7,14,30]`、medium `[3,7,14,30]`、low `[7,30]` 天
- 高危患者追加 `HUMAN_REVIEW` 任务（2 小时 SLA）
- 全程记录 audit 轨迹；同一 `thread_id` 可持续提交反馈

---

## 快速开始

### 方式 A：本地运行（无需 Docker）

```bash
# 1) 后端（默认 H2 内存库 + 种子数据）
cd backend
mvn spring-boot:run
# http://localhost:8080   Swagger: /swagger-ui.html

# 2) 前端
cd frontend
npm install
npm run dev
# http://localhost:5173

# 3) AI 模型服务
cd ai-service
pip install -r requirements.txt
uvicorn main:app --port 8000

# 4) AI 智能体服务（需 Python 3.9+）
pip install langgraph fastapi uvicorn
uvicorn agent_main:app --port 8001
```

### 方式 B：Docker Compose

```bash
docker compose up -d --build
# 前端 http://localhost   后端 :8080   AI :8000   PG :5432   Redis :6379
```

### 可选：启用大模型

未配置密钥时，病历/问卷生成自动回退到确定性规则模板，功能仍可完整演示。

```bash
export DEEPSEEK_API_KEY=你的密钥
```

---

## 主要接口

| 模块 | 示例 |
|------|------|
| AI 网关 | `POST /api/ai/ecg`、`POST /api/ai/medical-record/generate` |
| 智能随访 | `POST /api/ai/followup/start`、`POST /api/ai/followup/{threadId}/feedback` |
| 多智能体 | `POST /api/ai/agent/chat`、`GET /api/ai/agent/health` |
| 三维联动 | `GET /api/twin/metrics`、`/equipment`、`/events`、`/patients`、`/observation-beds` |
| 康复随访 | `POST /api/rehab/generate`、`GET /api/rehab/followups` |

完整文档见 Swagger UI：`http://localhost:8080/swagger-ui.html`

---

## 测试

```bash
# 后端（含急诊床位并发、锁与回滚用例）
cd backend && mvn test

# 随访工作流
python -m unittest ai-service.tests.test_followup_graph
```

---

## 已知限制

- 登录态当前使用服务端内存 Token（重启失效），尚未接入 JWT 与细粒度 RBAC
- 随访检查点使用 `InMemorySaver`，未持久化到数据库，服务重启后会话丢失
- 本地默认 H2 内存库；切换 PostgreSQL 需启用 `dev` profile
- 三维场景仅覆盖 1F 门诊/急诊区域，房间布局为自建演示数据
- ECG 推理依赖本地模型权重文件，仓库未随附
