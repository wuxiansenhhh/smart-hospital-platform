# 阶段 5.1：本机运行基线建立与数字孪生最小端到端验收

- 项目路径：`D:\Study\JAVA\medica-project\hospital`
- 执行日期：2026-11-14
- 执行环境：用户本机 Windows 11（非远程沙箱），浏览器为本机安装的 Chrome（headless + CDP 驱动）
- 本阶段目标：让数字孪生系统在本机真实跑起来，而不是停留在"编译通过"

---

## 0. 结论摘要

| 维度 | 结论 |
| --- | --- |
| Git 基线 | PASS（4 次本地提交，无远程、未 push，工作区干净） |
| 后端 Spring Boot | PASS（8080，默认 profile，H2 内存库） |
| 前端 Vite | PASS（5173，`/api` 代理连通） |
| FastAPI | NOT RUN（经核实不属于数字孪生最小链路，未安装/未升级任何 Python 依赖） |
| 登录 + 进入数字孪生 | PASS（真实表单登录，token 写入 localStorage） |
| 园区 GLB | PASS（200，真实渲染） |
| 1F GLB（68 房间 / 24 床 / 4 设备） | PASS（200，真实渲染，68/68 房间列表完整） |
| 房间点击 | PASS |
| 床位点击 | PASS（此前一轮 1267 次点击全部命中房间的"失败"已定位为视角/遮挡问题，非数据或几何错误） |
| 设备点击 | PARTIAL（能选中设备、面板出现，但只显示名称，结构化字段分支不可达） |
| 空白取消选中 | PASS |
| 5 次园区 ↔ 1F 往返 | PASS（每轮 canvas=1、GLB 200、Console 0 错误） |
| 内存泄漏验证 | NOT RUN（未使用内存分析工具，不做结论） |
| 唯一源码修复 | `frontend/src/pages/DigitalTwin/GlbScene.tsx`（canvas 被 React 清空导致 3D 消失） |

一句话结论：**数字孪生在本机第一次真正显示出来了**——登录、园区、1F、房间/床位拾取、反复切换均可复现通过；未通过的是设备详情面板的完整字段，以及所有依赖真实内存工具的性能结论。

---

## 1. Git 基线

### 1.1 仓库状态

| 项 | 结果 |
| --- | --- |
| 初始化前 | 项目目录不存在 `.git` |
| 初始化 | `git init`，默认分支 `master` |
| 远程仓库 | 未配置，未执行任何 `push` |
| 已跟踪文件数 | 439 |
| 当前工作区 | 干净（`git status --short` 无输出） |

### 1.2 提交记录

| Commit | 说明 |
| --- | --- |
| `0802564` | `chore: 建立本地 Git 基线（阶段 5.1 运行验收前快照）` |
| `54bb1ab` | `chore: 纳入 phase4 模型备份快照`（`backup/`，7 个文件，约 3 MB） |
| `8268cde` | `fix(digital-twin): 3D 宿主 DIV 不再承载 React 子节点，避免 canvas 被卸载清空` |
| `3676a41` | `docs(phase5.1): 本机运行基线与数字孪生最小端到端验收报告` |

提交身份使用命令级配置 `-c user.name="Trae" -c user.email="trae@localhost"`，**未修改全局 git config**。

### 1.3 `.gitignore` 内容

```gitignore
# ---------- Java / Maven ----------
target/
*.class
*.jar
*.war
*.ear
hs_err_pid*
replay_pid*
.mvn/wrapper/maven-wrapper.jar

# ---------- Node / Frontend ----------
node_modules/
dist/
dist-ssr/
.vite/
*.local
npm-debug.log*
yarn-debug.log*
yarn-error.log*
pnpm-debug.log*

# ---------- Python ----------
__pycache__/
*.py[cod]
*$py.class
.venv/
.venv*/
venv/
env/
site-packages*/
*.pyd
.pytest_cache/
.mypy_cache/
*.egg-info/

# ---------- IDE ----------
.idea/
*.iml
*.ipr
*.iws
.vscode/
!.vscode/settings.json
*.swp

# ---------- OS ----------
.DS_Store
Thumbs.db
desktop.ini

# ---------- Logs / Temp ----------
logs/
*.log
tmp/
*.tmp

# ---------- 本地环境变量 ----------
.env
.env.local
.env.*.local

# ---------- JVM / Tomcat 运行期临时目录（项目根，非源码） ----------
hsperfdata_*/
tomcat.*/
tomcat-docbase.*/

# ---------- 工具运行时 / 截图 / 补丁 ----------
.trae/
.screenshots/
*.patch
```

