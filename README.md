# 🏥 省级智慧医院信息系统 (Smart Hospital)

面向省级三甲医院的全流程、数智化医院信息系统。覆盖 HIS + EMR 核心业务、AI 辅助诊疗、管理决策、患者服务，采用微服务混合架构。

> 当前为 **Phase 1**：工程脚手架 + 「预约挂号」垂直切片端到端打通。AI 能力以 Mock 桩接口先行，后续接入真实模型。

---

## 技术栈

| 层 | 技术 | 版本 | 说明 |
|----|------|------|------|
| 前端 | React + TypeScript + Ant Design + Vite | React 18 / AntD 5 / Vite 5 | 响应式、专业 UI |
| 后端 | Spring Boot (Java) | **2.7.18 / Java 8** | ⚠️ 当前本机 JDK=8，Phase 1 采用 SB 2.7.18 保证可运行；**建议升级 JDK 17 + Spring Boot 3.x**（见 `docs/01-architecture.md` 升级路径） |
| AI 服务 | Python + FastAPI | Python 3.9 | Phase 1 为 Mock 桩，后续接 DeepSeek / ECG 模型 |
| 数据库 | PostgreSQL | 15 | 业务数据 |
| 缓存 | Redis | 7 | 高频数据 / 会话 |
| 检索 | Elasticsearch | (Phase 3) | 全文检索，当前未启用 |
| API 文档 | springdoc-openapi | 1.7.0 | Swagger UI |
| 编排 | Docker Compose | — | 一键启动基础设施与服务 |

---

## 目录结构

```
hospital/
├── README.md
├── .gitignore
├── docker-compose.yml          # 基础设施 + 服务编排（PG/Redis/backend/ai-service）
├── docs/                       # 架构 / 数据库 / API 设计文档
├── frontend/                   # React + TS + AntD + Vite
│   ├── package.json
│   ├── vite.config.ts
│   ├── tsconfig.json
│   └── src/
├── backend/                    # Spring Boot (Maven, Java 8)
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main/java/.../hospital/
└── ai-service/                 # FastAPI (Mock 桩)
    ├── requirements.txt
    ├── Dockerfile
    └── main.py
```

---

## 快速开始

### 方式 A：本地立即运行（无需 Docker，后端用内嵌 H2）

> 本项目所有产物、缓存、工具均在 **D 盘**。本机已配置：
> - JDK 8 + Maven 在 `D:\Study\JAVA\jdk1.8` / IDEA 自带 Maven
> - JDK 17 在 `D:\Tools\jdk17`（如需升级 SB 3 时用）
> - Python 3.9 + pip 在 `D:\Tools\python39`
> - 缓存：`D:\cache\{npm,maven,pip,temp}`

#### A.1 一键启动（推荐）

```powershell
# 在项目根目录执行
powershell -ExecutionPolicy Bypass -File .\start-dev.ps1
```

脚本会同时拉起：后端（:8080）、AI 服务（:8000）、前端（:5173）。

#### A.2 手动分步启动

```bash
# 1) 前端
cd frontend
npm install --cache D:\cache\npm
npm run dev          # http://localhost:5173

# 2) 后端（默认 profile，使用内嵌 H2 + 种子数据，无需安装 PG/Redis）
cd ../backend
mvn -Dmaven.repo.local=D:\cache\maven spring-boot:run
# http://localhost:8080   Swagger: /swagger-ui.html   H2 控制台: /h2-console

# 3) AI 服务（Mock 桩）
cd ../ai-service
D:\Tools\python39\python.exe -m pip install --cache-dir D:\cache\pip -r requirements.txt
D:\Tools\python39\python.exe -m uvicorn main:app --reload --port 8000
# http://localhost:8000/docs
```

#### A.3 停止服务

```powershell
powershell -ExecutionPolicy Bypass -File .\stop-dev.ps1
```

### 方式 B：Docker Compose（生产级，需先完成 Docker Desktop 配置）

> Docker Desktop 已安装但**需要先启用 WSL2 + 迁移数据到 D 盘**，一次性配置：
> ```powershell
> # 以管理员身份运行
> powershell -ExecutionPolicy Bypass -File D:\Docker\setup-docker.ps1
> # 如提示需重启，重启后再次运行同一脚本以完成迁移
> ```

#### B.1 一键启动（推荐）

```powershell
powershell -ExecutionPolicy Bypass -File .\docker-up.ps1
```

#### B.2 手动启动

```bash
docker compose up -d --build       # 首次构建约 5-10 分钟
docker compose ps                  # 查看服务状态
docker compose logs -f backend     # 跟踪后端日志
docker compose down                # 停止所有服务
```

启动后：
- 前端：http://localhost （容器内 nginx）
- 后端：http://localhost:8080
- AI 服务：http://localhost:8000/docs
- PostgreSQL：localhost:5432 (hospital / hospital123)
- Redis：localhost:6379

---

## 接口与文档

- 后端 Swagger UI：http://localhost:8080/swagger-ui.html
- 后端健康检查：http://localhost:8080/actuator/health
- AI 服务文档：http://localhost:8000/docs
- AI 健康检查：http://localhost:8000/ai/health
- H2 控制台（仅 dev 模式）：http://localhost:8080/h2-console
- 设计文档：见 [`docs/`](./docs) 目录

---

## 服务清单

| 服务 | 端口 | 描述 |
|------|------|------|
| frontend | 80 (Docker) / 5173 (dev) | React + AntD 前端 |
| backend | 8080 | Spring Boot REST API |
| ai-service | 8000 | FastAPI AI 辅助服务 |
| postgres | 5432 | PostgreSQL 15 业务库 |
| redis | 6379 | Redis 7 缓存 |

---

## 路线图

| 阶段 | 内容 | 状态 |
|------|------|------|
| Phase 0 | 工程脚手架 | ✅ |
| Phase 1 | 预约挂号垂直切片 + 工作台 UI 外壳 + AI Mock | 🚧 进行中 |
| Phase 2 | 门诊/住院/EMR 主流程 + 患者建档 | ⏳ |
| Phase 3 | LIS/PACS/药品物资 + AI 接入真实模型 | ⏳ |
| Phase 4 | 管理决策 / 患者端 / DRGs / 安全加固 / 测试部署 | ⏳ |
