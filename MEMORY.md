# 项目记忆 — 省级智慧医院信息系统（D 盘持久副本）

> 路径：`d:\Study\JAVA\medica-project\hospital`。本文件是项目级记忆的 D 盘持久副本，与 Trae memory 同步更新。

## 1. 核心约束：D 盘优先
**所有项目相关产物必须落在 D 盘**，禁止写入 C 盘（系统级工具缓存除外，见下文）。

### D 盘缓存目录结构
```
D:\cache\
├── npm\      # npm 缓存
├── maven\    # Maven 本地仓库
├── pip\      # pip 缓存
└── temp\     # 临时文件（替代系统 TEMP/TMP）

### D 盘工具目录结构
```
D:\Tools\
├── jdk17\          # JDK 17 (OpenJDK 17.0.20.1 LTS)
├── python39\       # Python 3.9.13 + pip 26.0.1
├── get-pip.py      # pip 安装脚本
└── env-tools.ps1   # 环境变量配置脚本
```

### 配置文件
| 工具 | 配置文件 | 说明 |
|------|---------|------|
| npm | `hospital/frontend/.npmrc` | `cache=D:\cache\npm` |
| Maven | `D:\Study\JAVA\settings.xml` | `<localRepository>D:\cache\maven</localRepository>` |
| pip | `D:\Study\JAVA\pip.ini` | `cache-dir = D:\cache\pip` |
| 环境变量 | `hospital/env.ps1` | 设置 TEMP/TMP/MAVEN_OPTS 等 |

### 使用方式
- PowerShell 前台执行前先 `$env:TEMP="D:\cache\temp"; $env:TMP="D:\cache\temp"`
- npm: `npm.cmd install --cache "D:\cache\npm"`
- Maven: `mvn -Dmaven.repo.local=D:\cache\maven`
- pip: `pip install --cache-dir "D:\cache\pip"`

### 例外说明
Trae 工具自身的 memory 文件（`project_memory.md`/`user_profile.md`）固定写入 `C:\Users\86198\.trae-cn\memory\`，无法迁移。本文件为其 D 盘副本。

## 2. 项目定位
构建省级三甲医院的数智化 HIS+EMR 系统，融合 AI 辅助诊疗。分阶段交付。

## 3. 技术栈
- 前端：React 18 + TS + AntD 5 + Vite 5
- 后端：**Spring Boot 2.7.18 + Java 8**（本机 JDK=1.8.0_161），Maven 3.6
- AI：Python 3.9 + FastAPI（Phase 1 Mock 桩）
- 基础设施：PostgreSQL 15 + Redis 7（Docker Compose），H2 内嵌（dev-lite）
- API 文档：springdoc-openapi 1.7.0
- ⚠️ Phase 2 前升级 JDK17 + SB3（javax→jakarta）

## 4. 环境约束（踩坑）
- **PowerShell 执行策略 Restricted**：profile 加载报错是噪音；npm 用 `npm.cmd`
- **cmd.exe 被禁用**：只能用 PowerShell
- **Java 8 限制**：SB 2.7.18，javax.*，不能用 List.of/Map.of/**String.isBlank()**
- **Docker**：客户端已装（4.88.1/29.7.2），WSL2 内核已装（`wsl --set-default-version 2` 成功）；引擎待 GUI 首次向导完成后启动。配置已预置 `DataFolder=D:\Docker`（settings-store.json）+ `.wslconfig`(内存4GB/2核/交换1GB)。一键配置脚本 `D:\Docker\setup-docker.ps1`（需管理员，幂等，UTF-8 BOM 必须保留否则 PS5 中文乱码解析失败）
- **同文件多处编辑禁止并行**：Edit 工具并行改同一文件会互相覆盖，必须串行

## 5. Phase 1 已交付
- 脚手架 + 预约挂号垂直切片端到端
- 5 实体/仓储/服务/控制器 + 种子数据 + 统一响应 + 全局异常
- 前端：预约挂号/医生工作台(AI联动)/患者360/驾驶舱/登录
- AI：诊断/质控/预警 Mock 桩
- 文档：架构/DB/API 设计

## 6. Phase 2 已交付（2026-08-28）
- **就诊记录 Visit**：实体/枚举(VisitType/VisitStatus)/仓储/服务/控制器；接诊=从预约创建就诊并把预约置 VISITED；就诊号 V+时间戳+随机
- **电子病历 MedicalRecord**：实体(主诉/现病史/既往史/查体/诊断/处置+AI质控评分与问题JSON)/仓储/服务/控制器；病历号 MR+时间戳毫秒
- **AI 质控联动**：`AiClient`(RestTemplate, 3s/8s 超时) 调 ai-service `/ai/emr-qc`；**降级策略：AI 不可用→score=100 + aiAvailable=false，不阻断保存**
- **新端点**：POST /api/visits/start、/api/visits/{id}/complete、GET /api/visits/patient/{id}；POST /api/emr/records、GET /api/emr/records/patient/{id}、/visit/{id}；GET /api/appointments/today?doctorId&status（工作台今日患者）
- **前端**：工作台重写（今日待诊→选中→开始就诊→病历表单→保存出质控评分/报告 Modal→AI诊断一键采纳诊断栏）；Patient360 重写（患者+预约+就诊时间线+病历列表四接口并发查询）；类型/api/emr.ts/mock 数据齐全；版本标识 Phase 2
- **验证**：`mvn clean compile` ✅ exit 0；`tsc --noEmit` ✅ exit 0

## 7. 验证结果
- 后端 `mvn clean compile`：✅ exit 0（Phase 2 含）
- AI `python -m py_compile main.py`：✅ exit 0
- 前端 `npm install` + `tsc --noEmit`：✅ exit 0（Phase 2 含）
- npm 缓存：已落 D:\cache\npm

## 8. 后续待办
- Docker 引擎启动：GUI 首次向导（协议/登录）需人工点一次，之后引擎自动建 docker-desktop 分发（数据将直接落 D:\Docker，因已设 DataFolder）
- Phase 2 剩余：JWT+RBAC、处方/检查申请、Flyway 迁移
- Phase 3：LIS/PACS/药品、AI 接真实模型
- Phase 4：管理决策/患者端/DRGs/安全加固

---

> ⚠️ 上文 Phase 1-2 记录较旧。Phase 3~8 的最新交付记录以 Trae 记忆（`C:\Users\86198\.trae-cn\memory\projects\-d-Study-JAVA-medica-project-hospital--p2-fd3f9fc790661f02a01e\project_memory.md`）为准。

## 9. Phase 8 已交付（2026-08-28 系统管理+运营分析+角色落地页）
- **后端**：`AdminService/AdminController`（用户 CRUD+启停+重置密码 / 科室新建+启停 / 医生新建 / 排班按日查询+一键生成未来 N 天上下午号源，`/api/admin/*`）；`AnalyticsService/AnalyticsController`（近14天预约+收入趋势、近30天科室运营、简化 DRG 按诊断分组：病例数/平均住院日/费用，`/api/analytics/overview`）；`DashboardService` 扩展在院人数/急诊待诊/进行中手术/近效期批次 4 项跨模块实时统计
- **前端**：`Login.tsx` 按 `roleHome` 映射登录后跳角色工作台；`SystemAdmin.tsx`（4 Tab：用户/科室/医生/排班管理）；`Analytics.tsx`（总览卡+双趋势+科室运营+DRG 表）；Dashboard KPI 扩到 10 项真实指标+预警提示卡（替换原硬编码假指标）；`api/admin.ts`+`api/analytics.ts`+types 扩展；菜单/路由 `/system` `/analytics`（仅 ADMIN）
- **验证**：mvn compile exit 0；tsc exit 0；login+6 读接口全 200，建用户/启停/重置密码/生成排班写路径 code=0
- **踩坑**：①Java 8 无 `String.isBlank()`/`List.of()`（Java 9/11+），用 `trim().isEmpty()`/`Arrays.asList`；②JPA 聚合方法名（sum*By...）必须 `@Query` 否则运行时 PropertyReferenceException（compile 不报错）；③工具 shell 无权 kill 用户管理员权限启动的 java 进程（Access denied），需用户在管理员终端 `taskkill /F /PID`