其中 `.venv*/`、`site-packages*/`、`*.pyd`、`hsperfdata_*/`、`tomcat.*/`、`.trae/`、`.screenshots/`、`*.patch` 是本阶段新增或补充的条目（防止把 Python 依赖目录、JVM 运行期临时目录与工具产物带进仓库）。

### 1.4 被排除的重要文件类别

| 类别 | 处理 | 说明 |
| --- | --- | --- |
| `node_modules/`、`dist/`、`.vite/` | 排除 | 依赖与构建产物 |
| `target/`、`*.class`、`*.jar` | 排除 | Maven 构建产物 |
| `ai-service/.venv311/`、`ai-service/site-packages311/` | 排除 | 内含第三方包与 `cacert.pem`，非源码 |
| `*.log`、`tmp/`、`hsperfdata_*` | 排除 | 日志与运行期临时文件 |
| `frontend/.env` | 排除 | 本地环境文件（内容仅为 API 地址与 Mock 开关） |
| `.trae/`、`.screenshots/`、`*.patch` | 排除 | 工具产物 |

### 1.5 敏感信息核查结果

- 全仓库扫描 `.env*`、`*.pem`、`*.key`、`*.p12`、`*.jks`：
  - `frontend/.env`（301 字节）**未被提交**，内容仅为 `VITE_API_BASE_URL`、`VITE_AI_SERVICE_URL`、`VITE_USE_MOCK`，**不含任何密钥或口令**。
  - `frontend/.env.docker` 已提交，但三项值均为空，无敏感信息。
  - 唯一存在的 `.pem` 位于 `ai-service/.venv311/Lib/site-packages/pip/_vendor/certifi/` 与 `ai-service/site-packages311/certifi/`，属第三方依赖，已被忽略规则排除。
  - 未发现 `.key` / `.p12` / `.jks`。
- **需要你知悉的既有明文口令**：`docker-compose.yml` 与 `backend/src/main/resources/application-dev.yml` 中含本地开发/容器默认口令（PostgreSQL 默认口令 `hospital123`）。判断为**演示用默认值而非真实生产凭据**，因此：
  - 未擅自修改其内容（遵守"含真实密钥的配置不擅自改"的约束）；
  - 未纳入本报告的明文清单，只做类别说明；
  - 建议后续引入 `.env` + 环境变量注入，在报告中另行登记。
- 未发现真实账号密码、Token、私钥、连接串密钥被提交。

---

## 2. 实际开发环境

| 项 | 版本 / 说明 |
| --- | --- |
| 操作系统 | Windows 11 家庭中文版，NT 10.0.26200 |
| Node.js | v24.19.0 |
| npm | 11.17.0 |
| Java | 17.0.20.1（Microsoft OpenJDK） |
| Maven | 3.6.1 |
| Python（系统） | 3.9.13（`fastapi` / `uvicorn` 均未安装） |
| Python（项目内） | `ai-service/.venv311` = 3.11.9，但该环境同样未安装 `fastapi` / `uvicorn` |
| Git | 2.53.0 |
| 浏览器 | 本机安装的 Chrome，headless 模式 + CDP 远程调试驱动（非远程沙箱浏览器） |

报告中不包含任何密码、Token 或数据库连接密钥。

---

## 3. 服务启动结果

### 3.1 启动拓扑（实际生效）

```
本机 Chrome
   └── Vite Dev Server  http://localhost:5173   （/api 代理 → 8080，/ai 代理 → 8000）
          └── Spring Boot  http://localhost:8080 （默认 profile）
                 └── H2 内存库 jdbc:h2:mem:hospital（MODE=PostgreSQL）
```

FastAPI（8000）与 PostgreSQL（5432）在本链路中**未被使用**。

### 3.2 逐项结果

