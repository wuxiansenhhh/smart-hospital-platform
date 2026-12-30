# 智慧医院 AI 应用与数据治理平台

> Smart Hospital AI Platform
>
> 一个基于 Spring Boot + React + Python AI 服务的全栈医院信息化平台，集成 RAG 知识库问答、Text-to-SQL 自然语言查询、数据治理中心、统一智能体调度与 AI 监控。所有演示数据均为**合成数据**，不含真实患者隐私。

[English](#english-summary) | [启动教程](#windows-本地启动教程) | [测试报告](#真实测试与评估结果) | [面试题](docs/interview)

---

## 项目背景与业务场景

传统医院信息系统（HIS）能管理日常业务数据，但普遍缺乏智能化辅助能力：医务人员查阅制度需翻阅纸质或散落的文档、业务人员做统计需依赖信息科编写固定 SQL、数据质量问题缺乏自动发现机制。本项目在保留原有 HIS 业务功能的基础上，叠加三个 AI 应用模块，探索医疗信息化场景下的大模型落地路径：

1. **RAG 知识库问答**：将医院制度文档向量化，医务人员以自然语言提问，系统检索相关片段并生成带引用来源的答案
2. **Text-to-SQL 数据分析**：业务人员用自然语言描述统计需求，大模型生成经过安全校验的只读 SQL 并返回表格结果
3. **数据治理中心**：基于规则引擎自动扫描数据质量问题（缺失/重复/异常/跨表不一致），并对敏感字段脱敏展示

## 核心功能

| 模块 | 功能 | 关键实现 |
|---|---|---|
| RAG 知识库 | 文档上传、分块、向量化、混合检索、问答带引用 | BGE-small-zh 512维 + BM25 + RRF + pgvector |
| Text-to-SQL | 自然语言→SQL→表格结果 | DeepSeek 生成 + 三层安全校验 + 只读账户 |
| 数据治理 | 规则引擎扫描、质量评分、脱敏、报告 | JdbcTemplate 只读扫描 + 四类规则 |
| 统一智能体 | 意图路由、工具调度、医疗安全标记 | LLM 路由 + 工具注册表 + 执行轨迹 |
| AI 监控 | LLM 调用统计、评估指标展示 | 真实运行数据聚合 |
| 认证 | JWT 无状态认证、RBAC 角色权限 | jjwt HS256 |

## 技术栈

- **后端**：Spring Boot 2.7 + Spring Data JPA + H2/PostgreSQL + jjwt
- **前端**：React 18 + TypeScript + AntD 5 + Vite
- **AI 服务**：Python 3.10 + FastAPI + sentence-transformers + psycopg2 + DeepSeek API
- **数据库**：PostgreSQL 16 + pgvector（向量检索）
- **嵌入模型**：BAAI/bge-small-zh-v1.5（512维，CPU 运行）

## 系统架构图

```mermaid
flowchart TD
    FE[前端 React 5173] -->|HTTP /api| BE[Spring Boot 后端 8080]
    BE -->|JWT 认证| AUTH[AuthInterceptor]
    BE -->|代理| AIService[Python AI 服务 8002]
    BE -->|JPA| BizDB[(业务库 H2/PG)]
    AIService -->|向量检索| PGV[(PostgreSQL pgvector)]
    AIService -->|Text-to-SQL| RO[(hospital_ro 只读账户)]
    AIService -->|LLM生成| LLM[DeepSeek API]
    subgraph AI服务
        RAG[RAG 检索]
        T2S[Text-to-SQL]
        AGENT[统一智能体]
        MON[监控统计]
    end
    AIService --> RAG & T2S & AGENT & MON
```

## RAG 核心调用流程

```mermaid
sequenceDiagram
    participant U as 用户
    participant F as 前端
    participant B as 后端代理
    participant P as Python服务
    participant R as pgvector
    participant L as DeepSeek
    U->>F: 提问"挂号时间"
    F->>B: POST /api/knowledge/ask
    B->>P: 代理转发
    P->>P: BGE嵌入问题
    P->>R: 余弦相似度检索 top3
    R-->>P: chunks
    P->>P: 阈值0.60门控过滤
    P->>L: 带资料生成答案
    L-->>P: 答案+引用
    P-->>B: {answer, sources}
    B-->>F: 返回展示
```

## Text-to-SQL 核心调用流程

```mermaid
flowchart LR
    Q[自然语言问题] --> LLM[DeepSeek生成SQL]
    LLM --> V[安全校验: SELECT-only<br/>表白名单<br/>敏感字段拦截]
    V -->|通过| RO[hospital_ro只读执行]
    V -->|拒绝| ER[返回安全拦截原因]
    RO --> R[表格结果]
```

## 智能体调度流程

```mermaid
flowchart TD
    Q[用户问题] --> SC[医疗安全检查]
    SC -->|诊断类| HC[标记需人工确认]
    SC --> IR[LLM意图路由]
    IR -->|制度类| RAG[RAG工具]
    IR -->|统计类| SQL[Text-to-SQL工具]
    RAG & SQL --> TR[执行轨迹记录]
    TR --> OUT[结果+trace返回]
```

## 数据库及安全设计

| 账户 | 权限 | 用途 |
|---|---|---|
| `rag_owner` | RAG 库属主 | 建表/索引 |
| `hospital_ro` | **仅 SELECT** | Text-to-SQL 执行（写/DDL 被 PG 拒绝） |

- 密码全部从 `.env` 读取（已 gitignore），不硬编码
- SQL 三层防护：应用层校验 + 数据库只读账户 + LLM prompt 限定
- 敏感字段（身份证/电话）应用层拦截 + 数据库脱敏

## 真实测试与评估结果

> 以下数字均来自真实运行，非编译通过。指标口径明确。

### RAG 检索评估（39 条小规模合成评估集，34 有答案 + 5 无答案）

> 以下 Recall@K / MRR 仅针对 **34 条有答案问题**计算（分子=期望文档是否进入前 K 名），5 条无答案问题不计入检索召回，单独统计拒答。

| 检索方案 | Recall@3 | Recall@5 | MRR | 平均延迟 |
|---|---|---|---|---|
| BM25 关键词 | 0.971 (33/34) | 0.971 (33/34) | 0.907 | 258ms |
| **BGE 语义（默认方案）** | 1.000 (34/34) | 1.000 (34/34) | 0.956 | 394ms |
| BM25+BGE 混合 RRF | 0.971 (33/34) | 1.000 (34/34) | 0.929 | 657ms |

- **默认方案选择**：依据上述真实评估，BGE 语义检索在 Recall@3 与 MRR 上最优，因此作为默认；混合 RRF 保留用于对比，不强制采用。
- **无答案问题拒答**：5 条无答案问题（知识库中确无答案）经双层门控全部正确拒答，拒答率 **5/5 = 100%**（检索层余弦相似度阈值 0.60 + 生成层证据充分性判断）。
- **已知限制（如实）**：在 5 条有答案问题抽样中，有 2 条被阈值误拒，**有答案误拒率 2/5 = 40%**（小样本抽样，反映 precision/recall 权衡；阈值仅在开发集调参，未在最终验收集反复调参）。
- **HNSW 向量索引**：已在 pgvector 中创建，但当前语料规模（102 个文本块）下未实测出检索加速收益，不对索引加速效果作任何性能承诺。

### Text-to-SQL 评估（30 条真实 DeepSeek 生成）

- SQL 执行成功率：**100%（30/30）**——注意这是"SQL 能执行"，**不等同于查询结果正确率**
- 平均执行延迟：5ms（hospital_ro 只读）
- 安全测试：DELETE/DROP/多语句/越权表/pg_sleep/敏感字段 **全部拦截**

### 数据治理评估（63 行合成数据）

- 预先植入 9 个问题的检出率：**100%（9/9）**——不代表所有业务场景均能准确检测
- 扫描耗时 3.8ms

### 基线回归

- **103/103 原有测试全部通过**（JWT 升级零回归）

## Windows 本地启动教程

### 前置依赖
- JDK 17、Maven 3.8+
- Node.js 16+（npm）
- Python 3.10
- PostgreSQL 16（含 pgvector 扩展）

### 步骤 1：配置环境变量
```bash
cd ai-service
cp .env.example .env   # 编辑 .env，填入真实数据库密码与 DEEPSEEK_API_KEY
```
> 数据库密码与 API Key 只写入本地 `.env`（已被 .gitignore 排除），绝不提交。

### 步骤 2：创建 Python 虚拟环境（首次）
```bash
cd ai-service
python -m venv .venv310
.venv310/Scripts/activate
pip install -r requirements.txt
# 若 BGE 模型下载慢，设置镜像：
# set HF_ENDPOINT=https://hf-mirror.com
```

### 步骤 3：注入 JWT_SECRET（后端启动必需）
后端采用 fail-fast 设计，缺少有效 JWT_SECRET（≥32字符）会拒绝启动。
```powershell
# PowerShell（当前会话）
$env:JWT_SECRET = "你的强随机密钥至少32个字符"
```
> 此密钥仅用于本地演示，**不可作为生产部署默认凭据**。

### 步骤 4：按顺序启动四个服务
```bash
# ① 确认 PostgreSQL 已运行（5432 端口）

# ② 启动 AI 服务（端口 8002）
cd ai-service
.venv310/Scripts/python.exe rag_main.py

# ③ 启动后端（端口 8080，需已设置 JWT_SECRET）
cd backend
mvn spring-boot:run

# ④ 启动前端（端口 5173）
cd frontend
npm install   # 首次
npm run dev
```
> 也可直接运行项目根目录的 `start-dev.ps1` 一键启动（会自动注入开发占位 JWT_SECRET）。

### 步骤 5：访问系统
- 浏览器打开 http://localhost:5173
- 登录账号：**admin / 123456**
- ⚠️ 该账号密码仅用于本地合成数据演示，**严禁作为实际部署的默认凭据**，生产环境必须修改。

## 项目目录说明

```
hospital/
├── backend/          Spring Boot 后端
│   ├── controller/  业务控制器 + AI代理网关
│   ├── service/     AuthService(JWT), DataQualityService
│   ├── security/    JwtTokenProvider
│   └── domain/      JPA 实体
├── frontend/        React 前端
│   └── src/pages/   KnowledgeBase/NlQuery/DataGovernance
├── ai-service/      Python AI 服务
│   ├── app/rag/     解析/分块/嵌入/pgvector存储/检索/生成
│   ├── app/text2sql/ SQL安全引擎
│   ├── app/agents/  统一智能体调度
│   ├── app/monitoring/ 监控API
│   └── rag_main.py  FastAPI 入口
├── docs/            验收报告 + 面试学习材料
└── spatial/        三维可视化素材
```

## 已知限制及未完成事项（如实）

1. 无答案误拒率 40%（阈值权衡）
2. HNSW 已建但未验证加速收益（数据量小）
3. 统一智能体为轻量状态机 + LLM 意图路由，**非完整 LangGraph 多智能体架构**
4. Docker Compose 未实际运行验证
5. 操作审计日志表未建（JWT 已做）
6. ECG 模型推理未深度集成进智能体
7. 浏览器截图未生成（渲染器节流），用 URL+内容长度作证据

## AI 辅助开发说明

本项目由开发者使用 AI 编程工具（Trae）辅助完成。所有代码、配置、测试结果均基于真实运行验证，关键缺陷（如 SQL 校验器误判、RAG 拒答门控）通过真实测试发现并修复，非 AI 自动生成的虚构结果。

---

<a id="english-summary"></a>
## English Summary

**Smart Hospital AI Platform** — a full-stack hospital information system (Spring Boot + React + Python FastAPI) that adds three AI modules on top of a legacy HIS: RAG knowledge-base QA (BGE embeddings + pgvector + BM25 hybrid retrieval), Text-to-SQL analytics (DeepSeek-generated SQL with three-layer security and a read-only DB role), and a data-governance center (rule-based quality scanning with masking). A lightweight LLM-routed agent dispatches tasks to the right tool, flagging medical-diagnosis questions for human confirmation. All data is synthetic; no real patient information is used.

> 面向不同岗位的项目描述与指标口径说明，见 [docs/interview/RESUME.md](docs/interview/RESUME.md)；系统学习与面试材料，见 [docs/interview/LEARNING.md](docs/interview/LEARNING.md)。