| 服务 | 状态 | 端口 | 依据 |
| --- | --- | --- | --- |
| Spring Boot 后端 | **PASS** | 8080 | 启动日志 `Started HospitalApplication in 28.145 seconds`；`/actuator/health` = `UP`，`db.status=UP`、组件名 `H2`；`DataSeeder` 完成演示数据初始化 |
| Vite 前端 | **PASS** | 5173 | `VITE v5.4.21 ready in 1076 ms`，`/api` 代理返回 200 |
| FastAPI AI 服务 | **NOT RUN** | 8000 | 未启动；不属孪生最小链路（见 3.3） |
| PostgreSQL | **不需要启动** | 5432 | 默认 profile 使用 H2 内存库；未安装、未创建、未修改任何数据库 |
| Redis | **不需要启动** | 6379 | 本机有 Redis 5.0.14 在监听，但后端 Java 源码中未发现 `RedisTemplate`/`StringRedisTemplate`/`@Cacheable`/`jedis`/`lettuce` 的业务使用；仅 Actuator 健康检查会连它 |

- 后端激活 profile：**默认（无 profile）**，即 `application.yml` 中的 H2 配置；`application-dev.yml`（PostgreSQL）未被激活。
- 启动耗时：后端约 28–33 秒（含 DataSeeder），前端约 1 秒。
- 启动方式：`mvn -B -f backend/pom.xml spring-boot:run` 与 `npm run dev`，未引入新的启动脚本或新依赖。

### 3.3 FastAPI 专项结论

1. **数字孪生页面是否依赖 FastAPI？** 不依赖。`frontend/src/pages/DigitalTwin/**` 中没有任何 `/ai` 请求；`/ai` 只出现在 `frontend/src/api/ai.ts`（AI 辅助功能，与孪生无关）。
2. **登录与 `/api/twin/*` 由谁提供？** 全部由 Spring Boot 提供（`/api/auth/login`、`/api/twin/overview|equipment|events|metrics|patients` 实测均返回 200）。
3. **不启动 FastAPI 能否完成本阶段验收？** 能。本阶段所有浏览器验收项均在 FastAPI 未启动的情况下通过。
4. **是否存在其他可用 Python 环境？** 存在 `ai-service/.venv311`（Python 3.11.9）与 `ai-service/site-packages311`，但两者都未安装 `fastapi`/`uvicorn`（仅 `site-packages311` 里有包目录，未登记为可用解释器环境）。
5. **处理方式**：按约束**不升级 Python、不安装依赖、不重构 AI 服务**；将 AI 服务标记为"未启动的可选服务"，受影响功能仅为 `frontend/src/api/ai.ts` 相关的 AI 辅助能力。

关于 `start-dev.ps1`：脚本三步启动（后端 / FastAPI / 前端）中，第 2 步会因 `D:\Tools\python39\python.exe` 缺少 `uvicorn` 而失败。由于它不阻塞本阶段目标，**本阶段未修改该脚本**，仅在"尚存问题"中登记。

---

## 4. 接口验收结果

以下全部为真实 HTTP 请求（本机直连 8080 或经 5173 代理），未使用 Mock。

| 方式 | 路径 | 认证 | 状态码 | 结果 |
| --- | --- | --- | --- | --- |
| POST | `/api/auth/login` | 否 | 200 | `code=0`，`token` 长度 32，`role=ADMIN` |
| GET | `/api/twin/overview` | `X-Auth-Token` | 200 | 4783 字节，结构正常 |
| GET | `/api/twin/equipment` | `X-Auth-Token` | 200 | 1336 字节 |
| GET | `/api/twin/events` | `X-Auth-Token` | 200 | 10125 字节 |
| GET | `/api/twin/metrics` | `X-Auth-Token` | 200 | 351 字节 |
| GET | `/api/twin/patients` | `X-Auth-Token` | 200 | 1142 字节 |
| GET | `/api/twin/overview` | **无 token** | **400** | 返回空 body。**应为 401**，已记录为问题（未修改鉴权逻辑） |
| GET | `localhost:5173/api/twin/overview` | `X-Auth-Token` | 200 | 代理连通，4783 字节 |
| GET | `localhost:5173/api/twin/equipment` | `X-Auth-Token` | 200 | 代理连通，1336 字节 |
| GET | `/models/campus/hospital-campus.glb`（经 5173） | 否 | 200 | 501,736 字节 |
| GET | `/models/clinical-floor-1f/clinical-floor-1f.glb`（经 5173） | 否 | 200 | 2,618,372 字节 |
| GET | `/actuator/health` | 否 | 200 | `status=UP`，`db=H2 UP`，`redis=UP(5.0.14)` |

登录账号使用 `frontend/src/pages/Login.tsx` 中明示的**演示账号**（admin / 123456），未创建管理员、未猜测密码、未写死任何接口返回值。

---

## 5. 浏览器验收结果

### 5.1 验收方式说明（重要）

- 使用**用户本机安装的 Chrome**，以 `--headless=new` 启动并通过 CDP 驱动（`Page.navigate` / `Runtime.evaluate` / `Input.dispatchMouseEvent` / `Page.captureScreenshot`）。
- 这是本机浏览器访问本机 `localhost`，**不是远程沙箱浏览器**；所有页面渲染、GLB 加载、鼠标点击都发生在本机。
- 局限：全程无人工肉眼确认，结论基于截图 + DOM 文本 + Network 状态。人工复核步骤见第 10 节。

### A. 登录与路由

| 项 | 状态 | 证据 |
| --- | --- | --- |
| 登录页渲染 | PASS | 账号/密码框、演示账号列表正常显示（`p51-01-login.png`） |
| 表单登录 | PASS | 填写 admin/123456 提交，成功跳转系统首页 |
| token 持久化 | PASS | `localStorage.hospital_token` 已写入 |
| 进入数字孪生页面 | PASS | `/digital-twin` 正常渲染 |
| 刷新后路由 | PASS | 刷新 `/digital-twin` 仍停留在该路由，canvas 重新创建，视图回到园区总览（视图状态不持久化，属预期） |

### B. 园区模型

| 项 | 状态 | 证据 |
| --- | --- | --- |
| GLB 请求 | PASS | `hospital-campus.glb` 200 |
| 真实显示 | PASS | 截图可见建筑体块、道路、绿化、地面（`p51-03-campus.png`） |
| canvas 数量 | PASS | 1 |
| 相机/材质 | PASS | 无模型消失、无坐标错位、无底面穿模 |
| KPI 数据 | PASS | 床位 2/8、门诊 29、候诊 5、抢救 3、在院 2、手术中 1、检查 29、危急值 2 等来自真实后端 |
| 建筑下钻 | PASS | 点击门诊综合楼（屏幕 0.48,0.47）后标题变为"门诊楼 · 楼层视图" |

### C. 进入 1F

| 项 | 状态 | 证据 |
| --- | --- | --- |
| GLB 请求 | PASS | `clinical-floor-1f.glb` 200（2.5 MB） |
| 室内模型显示 | PASS | 房间墙体、走廊、病床、设备均可见（`p51-05-floor.png`、`p51-41-closeup2.png`） |
| 房间数量 | PASS | 左侧列表"共 68 / 68 个房间" |
| 聚合楼层标识 | PASS | 存在"聚合医疗演示楼层 · 推导设备摆位"标签 |
| 布局异常 | 未发现房间重叠；24 张床与 4 台设备在数据与 GLB extras 中一一对应（见 5.4） |

### D. 对象拾取与详情面板

| 操作 | 状态 | 证据 |
| --- | --- | --- |
| 点击房间 | PASS | 命中 47 个不同房间，弹窗标题与房间名一致，例如"抢救室 1 / 抢救室"、"检验科候诊区 / 大厅"、"中央候诊厅 / 大厅" |
| 点击床位 | PASS | 命中 `b25-02`（抢救室 1 · 空闲）、`b28-01`（抢救室 4 · 占用）、`b29-03`（留观室 1 · 空闲）、`b32-03`（留观室 4 · 空闲）；面板字段：床位 ID / 所属房间 / 状态 / 状态来源，ID 与 `floor1Beds.ts` 完全一致 |
| 点击设备 | **PARTIAL** | 能命中设备（`EQUIP-CT-001`）并弹出面板，但面板**只有名称**，缺少"设备类型 / 所属房间 / 当前状态 / 状态来源"结构化字段 |
| 点击空白 | PASS | 点击画布背景后，详情面板与弹窗均消失，无残留 |
| extras 解析 | PASS | GLB 节点 extras → three.js `userData` → 面板展示，链路可用 |
| 对象错认 | 未发现房间↔床位错认；设备仅表现为"面板信息不完整" |

**关于"设备详情面板不可达"（与上一轮审计报告一致）的代码事实定位**：

- `twinMapping.ts` 中 `EXAM_ROOM_BINDINGS` 的 `gltfName` 为 `EQUIP-CT-001` / `EQUIP-MRI-001` / `EQUIP-DR-001` / `EQUIP-LIS-001`。
- GLB 中设备节点的 extras `objectId` / `targetObjectId` 实际为 `obj-equip-ct` 等，`displayName` 才是 `EQUIP-CT-001`。
- 详情面板判定条件为 `entry.gltfName === objectId || entry.gltfName === selectedObject.targetObjectId`，**未比较 `displayName`**，因此结构化分支永不命中，退化为只显示 `displayName`。

**本阶段按要求只记录、不修改**（该问题属于设备 ID 体系与业务数据链路范畴，留待后续阶段统一设计）。

**关于上一轮"1267 次点击全部命中房间"的澄清**：本轮以俯视近景与默认楼层视角复测，床位数次被正确命中。结论是——床位的 extras、几何位置、业务 ID 均正确；上一轮失败源于**视角遮挡与缩放不足**（射线落在墙面/地面），不是数据或模型缺陷。

### E. 场景资源与稳定性

| 项 | 状态 | 证据 |
| --- | --- | --- |
| 园区 ↔ 1F 往返 5 次 | PASS | 每轮 canvas 数量恒为 1，两模型每轮均 200 |
| Console 错误 | PASS | 5 轮累计 0 条 error / 0 条未捕获异常 |
| WebGL 错误 | 未发现 | 无 context lost / 无渲染中断 |
| 重复 Canvas / 重复渲染 | 未发现 | 每轮进入后 canvas 数量为 1 |
| GLB 404 / API 5xx / 重复异常请求 | 未发现 | — |
| 明显卡顿 | 未见明显卡顿（首次模型加载有解码等待，属正常） |
| 内存泄漏 | **NOT RUN** | 未使用内存分析工具，不做"通过"结论 |

---

## 6. 修复记录

### 修复 1（唯一源码修改）：3D canvas 被 React 清空

| 项 | 内容 |
| --- | --- |
| 原始问题 | 进入数字孪生后 3D 区域空白（园区与 1F 均出现），`canvas` 数量为 0 |
| 证据 | 生产构建下复现；挂钩 `removeChild`/`remove`/`replaceChildren`/`innerHTML`/`textContent` 后，捕获到 React 删除路径调用 `textContent = ''`，清空了承载 canvas 的宿主 DIV；因此排除 StrictMode（生产构建同样复现） |
| 修改文件 | `frontend/src/pages/DigitalTwin/GlbScene.tsx` |
| 修改内容 | 3D 宿主 DIV 不再承载任何 React 子节点；loading/error 提示层移到宿主 DIV 之外的同级绝对定位节点 |
| 修改原因 | 宿主 DIV 同时承载 React 子节点时，React 在卸载/更新子节点时会清空容器，把命令式 append 的 canvas 一并移除 |
| 修复前 | canvasCount = 0，3D 区域空白 |
| 修复后 | 园区/1F canvasCount = 1；5 次往返稳定；Console 0 错误 |
| Git | 提交 `8268cde`，1 file changed, 5 insertions(+), 1 deletion(-) |

### 配置 2：`.gitignore` 补充

| 项 | 内容 |
| --- | --- |
| 原始问题 | 原忽略规则未覆盖 Python 依赖目录、JVM 运行期临时目录、工具产物 |
| 修改文件 | `.gitignore` |
| 修改内容 | 新增 `.venv*/`、`site-packages*/`、`*.pyd`、`hsperfdata_*/`、`tomcat.*/`、`tomcat-docbase.*/`、`.trae/`、`.screenshots/`、`*.patch`；补充 `.env` 系列 |
| 修改原因 | 避免把依赖目录、运行期临时文件与工具产物提交进仓库 |
| 验证 | `git status --short` 干净；`git ls-files` 中无 `node_modules`/`dist`/`target`/`.venv` |

### 本阶段明确"未修改"的内容

- 数据库表结构、业务数据、DataSeeder 逻辑
- 床位 / 设备 / 医生 / 诊室 ID 体系
- Blender 源模型、GLB 模型、空间映射 JSON
- 三维渲染层架构、房间布局、设备摆位
- 后端鉴权逻辑（无 token 返回 400 的问题只记录）
- `start-dev.ps1`（FastAPI 步骤失败只记录）
- 设备详情面板匹配逻辑（只记录根因）

---

## 7. 性能与构建检查

| 命令 | 目录 | 退出码 | 关键输出 |
| --- | --- | --- | --- |
| `npm run typecheck` | `frontend` | 0 | 无类型错误 |
| `npm run build`（`tsc && vite build`） | `frontend` | 0 | `✓ 3745 modules transformed`，`✓ built in 1m 42s` |
| `mvn -B -f backend/pom.xml compile` | 项目根 | 0 | `BUILD SUCCESS`（16.6 s） |

### 构建产物

| 文件 | Vite 报告 | 磁盘大小 |
| --- | --- | --- |
| `dist/assets/index-DEcl_BY_.js`（主包） | 2,084.87 kB（gzip 648.39 kB） | 2058 KB |
| `dist/assets/index-BnfcegZS.js`（数字孪生懒加载 chunk） | 679.62 kB（gzip 178.04 kB） | 666.2 KB |
| `dist/assets/index-Bn_Bg3Ts.css` | 3.16 kB | 3.1 KB |
| `dist/models/clinical-floor-1f/clinical-floor-1f.glb` | — | 2557 KB |
| `dist/models/campus/hospital-campus.glb` | — | 490 KB |
| `dist` 总计 | — | **5774.7 KB / 6 个文件** |

- Vite chunk size warning：**存在**（`Some chunks are larger than 500 kB after minification`）。
- Three.js 是否重复打包：**没有重复**。`WebGLRenderer` / `OrbitControls` / `GLTFLoader` 仅出现在 `index-BnfcegZS.js`（数字孪生懒加载 chunk）中；主包中无 Three.js。
- 主包 2 MB 的主要组成（按出现频次抽样）：`recharts`、`react-dom`、`axios` 及 antd 组件——即"首页即加载全部业务页面依赖"导致。
- 处理方式：本阶段**只分析不改造**，未做代码分包、未替换依赖。

---

## 8. 最终状态表

| 项目 | 状态 |
| --- | --- |
| Git 本地基线 | PASS |
| 敏感信息核查 | PASS（无真实密钥入库；已记录既有本地默认口令） |
| 后端启动（8080 / H2） | PASS |
| 前端启动（5173） | PASS |
| FastAPI（8000） | NOT RUN（非孪生必需） |
| PostgreSQL（5432） | NOT RUN（本阶段不需要） |
| Redis（6379） | NOT RUN（本阶段不需要） |
| 登录接口 | PASS |
| `/api/twin/*` 5 个接口 | PASS |
| 无 token 鉴权返回码 | FAIL（返回 400，预期 401；仅记录） |
| Vite `/api` 代理 | PASS |
| 登录页渲染与表单登录 | PASS |
| 进入数字孪生 + 刷新路由 | PASS |
| 园区 GLB 加载与显示 | PASS |
| 1F GLB 加载与显示（68 房间） | PASS |
| 建筑下钻 | PASS |
| 房间点击 | PASS |
| 床位点击 | PASS |
| 设备点击 | PARTIAL（可选中，面板字段不完整） |
| 空白取消选中 | PASS |
| 5 次场景往返稳定性 | PASS |
| 内存泄漏 | NOT RUN |
| `npm run typecheck` | PASS |
| `npm run build` | PASS（含 chunk > 500 kB 警告） |
| `mvn compile` | PASS |
| 真实人工 Chrome 复核 | NOT RUN（见第 10 节，需你本人执行） |

---

## 9. 尚存问题

### 启动与环境

1. `start-dev.ps1` 第 2 步（FastAPI）会失败：`D:\Tools\python39\python.exe` 缺少 `uvicorn`/`fastapi`。不影响孪生链路，但会让"一键启动"看起来失败。
2. 后端与前端进程随启动终端关闭而退出，没有守护机制（本阶段为验收临时启动，未引入进程管理）。
3. 默认口令 `hospital123` 仍以明文存在于 `docker-compose.yml` / `application-dev.yml`（本地开发默认值）。

### 后端

4. 未携带 token 访问 `/api/twin/overview` 返回 **400** 而非 401，与"未认证"语义不符。

### 前端 / 浏览器

5. 设备详情面板结构化字段不可达（`gltfName` 与 `objectId` 不属于同一 ID 空间）。
6. 床位/设备在小尺寸、斜视角下难以点中：不是数据问题，是可点性（pick 目标过小、墙体遮挡）问题，实际使用中会影响体验。
7. 视图状态不持久化：刷新 `/digital-twin` 回到园区总览。

### 业务数据链路

8. 床位使用静态演示数据（`floor1Beds.ts`），与住院 `Bed` 实体未打通。
9. 设备 ID 存在多套体系（GLB `objectId` / 映射表 `gltfName` / 业务 `equipment.id`）。
10. 1F 为"聚合医疗演示楼层"，物理归属为演示入口，非真实建筑楼层。

### 性能

11. 主包 2058 KB（gzip 648 KB），首屏依赖过重。
12. 无内存/长时运行性能数据，不能声称无泄漏。

---

## 10. 需要你本人在 Chrome 中复核的操作

以下项目 Trae 无法替代人工确认（尤其是视觉与手感），建议按顺序执行：

1. 启动后端：项目根执行 `mvn -B -f backend/pom.xml spring-boot:run`，等待日志出现 `Started HospitalApplication`。
2. 启动前端：`frontend` 目录执行 `npm run dev`，浏览器打开 `http://localhost:5173`。
3. 用演示账号 `admin / 123456` 登录，进入"数字孪生"。
4. 园区页：确认建筑、道路、绿化显示正常；滚轮缩放、拖拽旋转是否顺手；点击门诊综合楼是否下钻到"门诊楼 · 楼层视图"。
5. 1F 页：确认房间、病床、CT/DR 等设备可见；拖动旋转时是否出现墙体闪烁或模型消失。
6. 点击任意一张病床，确认右下角面板显示"床位 bXX-XX / 所属房间 / 状态 / 状态来源"。
7. 点击 CT 设备，确认是否**只显示 `EQUIP-CT-001` 名称**（预期复现本报告的 PARTIAL）。
8. 点击画布空白处，确认面板与弹窗关闭。
9. 园区 ↔ 楼层来回切换 5 次，观察是否卡顿、是否出现黑屏、浏览器控制台是否报错。
10. 打开 F12 → Performance/Memory 观察反复切换后的 JS 堆大小（这一项本阶段未做，需要工具与人判断）。

---

## 11. 下一阶段建议（仅提优先级，不开始）

| 优先级 | 事项 | 依据 |
| --- | --- | --- |
| P0 | 统一"设备"的拾取 ID 口径（`objectId` / `gltfName` / 业务 ID），让设备详情面板可展示状态 | 本阶段唯一 PARTIAL 项，且属于可视化正确性问题 |
| P0 | 未认证访问返回 401（而非 400） | 接口语义与安全基线 |
| P1 | 提升床/设备可点性（放大拾取包围盒或加拾取代理体，不改模型） | 本阶段实测"斜视角难命中" |
| P1 | 床位静态数据 ↔ 住院 Bed 实体打通 | 业务数据链路 |
| P2 | 首屏包体拆分（antd/recharts 按需、页面级分包） | 主包 2058 KB |
| P2 | `start-dev.ps1` 与 AI 服务的可选化/依赖检查 | 一键启动体验 |
| P3 | 长时运行与内存基线测试 | 本阶段 NOT RUN |

---

## 12. 附：实际修改文件清单

| 文件 | 类型 | 是否提交 |
| --- | --- | --- |
| `frontend/src/pages/DigitalTwin/GlbScene.tsx` | 源码修复（canvas 被清空） | 是（`8268cde`） |
| `.gitignore` | 忽略规则补充 | 是（`0802564` 基线内） |

除此之外**未修改任何源码、模型、映射 JSON、数据库结构和配置**。用于诊断的 CDP 脚本与截图均位于项目之外（`D:\cache\temp\`），未进入仓库。
