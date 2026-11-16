# 阶段 6.2A：演示型急诊留观床位领域模型设计与实施方案

- 项目：医院数字孪生系统（求职演示型）
- 项目根目录：`D:\Study\JAVA\medica-project\hospital`
- 分支：`feature/phase6.1-observation-bed-link`（当前 HEAD `f91a1f2`）
- 编写日期：2026-11-15
- 文档版本：**v1.3（第三轮审查修订稿 + 第四轮 SQL 核查）**，逐项修订记录见第 15 节
- **文档性质：只读设计。本阶段未修改任何实体、仓储、Service、Controller、前端代码、数据库 Schema、数据库记录、DataSeeder、bedBindings.json、GLB/Blender。**

标记约定：

| 标记 | 含义 |
| ---- | ---- |
| 【已存在】 | 当前代码中已经实现，可直接复用 |
| 【建议新增】 | 本设计建议新增的实体 / 字段 / 接口 / 文件 |
| 【需要修改】 | 已有代码需要调整 |
| 【暂不实施】 | 已评估但本阶段不落地，记录理由 |

---

## 0. 结论摘要

**推荐方案：B′ = 新增床位资源实体 `EmergencyBed` + 留观记录关联 `bedId` + 轻量床位状态日志表；不引入独立的「床位分配记录」表。**

一句话理由：

> 在本系统里，**一条 `EmergencyObservation` 记录本身就是一次床位占用**，它已经带有 `bedId / admitTime / dischargeTime / status`。再建一张 `EmergencyBedAssignment` 只会把同一次占用存两遍，形成两个真相源。真正缺少的是「床位资源」这一层——它有编号、房间、可用状态和检修状态，与患者无关。

由此得到六条硬约束（全部可被自动化脚本或启动自检验证）：

1. **占用是推导出来的**：`displayStatus = 存在有效留观记录 ? OCCUPIED : operationalStatus`，不额外持久化 OCCUPIED，杜绝「状态字段说有病人、记录表说没有」的矛盾。
2. **可用/清洁/停用是显式存储的**：`operationalStatus ∈ {AVAILABLE, CLEANING, OUT_OF_SERVICE}`，空闲不是「查不到患者」的同义词。
3. **演示编号是命题，不是推断**：`OBS-29-01` 这一套编号由**单一真源 JSON** 声明，前后端产物由脚本生成；它不被描述为真实医院床号，也不再依赖「b29-01 → 留观-01」这种序号巧合。
4. **演示数据必须显式开启**：默认关闭；只有 `demo` profile **且** `app.demo-data.enabled=true` 才加载，`!prod` 不再是判据，普通 `dev`（真实 PostgreSQL）绝不自动写入演示患者。
5. **并发与原子性不靠「Service 里记得校验」**：同一 `visit` 与同一床位**双锁 + 唯一约束列**；转住院在**单事务**内完成「住院登记 → 关闭留观 → 释放床位 → 写日志」，任一步失败全部回滚。
6. **数据库层有真外键和语义约束**：Java 层继续用 `Long`，但 `bed_id` 必须有真实 FK（共 3 条）、唯一约束、`CHECK` 与索引，并由**启动自检**逐条确认列级关系，不依赖 `ddl-auto` 的推断结果。

交付后的演示闭环（6.2F 验收目标）：

```
点击空床 → 选择急诊待接诊患者 → 收住留观 → 3D 变红 + 面板显示匿名患者/入观时间
        → 记病程 → 离观 → 3D 变黄（清洁中） → 清洁完成 → 3D 变绿（可用）
```

---

## 1. 第一部分：当前急诊业务架构复核

本节的每一条都给出实际文件与行号依据；所有结论仅描述**现状**，不代表设计目标。

### 1.1 急诊相关实体与代码位置【已存在】

| 实体 | 文件 | 关键字段 |
| ---- | ---- | -------- |
| `EmergencyTriage` | [EmergencyTriage.java](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/EmergencyTriage.java) | `triageNo`(unique) / `patientId` / `nurseId` / 生命体征 / `triageLevel` / `greenChannel` / `score` / `rationale` / `triageTime` |
| `EmergencyVisit` | [EmergencyVisit.java](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/EmergencyVisit.java) | `visitNo`(unique) / `triageId`(非空) / `patientId`(非空) / `doctorId` / `status` / 病历字段 / `outcome` / `visitTime` / `doctorTime` / `endTime` |
| `EmergencyRescue` | [EmergencyRescue.java](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/EmergencyRescue.java) | `rescueNo` / `visitId` / `patientId` / 抢救人员与记录 / `status` / 绿色通道节点时间；**无任何 bed / room 字段**（已 grep 确认） |
| `EmergencyObservation` | [EmergencyObservation.java](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/EmergencyObservation.java) | `obsNo`(unique) / `visitId`(非空) / `patientId`(非空) / **`bedNo`(自由文本, length=16)** / `obsDiagnosis` / `obsProgress` / `admitTime` / `dischargeTime` / `status` / `dischargeDestination` / `createdAt` |
| `Patient` | [Patient.java](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/Patient.java) | `name` / `gender` / `idCard`(unique, 非空) / `phone` / `birthDate` / `address` / 过敏史 / 既往史 |
| `Bed`（住院） | [Bed.java](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/Bed.java) | `bedNo`(unique) / `wardName` / `deptId` / `deptName` / `status`(EMPTY/OCCUPIED/CLEANING) / `occupiedBy`；**无 roomId / sceneBedId / 楼层 / 建筑** |

### 1.2 十个问题的逐条回答

**Q1. `EmergencyObservation` 的完整业务字段和生命周期是什么？**

字段见上表。生命周期由 `ObservationStatus`（[枚举](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/enums/ObservationStatus.java)）表达：

```
创建（OBSERVING，默认值 @Column 初始化）
   ├─ discharge(DISCHARGED, 去向) → 回家
   └─ discharge(ADMITTED, 去向)   → 转住院
```

注意：实体本身**没有 `updatedAt`**，也没有状态变更时间之外的时间戳（只有 `admitTime` / `dischargeTime` / `createdAt`）。

**Q2. 一条记录如何创建？**

唯一创建入口是 [EmergencyRescueService#admit](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/service/EmergencyRescueService.java#L196-L219)，由 `POST /api/emergency/observation`（[Controller L106-109](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/controller/EmergencyRescueController.java#L106-L109)）调用；前端 [EmergencyDepartment.tsx L355](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/EmergencyDepartment.tsx#L355) 的「收住留观」弹窗传入 `{visitId, bedNo, obsDiagnosis, obsProgress}`，其中 **`bedNo` 是自由文本输入框**（[L877](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/EmergencyDepartment.tsx#L877)，placeholder 为「如：留观-01」）。另有一条种子数据直接 `save()`（[DataSeeder L977-985](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/init/DataSeeder.java#L977-L985)）。

**Q3. 入观、离观、转住院分别执行什么业务操作？**

| 动作 | 实现 | 实际副作用 |
| ---- | ---- | ---------- |
| 入观 | `EmergencyRescueService#admit` | 新建 obs（`OBSERVING`）；把 `EmergencyVisit.status` 改为 `OBSERVING`、`outcome=OBSERVATION` |
| 离观 | `#discharge(obsId, dest, note)` [L237-244](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/service/EmergencyRescueService.java#L237-L244) | 写 `dischargeTime=now()`、`status=dest`、`dischargeDestination`；**不更新 visit、不释放任何床位、不校验 dest 合法性** |
| 转住院 | `EmergencyService#transferToInpatient` [L303-330](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/service/EmergencyService.java#L303-L330) | 调 `InpatientService.admit` 生成住院记录并占用住院 `Bed`；把 visit 置为 `COMPLETED / ADMISSION`；**完全不知道留观记录的存在**，留观记录会永远停在 `OBSERVING` |

> 这是一处真实的业务缺口：转住院后留观记录不会被关闭，`/api/twin/observation-beds` 会继续把它算成「在观」。6.2 必须修复。

**Q4. 是否存在并发创建多条有效留观记录的可能？**

**存在，且当前没有任何防护。**

- `emergency_observation` 上只有 `obs_no` 唯一约束，`bed_no` **无唯一约束**；
- `admit()` 没有「该床是否已有在观记录」的检查，也没有「该 visit 是否已在观」的检查；
- 没有任何 `@Lock` / 乐观锁 / 数据库部分唯一索引。

**Q5. `Patient` 与 `EmergencyObservation` 的真实关联方式是什么？**

裸 id 关联：`patientId` 为 `Long`，**没有 `@ManyToOne`、没有数据库外键**（项目整体风格即如此，见 `EmergencyVisit` / `EmergencyRescue`）。返回明细时由 Service 逐条 `patientRepository.findById` 回填 `@Transient patientName`。

**Q6. 当前 `bedNo` 的读写位置有哪些？**

| 读 / 写 | 位置 |
| ------- | ---- |
| 写 | `EmergencyRescueService#admit`（`req.getBedNo()`） |
| 写 | `DataSeeder#seedEmergency`（`"留观-01"`） |
| 读 | `TwinService#observationBeds`（分组、去重、`unassignedBedNoCount`） |
| 读 | 前端 `index.tsx` 的 6.1 面板（`resolveBedBinding` → `records.find(r => r.bedNo === boundBedNo)`） |
| 读 | `EmergencyDepartment.tsx` 留观表「床位」列（`dataIndex: 'bedNo'`） |

**Q7. 是否有其他业务代码依赖 `bedNo` 字符串？**

除上表外没有。没有按 `bedNo` 前缀/包含关系做分支的代码，也没有其他模块（住院、手术、检验）读取该字段。

**Q8. 原有住院 `Bed` 如何设计和使用？**

`BedStatus` 仅三值 `EMPTY / OCCUPIED / CLEANING`（[枚举](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/enums/BedStatus.java)），占用信息存在 `occupiedBy`。使用方式（[InpatientService](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/service/InpatientService.java#L45-L126)）：

- `admit`：`status != EMPTY` 则拒绝；通过则置 `OCCUPIED` + `occupiedBy`；
- 转床：原床置 `CLEANING` + `occupiedBy=null`，新床置 `OCCUPIED`；
- 出院：床位置 `CLEANING` + `occupiedBy=null`。

**Q9. 是否存在可直接复用的床位资源状态管理机制？**

**部分可借鉴，但不能直接复用**：

- 可借鉴：`status != EMPTY` 的前置校验、转床/出院时置 `CLEANING` 的处理习惯；
- 不可复用：`Bed` 没有 `roomId`、没有 `sceneBedId`、没有楼栋楼层、`bedNo` 是住院病区编号（`01-01 ~ 02-04`），语义是住院床位；强行复用会把急诊留观床混进住院床位统计（`/twin/metrics` 的床位占用率）。

**Q10. 当前 `/api/twin/observation-beds` 是否存在需要兼容的接口使用方？**

| 使用方 | 用途 |
| ------ | ---- |
| [frontend/src/api/twin.ts L160](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/api/twin.ts#L160) `getTwinObservationBeds()` | 唯一调用封装 |
| [useCampusData.ts L37](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/DigitalTwin/hooks/useCampusData.ts#L37) | 10s 轮询 |
| [index.tsx L283-352](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/DigitalTwin/index.tsx#L283-L352) | 留观床详情面板 |
| `spatial/tools/verify-bed-binding.mjs --api` | 校验脚本 |

**没有任何第三方或后端内部调用**，因此可以在同一分支内平滑升级（保留旧字段一个阶段即可）。

### 1.3 其他影响设计的关键现状

| 事实 | 证据 | 对设计的影响 |
| ---- | ---- | ------------ |
| 种子数据仅在「科室表为空」时全量执行一次 | [DataSeeder L179-184](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/init/DataSeeder.java#L179-L184) | 新增演示数据必须自带独立幂等守卫，不能依赖全量重跑 |
| 种子使用 `Random(42)` + `LocalDateTime.now()` + 随机时分 | `seedEmergency` 内部 `random.nextInt(6)` 等 | 现有时刻**不是**严格固定值；新演示数据必须用固定偏移，不引入随机 |
| 种子患者姓名由随机姓氏池拼接，idCard 为伪格式 `110101...` | [L421-443](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/init/DataSeeder.java#L421-L443) | 新演示患者需要可判别的 `DEMO` 前缀证件号，且不复用随机患者 |
| 数据库为 H2 内存库（默认）/ PostgreSQL（dev），`ddl-auto: update`，无 Flyway / Liquibase | [application.yml L13-16](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/resources/application.yml#L13-L16)、[application-dev.yml L10-12](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/resources/application-dev.yml#L10-L12)、pom 无迁移依赖 | 加表/加可空列可自动生效；NOT NULL、部分唯一索引不会被自动添加 |
| Spring Boot 2.7.18 / Java 8 / Hibernate 5.6 | [pom.xml L10-L21](file:///d:/Study/JAVA/medica-project/hospital/backend/pom.xml#L10-L21) | 全量 `findAll()` + 内存过滤仍是现有风格；Java 8 语法（无 `record`、无 `var` 在 lambda 中滥用） |
| 前端静态床位数据包含虚构患者姓名与诊断 | [floor1Beds.ts L12-52](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/DigitalTwin/data/floor1Beds.ts#L12-L52)（如 `刘丽 / 急性胃肠炎`） | 6.2 之后留观床的「患者/状态」必须来自后端，静态值不得继续展示 |
| `GlbScene` 只做拾取与相机拟合，**不按状态给床位着色** | [GlbScene.tsx](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/DigitalTwin/GlbScene.tsx) 全文无颜色逻辑 | 「三维颜色联动」目前并不存在，需要 6.2E 真正实现 |
| 按状态着色的旧实现在 `TwinScene.tsx`，但**该组件未被任何页面引用** | 全仓仅 `TwinScene.tsx` 自身出现该符号 | 属于历史残留；6.2 不复活它，也不删除它（避免无关改动） |
| GLB 中 24 张床 = 24 个根节点 + 432 个可拾取组件，**432 个 mesh 共用 9 个 material** | 本阶段离线解析 GLB JSON chunk 实测 | 直接改 material 会「一改全改」，必须按床位克隆材质后着色 |
| 后端无任何自动化测试目录 | `backend/src/test` 不存在 | 6.2F 需要新建最小测试基建，或用现有 Node 校验脚本承担回归 |
| 仅有 `application.yml` 与 `application-dev.yml`，**不存在 `application-prod.yml`**；`app:` 配置块已用于 AI/Agent 服务地址 | [application.yml L49-52](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/resources/application.yml#L49-L52) | 演示数据开关挂在 `app.demo-data.enabled` 下，默认 `false`；不要用 profile 名称做安全边界 |
| dev profile 连接**真实 PostgreSQL**（`jdbc:postgresql://localhost:5432/hospital`）+ Redis | [application-dev.yml L1-23](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/resources/application-dev.yml#L1-L23) | 绝不能在 dev 下自动写入演示患者与留观记录 |
| `Patient.idCard` 为 `varchar(18) unique not null`，**无 `@Pattern` 格式校验** | [Patient.java L37-38](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/Patient.java#L37-L38) | `DEMO` + 14 位数字正好 18 字符，可直接满足长度与唯一约束，无需改校验规则 |

---

## 2. 第二部分：`EmergencyBed` 床位资源模型设计【建议新增】

### 2.1 设计原则

1. **资源与过程分离**：床位长期存在，留观记录是过程；床位状态不能塞进留观记录，患者信息也不能塞进床位表。
2. **能推导的不存储**：占用（OCCUPIED）永远由「是否存在有效留观记录」推导。
3. **必须显式存储的才存储**：AVAILABLE / CLEANING / OUT_OF_SERVICE 是人工决策结果，必须落库并带时间戳与原因。
4. **演示数据可识别**：`demoData` 字段 + 编号前缀（`OBS-`）+ 患者 `DEMO` 证件号，形成三重可判别标记。

### 2.2 实体字段（逐项评估）

| 字段 | 建议 | 类型 / 约束 | 说明 |
| ---- | ---- | ----------- | ---- |
| `id` | 采纳 | `Long` 自增主键 | 与项目其他实体一致 |
| `bedNo` | 采纳，改名 `bedNo`（列 `bed_no`） | `varchar(16)` **unique not null** | 演示编号 `OBS-29-01`（9 字符，符合 16 上限）；唯一约束在此表，**不再依赖 `EmergencyObservation.bedNo` 的唯一性** |
| `bedType` | 采纳 | `varchar(16)` not null | 本阶段固定 `OBSERVATION`；6.3 抢救床复用同一实体时取值 `RESCUE` |
| `areaCode` | 采纳 | `varchar(16)` not null | 急诊区域编码，本阶段固定 `ED-OBS`（急诊留观区） |
| `sceneRoomId` | 采纳（**由 `roomCode` 更名**） | `varchar(16)` not null | 三维空间房间标识 `f1-r29 ~ f1-r32`，与 `space-objects.json` 的 `roomId` 同值。**它只是空间侧标识，不是已证实的后端业务房间号**；6.4 接入真实房间业务时另设 `businessRoomId`，两者不得混用 |
| `sceneBedId` | **必须新增（用户列表外的关键字段）** | `varchar(16)` **unique not null** | `b29-01` 等；这是三维与业务之间的唯一锚点，缺了它仍然只能靠字符串/序号推断 |
| `operationalStatus` | 采纳 | 枚举 `varchar(16)` not null | `AVAILABLE / CLEANING / OUT_OF_SERVICE`，**不含 OCCUPIED** |
| `statusReason` | 建议新增 | `varchar(255)` | 停用原因（如「床栏损坏待维修」）、清洁原因；AVAILABLE 时为 null |
| `statusChangedAt` | 建议新增 | `LocalDateTime` | **仅**记录 `operationalStatus` 的最近一次变更时间（清洁/停用/恢复），**不**代表「变成 OCCUPIED」的时间 |
| `demoData` | 采纳 | `Boolean` not null default `false`（Java 字段默认值） | 表明该床位资源本身是演示资源；**不得**作为返回患者信息的唯一依据（见 8.1）。默认为 `false`：资源实体不应默认宣称自己是演示数据，演示床位由 6.2C 的 Seeder 显式置 `true`。**注意**：`false` 目前只是 JPA 实体字段初始化值，不等同于数据库列 `DEFAULT FALSE`（见 10.2 说明） |
| `createdAt` | 采纳 | `LocalDateTime`，`@PrePersist` | |
| `updatedAt` | 采纳 | `LocalDateTime`，`@PreUpdate` | 项目现有实体普遍缺少该字段；本实体必须补上，否则无法回答「这条床位数据什么时候变的」 |

**不采纳的字段**：

| 提案 | 不采纳理由 |
| ---- | ---------- |
| `currentPatientId` | 与「占用由留观记录推导」冲突，会产生两个真相源 |
| `occupiedObservationId` | 同上；查询 `observation` 即可，冗余字段必然漂移 |
| `roomId`（与 `sceneRoomId` 并存） | 两者语义完全重合，只保留 `sceneRoomId`；前端静态映射里已有的 `roomId` 由生成脚本写入，不落库第二份 |
| `currentStatusChangedAt`（把 OCCUPIED 的时间也塞进来） | OCCUPIED 不持久化，其发生时间由 `emergency_bed_status_log` 的 `ASSIGNED` 事件表达（见 5.4） |

### 2.3 是否需要独立的床位分配记录表

**不需要。** 三条理由：

1. **语义重合**：一条 `EmergencyObservation` 的存活区间 `[admitTime, dischargeTime)` + `bedId` 就是一次完整的床位分配；再造一张表需要同步维护两张表的状态，属于自找不一致。
2. **历史已保留**：离观/转住院只是把 `status` 从 `OBSERVING` 改掉并写 `dischargeTime`，记录不删除，因此「历史占用」天然可查。
3. **单人开发成本**：每增加一张需要事务同步的表，6.2D 的状态操作就要多一层校验与回滚测试，收益低于风险。

**但需要一张「床位资源状态日志」表**（见 2.4），因为它记录的是**资源侧**的运营动作（清洁、停用、恢复），这些动作不产生任何留观记录，无处可记。

### 2.4 `EmergencyBedStatusLog`（轻量审计表）【建议新增】

| 字段 | 类型 | 说明 |
| ---- | ---- | ---- |
| `id` | Long PK | |
| `bedId` | Long not null | 关联 `emergency_bed.id`（裸 id，与项目风格一致） |
| `sceneBedId` | varchar(16) not null | 冗余快照，便于日志可读 |
| `eventType` | varchar(24) not null | `ASSIGNED` / `RELEASED` / `CLEANING_COMPLETED` / `OUT_OF_SERVICE` / `RESTORED` |
| `fromStatus` | varchar(16) | 展示态：AVAILABLE / OCCUPIED / CLEANING / OUT_OF_SERVICE |
| `toStatus` | varchar(16) | 同上 |
| `observationId` | Long | 与留观记录关联（ASSIGNED / RELEASED 时非空） |
| `reason` | varchar(255) | 操作原因 |
| `operatorId` | Long | 操作人（沿用 `X-Auth-Token` 解析出的用户） |
| `changedAt` | LocalDateTime not null | 事件时间 |

索引：`(bed_id, changed_at)`；外键：`bed_id → emergency_bed(id)`、`observation_id → emergency_observation(id)`，均 `ON DELETE RESTRICT`（日志不能因删床/删记录而消失）。日志表**不存患者任何字段**，`observationId` 只用于回溯业务动作，不承担患者信息职责。

> 本表的两条外键与 observation 的 `bed_id` 外键都由 10.2 / 10.4 的显式 DDL 建立，并由启动自检第 5~7 项逐条断言「引用列 → 被引用表.列」关系（`ddl-auto` 不会为裸 `Long` 字段生成外键）。

用途：面板可展示「最近 5 条床位操作」，让「状态可追溯」不是口号；同时为 6.2F 的自动化验收提供断言依据（例如离观后必须出现一条 `RELEASED` 且 `toStatus=CLEANING`）。

【暂不实施】独立的 `emergency_bed_assignment` 表（理由见 2.3）。

---

## 3. 第三部分：`EmergencyObservation` 关联设计【需要修改】

### 3.1 字段变更

| 变更 | 内容 | 兼容策略 |
| ---- | ---- | -------- |
| 新增 | `bedId` (`bed_id BIGINT NULL`) + 外键 `fk_obs_bed → emergency_bed(id)` + 索引 `(bed_id, status)` | 可空，历史数据为 null，不破坏现有行 |
| 新增 | `activeBedId` (`active_bed_id BIGINT NULL`, **UNIQUE**) | 在观时等于 `bedId`，结束置 null；用可移植的「可空唯一列」实现「一床最多一条在观记录」 |
| 新增 | `activeVisitId` (`active_visit_id BIGINT NULL`, **UNIQUE**) | 同上，用于「一次就诊最多一条在观记录」 |
| 新增 | 表级 CHECK `ck_obs_active_consistency` | 强制 `activeBedId=bedId`、`activeVisitId=visitId`、在观必未离观、已结束必清空；同时放行 `bedId=null` 的 6.1 历史记录（见 10.2） |
| 保留 | `bedNo` (`bed_no varchar(16)`) | 降级为**冗余快照**：由 `EmergencyBed.bedNo` 写入，供旧查询/导出使用；不再接受前端直接传入 |
| 新增 | `demoData` (`demo_data BOOLEAN NOT NULL DEFAULT FALSE`) | 该留观记录是否为演示数据；**是返回演示诊断的唯一依据之一**（另一个是患者 `DEMO` 证件号） |
| 保留 | `patientId` / `visitId` | 非空不变；演示数据的 `visit` / `patient` 必须是真实存在的行（见 7.3） |
| 不新增 | `updatedAt` | 留观过程的时间由 `admitTime / dischargeTime / status` 表达；病程内容变更不做审计（本阶段范围外） |

`activeBedId` / `activeVisitId` 的维护规则（只允许通过实体方法变更，禁止业务代码直接 set）：

```java
void markActive()   { activeBedId = bedId; activeVisitId = visitId; }   // 创建 / 恢复在观
void markClosed()   { activeBedId = null;  activeVisitId = null; }      // 离观 / 转住院
```

> 这两个列是**数据库层的硬保证**，与 3.3 的行锁形成双保险：即使将来有人绕过 Service 直接写库，重复在观也会被唯一约束拒绝。
>
> **但 UNIQUE 只能防重复，不能防「值写错」**：它不保证 `activeBedId == bedId`、`activeVisitId == visitId`，也不保证已结束记录清空 active 字段。因此 v1.2 增加表级 `CHECK` 约束 `ck_obs_active_consistency` 来闭合这层语义（完整表达式与三种合法形态见 10.2 / 10.4），并由启动自检验证其存在。
>
> **v1.3 修补 SQL 三值逻辑漏洞**：只写 `active_bed_id = bed_id` 是不够的——当 `active_bed_id` 为 NULL 时等式结果为 UNKNOWN，而 CHECK 约束**允许 UNKNOWN 通过**。因此有效在观分支必须同时显式声明 `active_bed_id IS NOT NULL`、`active_visit_id IS NOT NULL`，已结束分支必须显式 `status IN ('DISCHARGED','ADMITTED')` 而不是 `status <> 'OBSERVING'`。

### 3.2 关联方向与一致性

- 关联方向：`EmergencyObservation.bedId → EmergencyBed.id`（多对一语义，裸 id）。
- **Java 层不做 JPA `@ManyToOne`**：与项目现有风格保持一致，避免懒加载 / `open-in-view=false` 下的序列化陷阱。
- **数据库层必须有真外键**：Java 用 `Long`，DDL 用 `FOREIGN KEY (bed_id) REFERENCES emergency_bed(id)`。两者不矛盾——「对象模型轻量」不等于「数据可以悬空」。
- **不允许 `bedNo` 与 `bedId` 指向不同床位**：写入时由 Service 单向赋值（`obs.setBedId(bed.getId()); obs.setBedNo(bed.getBedNo());`），且 `admit` 接口不再接收 `bedNo` 原文。
- **外键建立后的行为**：`emergency_bed` 行不允许被删除（`ON DELETE RESTRICT`）；演示数据重置走整库重建（H2 内存）或显式清理脚本，不做「删床保记录」的骚操作。

### 3.3 并发分配防护：双锁 + 双唯一列 + CHECK

**问题不只是「两个人抢同一张床」，还有「同一次就诊被同时分配到两张床」。** 仅锁床位无法覆盖后者，因为两个请求锁的是**不同床位**。

#### 3.3.1 锁顺序（固定，不允许颠倒）

```
① 事务开始（@Transactional(rollbackFor = Exception.class)，PROPAGATION_REQUIRED）
② SELECT ... FOR UPDATE 锁定 EmergencyVisit（按 visitId）
③ SELECT ... FOR UPDATE 锁定 EmergencyBed（按 sceneBedId）
④ 校验：床 operationalStatus == AVAILABLE
⑤ 校验：该床无有效在观记录
⑥ 校验：该 visit 无有效在观记录
⑦ 插入 observation，同时写入 activeBedId / activeVisitId（由 `ck_obs_active_consistency` 校验三者一致）
⑧ 提交（唯一约束与 CHECK 在提交时兜底）
```

**为什么这个顺序不会死锁**：所有写路径统一按「visit → bed」取锁，不存在先锁 bed 再锁 visit 的代码路径，锁等待图不可能成环。T1/T2/T3 需要同时锁 visit 与 bed，取锁顺序固定；T4/T5/T6（清洁完成、停用、恢复）只锁 bed 一把锁，不可能参与环。

#### 3.3.2 四层防护

| 层 | 措施 | 落点 |
| -- | ---- | ---- |
| 事务层 | 两把锁与三项校验在**同一事务**内；异常一律回滚 | 6.2D `EmergencyBedService` |
| 行锁层 | 先锁 `visit` 再锁 `bed`（`@Lock(PESSIMISTIC_WRITE)`，H2 与 PostgreSQL 均支持 `FOR UPDATE`）；`lockVisit` 属于 `EmergencyVisitRepository`，`lockBed` 属于 `EmergencyBedRepository` | 6.2B / 6.2D |
| 校验层 | 床位状态、床位在观、就诊在观三项都查；命中即 `throw new BusinessException(...)`，中文原因可直接展示 | 6.2D |
| 唯一约束层 | `active_bed_id` / `active_visit_id` 可空唯一列（见 3.1）；并发穿透时由数据库拒绝「重复在观」 | 6.2B |
| CHECK 层 | `ck_obs_active_consistency` 拒绝「active 与原始关联不一致 / 已结束仍保留 active / 在观却有离观时间」；UNIQUE 只防重复，不防写错值 | 6.2B |

#### 3.3.3 四种并发场景的预期结果

| 场景 | 并发行为 | 预期结果 |
| ---- | -------- | -------- |
| A. 两个请求抢同一张床 | 第二个阻塞在 `FOR UPDATE`；第一个提交后第二个读到「床位已被占用」 | 只产生 1 条在观记录，另一个返回 400 |
| B. 同一 visit 同时申请两张不同床 | 两个请求锁同一 visit，第二个阻塞；第一个提交后第二个在 ⑥ 失败 | 只产生 1 条在观记录；另一张床仍 AVAILABLE |
| C. 两个 visit 分别申请两张不同床 | 锁不同 visit / 不同 bed，互不等待 | 两条都成功，两张床都 OCCUPIED |
| D. 同一请求重复提交（误点/重试） | 第二次命中 ⑤/⑥，或触发 `active_*` 唯一约束 | 返回 400，不产生重复记录 |
| **E. 入观与转住院同时操作同一 visit**（v1.3） | 两者都先 `lockVisit`，后到者阻塞；先到者提交后，后到者重新查询有效留观记录再决策 | 只允许一种合理结果：<br>① 入观先成功 → 转住院随后关闭该留观并完成住院（最终 `ADMITTED` + 床位 CLEANING）；<br>② 转住院先成功 → 入观因「该就诊已结束」被拒。<br>**禁止**「已住院 + 仍存在有效留观」或「住院登记完成但留观仍 OBSERVING」 |

> A/B/D/E 必须在 6.2F 写成**真实并发测试**（双线程 + `CountDownLatch` 同时起跑），不能用「串行调用两次」冒充并发验证。

### 3.4 患者离观 / 转住院后如何释放

```
离观（回家）      → obs.status=DISCHARGED, dischargeTime=now
                  → bed.operationalStatus=CLEANING, statusChangedAt=now
                  → log(RELEASED, OCCUPIED→CLEANING)
转住院            → 复用 InpatientService.admit（占用住院 Bed）
                  → obs.status=ADMITTED, dischargeTime=now
                  → bed.operationalStatus=CLEANING
                  → log(RELEASED, OCCUPIED→CLEANING)
```

> **v1.3：`DISCHARGED` 与 `ADMITTED` 的入口严格分离**。普通离观接口只能产生 `DISCHARGED`；`ADMITTED` 只能由 `transferToInpatient` 在住院登记成功后写入。`EmergencyRescueService#closeByVisit` 保留内部设置 `ADMITTED` 的能力，但**不得**被普通 Controller 直接调用。

关键修复：`EmergencyService#transferToInpatient` **必须**在转住院成功后关闭该 visit 对应的在观记录并释放急诊留观床，否则会出现「患者在住院部、留观床仍显示占用」的矛盾。职责划分：关闭留观由 `EmergencyRescueService#closeByVisit(visitId, ADMITTED, ...)` 负责，释放床位与写日志由 `EmergencyBedService#releaseByVisit(...)` 负责，二者均加入 `transferToInpatient` 的同一事务，不重复实现。

> **v1.2 修订：删除 `cleaningRequired` 快捷分支**。无论是离观回家还是转入住院，释放后的床位**一律**进入 `CLEANING`，必须再通过 `POST /cleaning/complete` 才能恢复 `AVAILABLE`。系统不存在任何「OCCUPIED → AVAILABLE」的直达路径，也不存在可以跳过清洁的请求参数或前端按钮。

> 「是否需要清洁」**不再由请求参数表达**：v1.2 已删除 `cleaningRequired`。清洁是医院感染控制的固定环节，床位释放后只有一条路径——`OCCUPIED → CLEANING → AVAILABLE`。

#### 3.4.1 转住院的事务边界（必须原子）

当前实现的问题：`EmergencyService#transferToInpatient` 调用 `InpatientService.admit` 后**既没有关闭留观，也没有释放床位**。修复后必须满足以下顺序与原子性：

```java
// EmergencyService（对外入口，事务边界在此）
@Transactional(rollbackFor = Exception.class)
public void transferToInpatient(Long visitId, Long bedId /* 住院床位 */, ...) {
    // 0) 入口第一把锁：锁定急诊就诊（与入观/离观互斥）
    EmergencyVisit visit = emergencyVisitRepository.lockVisit(visitId);
    // 1) 查询当前有效留观记录（可能不存在）
    EmergencyObservation active = emergencyObservationRepository.findActiveByVisitId(visitId);
    // 2) 若存在在观，第二把锁：锁定该留观对应的急诊床位
    EmergencyBed obsBed = (active != null) ? emergencyBedRepository.lockBed(active.getBedId()) : null;
    // 3) 第三把锁：住院床位（在 InpatientService.admit 内部校验 EMPTY 并占用）
    inpatientService.admit(...);            // 失败 → 抛异常 → 整个事务回滚
    // 4) 关闭该 visit 的急诊留观记录（若存在）
    emergencyRescueService.closeByVisit(visitId, ADMITTED, "...");
    // 5) 急诊留观床 → CLEANING（统一进入清洁流程，无跳过分支）
    // 6) 写 emergency_bed_status_log（RELEASED）
    emergencyBedService.releaseByVisit(visitId, ADMITTED, "...");
    // 7) visit → COMPLETED / ADMISSION
}
```

**锁顺序（v1.3 补充，与入观统一）**：

```
EmergencyVisit  →  EmergencyBed（若存在在观）  →  住院 Bed
```

- 与 `admit` 的 `visit → bed` 完全同序，因此「入观」与「转住院」争抢同一 visit 时不会死锁，只会有一个先拿到锁；
- 没有有效留观记录时，跳过第二把锁，直接锁住院 Bed（仍先锁 visit）；
- `InpatientService.admit` 只访问住院 `Bed` 与 `InpatientAdmission`，**不得反向去锁 `EmergencyVisit` / `EmergencyBed`**；6.2B 需审查该方法确认这一点；
- 若未来新增其它跨模块流程，也必须遵守「急诊 visit → 急诊 bed → 住院 bed」的全序，禁止任何路径先锁住院 bed 再锁急诊资源。

事务规则（逐项对应审查意见）：

| 要求 | 设计 |
| ---- | ---- |
| 先完成住院侧校验 | `InpatientService.admit` 内部先校验住院床位状态，再落库 |
| 与入观互斥 | 入口第一把锁为 `lockVisit(visitId)`；入观同样先锁 visit，因此两者串行，不会出现「已住院 + 又生成有效留观」 |
| 住院登记成功后才关闭留观 | 顺序固定为「1 → 2/3/4」，不得提前 |
| 住院登记失败 | 抛异常，事务回滚 → 留观仍 `OBSERVING`、急诊床位仍 OCCUPIED、**不写**成功释放日志 |
| 后续步骤失败 | 同一事务回滚，住院登记一并撤销，不留下半完成状态 |
| 传播行为 | 外层 `EMERGENCY_TRANSFER` 使用 `PROPAGATION_REQUIRED`；`releaseByVisit` 使用**默认 REQUIRED**（加入同一事务），**禁止** `REQUIRES_NEW`——否则释放日志会在住院登记回滚后仍被提交 |
| 自调用陷阱 | `EmergencyBedService` 为独立 Bean，不通过 `this` 调用，避免 Spring 代理失效导致 `@Transactional` 不生效 |
| 幂等 | 若该 visit 的在观记录已被关闭，`releaseByVisit` 直接返回（不报错、不重复写日志），保证重复点击安全 |

> **验收必须包含「住院登记失败」用例**：故意传入已占用的住院床位，断言留观记录仍为 `OBSERVING`、床位仍为 OCCUPIED、日志表无新增行。

### 3.5 如何防止业务记录与床位状态互相矛盾

| 矛盾场景 | 防护 |
| -------- | ---- |
| 床 CLEANING / OUT_OF_SERVICE 却有在观记录 | 分配时校验 `operationalStatus == AVAILABLE`；停用/清洁前置校验「无在观记录」 |
| 床 AVAILABLE 却有在观记录 | 不可能由服务产生；由校验脚本把此类数据判为 FAIL（防止手工改库后无人发现） |
| 已离观记录仍占用床位 | 查询口径固定为 `status=OBSERVING AND dischargeTime IS NULL`（6.1 已建立），释放动作与状态变更在同一事务 |
| 转住院后留观仍「在观」 | 见 3.4 的修复 |

---

## 4. 三种方案比较与推荐

### 4.1 方案对比

| 维度 | A. 维持 `bedNo` 自由文本 + 绑定配置 | B. 新增 `EmergencyBed` + `Observation.bedId` | C. `EmergencyBed` + `EmergencyBedAssignment` |
| ---- | ---------------------------------- | -------------------------------------------- | -------------------------------------------- |
| 数据一致性 | 差：无唯一约束、无状态校验，`留观-01` 可被任意字符串替代 | 好：床号唯一、状态机集中校验 | 好，但多一张表需要与 observation 双向同步，风险更高 |
| 数据库复杂度 | 最低（0 张新表） | 低（1 张新表 + 1 列 + 1 张日志表） | 高（2 张新表 + 双写事务） |
| 历史记录保留 | 有（observation 本身） | 有（observation + 状态日志） | 有，但与 observation 重复 |
| 状态推导能力 | 无：只能反查字符串 | 强：资源状态显式 + 占用推导 | 强，但需三张表 join |
| 并发安全 | 无 | **visit + bed 双行锁 + 双唯一列，数据库级兜底** | 需额外保证 assignment 与 observation 一致 |
| 对现有业务影响 | 0（但问题不解决） | 中：改 `admit`、`discharge`、`transferToInpatient`、TwinService | 高：同上 + assignment 生命周期 |
| 扩展能力（抢救床/房间/设备） | 弱 | 强：`bedType`、`areaCode` 天然可扩 | 强但负担重 |
| 单人实施难度 | 低 | **中（可拆 5 个小阶段）** | 高 |
| 是否满足「不能只涂颜色」 | 否 | **是** | 是 |

### 4.2 推荐：B′（B 方案 + 轻量日志表 + 数据库约束，不含独立分配表）

理由（按重要性排序）：

1. **本次问题的本质是「缺一层资源模型」，不是「缺一张关联表」**。`bedNo` 自由文本导致 6.1 只能全部标 `UNCONFIRMED`；补上 `EmergencyBed` 后，编号、房间、状态都有了归属。
2. **C 的额外表与 `EmergencyObservation` 语义重复**：一次留观 = 一次占用，再建分配记录只会制造两个真相源，与本次「所有业务关系必须有明确的数据模型」的目标相反。
3. **B 的改动量可控且可增量上线**：新增表不触碰旧数据；`bedId` 可空；旧接口字段保留一个阶段；6.2B~6.2F 每步都能独立验收与回滚。
4. **B 为 6.3~6.6 留了正确的接口**：`bedType` 让抢救床复用同一实体；`sceneRoomId` 让 6.4 房间业务映射可以按空间房间聚合床位（6.4 再补 `businessRoomId`）；`sceneBedId` 让 6.6 统一数据层可以用同一锚点串联空间与业务。

【暂不实施】给 `EmergencyBed` 增加病区、科室、责任护士等住院属性——留观床不需要，且会让 6.3/6.4 误以为可以跨模块共用。

---

## 5. 第五部分：床位状态机

### 5.1 概念分层（必须分开）

| 概念 | 载体 | 是否持久化 |
| ---- | ---- | ---------- |
| 床位资源是否可用 / 清洁 / 停用 | `EmergencyBed.operationalStatus` | **是** |
| 床位当前是否被分配 | 是否存在有效 `EmergencyObservation` | **否（推导）** |
| 患者是否处于留观状态 | `EmergencyObservation.status == OBSERVING` | 是 |
| 床位展示状态 | 上述两者合成 | 否（API 计算） |

### 5.2 状态集合

```
persisted operationalStatus:  AVAILABLE | CLEANING | OUT_OF_SERVICE
derived  displayStatus:       AVAILABLE | OCCUPIED | CLEANING | OUT_OF_SERVICE
```

推导规则（唯一实现点，后端一处）：

```java
displayStatus = (activeObservation != null) ? OCCUPIED : operationalStatus;
```

若出现 `activeObservation != null && operationalStatus != AVAILABLE`（只可能来自手工改库或并发缺陷），API 返回 `dataConsistency: "CONFLICT"` 并在面板标红提示，**不静默修正**。

### 5.3 允许的状态转换

> **v1.3：`T2` 与 `T3` 的入口不可互换**。`POST /api/emergency/observations/{id}/discharge` 只允许 `destination=DISCHARGED`；传入 `ADMITTED` 直接 400。`ADMITTED` 只能由 `transferToInpatient` 在住院登记成功后产生，防止「只改状态、不办住院」。

| # | 转换 | 触发操作 | 前置条件 | 副作用 |
| - | ---- | -------- | -------- | ------ |
| T1 | AVAILABLE → OCCUPIED | 收住留观 | 床 `operationalStatus=AVAILABLE`；无有效在观记录；该 visit 无在观记录 | 新建 observation；visit → OBSERVING；日志 `ASSIGNED` |
| T2 | OCCUPIED → CLEANING | 离观（回家） | observation 存在且 `OBSERVING` | `dischargeTime=now`、`status=DISCHARGED`；床 → CLEANING；日志 `RELEASED` |
| T3 | OCCUPIED → CLEANING | 转住院 | observation 存在且 `OBSERVING`；住院登记成功 | `status=ADMITTED`；床 → CLEANING；日志 `RELEASED` |
| T4 | CLEANING → AVAILABLE | 清洁完成 | 无有效在观记录 | 床 → AVAILABLE，清空 `statusReason`；日志 `CLEANING_COMPLETED` |
| T5 | AVAILABLE → OUT_OF_SERVICE | 停用 | 无有效在观记录；`reason` 必填 | 床 → OUT_OF_SERVICE；日志 `OUT_OF_SERVICE` |
| T6 | OUT_OF_SERVICE → AVAILABLE | 恢复使用 | **当前必须为 OUT_OF_SERVICE**；无有效在观记录 | 床 → AVAILABLE；日志 `RESTORED` |

> **v1.2 修订：不存在 `OCCUPIED → AVAILABLE` 这条转换。** 原 T4「离观且 `cleaningRequired=false` 直接置 AVAILABLE」已删除。无论离观回家还是转住院，床位释放后只能是 `OCCUPIED → CLEANING`，必须再经过 T4 才能回到 `AVAILABLE`。

**T4 与 T6 是两条互斥路径，不可互相替代**：

- `CLEANING → AVAILABLE` **只能**由 `POST /cleaning/complete` 触发；
- `OUT_OF_SERVICE → AVAILABLE` **只能**由 `POST /restore` 触发；
- 不存在「CLEANING → AVAILABLE 走 restore」或「OUT_OF_SERVICE → AVAILABLE 走 cleaning/complete」的路径；两者入参互不接受对方状态。

**显式禁止**（返回 400 + 明确中文原因）：

| 非法操作 | 拒绝原因 |
| -------- | -------- |
| 对 CLEANING / OUT_OF_SERVICE 床位收住留观 | 「床位清洁中/停用中，不可分配」 |
| 对已有在观记录的床位再次收住 | 「床位已被占用」 |
| 对同一 visit 再次收住 | 「该就诊已在留观中」 |
| 对已结束的 observation 再次离观/转住院 | 「留观已结束」 |
| `discharge` 传入 `OBSERVING`（现有代码允许） | 「离观去向必须为 DISCHARGED」 |
| `discharge` 传入 `ADMITTED`（v1.3 新增拒绝） | 「转住院请使用转住院流程」 |
| 对 OCCUPIED（有在观记录）床位执行停用/清洁完成 | 「存在在观患者，请先办理离观」 |
| **对 OCCUPIED 床位直接置 AVAILABLE（含传入 `cleaningRequired=false`）** | 「离观后必须进入清洁流程，不能跳过清洁」 |
| 对 AVAILABLE 床位执行「清洁完成」 | 「床位当前不处于清洁中」 |
| **对 CLEANING 床位调用 `restore`** | 「清洁中床位请走清洁完成，不能直接恢复使用」 |
| **对 OUT_OF_SERVICE 床位调用 `cleaning/complete`** | 「停用床位不在清洁流程中，请先恢复使用」 |
| 对 AVAILABLE 床位调用 `restore` | 「床位当前可用，无需恢复」 |
| 停用时不填 `reason` | 「停用必须填写原因」 |

### 5.4 三种时间语义（严禁混用）

| 时间 | 含义 | 来源 | 用途 |
| ---- | ---- | ---- | ---- |
| `statusChangedAt` | **运营状态**最近变更时间（AVAILABLE ↔ CLEANING ↔ OUT_OF_SERVICE） | `emergency_bed.status_changed_at` | 说明「这张床什么时候开始清洁/停用」 |
| 占用发生时间 | **displayStatus 变为 OCCUPIED** 的时间 | `emergency_bed_status_log` 中最近一条 `ASSIGNED` 的 `changed_at` | 面板「占用开始时间」；**不得**用 `statusChangedAt` 冒充 |
| 业务事件时间 | 每一次资源状态操作的准确时刻 | `emergency_bed_status_log.changed_at` | 操作历史列表、审计 |

面板统一展示 `lastEventAt = 最近一条状态日志的 changed_at`，并同时给出 `lastEventType`（例如 `ASSIGNED` / `RELEASED` / `CLEANING_COMPLETED`），避免「床位由 AVAILABLE 变成 OCCUPIED 后，面板仍显示上次清洁时间」这类误导。

- 每次转换写 `operationalStatus / statusReason / statusChangedAt`（仅资源状态类转换写这三个字段）；
- 每次转换（含 ASSIGNED/RELEASED）都写一条 `EmergencyBedStatusLog`（operator、from/to、observationId、reason、changedAt）；
- 面板展示 `lastEventAt` 与最近 3~5 条日志，演示时可直接讲「这张床 1 小时前离观、正在清洁」。

### 5.5 是否需要记录操作人

需要。项目已有 `AuthInterceptor.ATTR_USER_ID`（[认证约定](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/config/AuthInterceptor.java)），新增操作接口直接复用，不引入新的权限模型。

---

## 6. 第六部分：16 张留观床的演示编号与映射

### 6.1 编号规范（人为制定，非真实医院编号）

```
OBS-<房间序号>-<床位序号>
OBS-29-01 … OBS-29-04    ← 留观室 1（f1-r29）
OBS-30-01 … OBS-30-04    ← 留观室 2（f1-r30）
OBS-31-01 … OBS-31-04    ← 留观室 3（f1-r31）
OBS-32-01 … OBS-32-04    ← 留观室 4（f1-r32）
```

规则说明（写进配置文件的 `numberingPolicy`，防止后人误解）：

- `OBS` = Observation（留观），`29~32` = 房间编号后缀（与 `sceneRoomId` 的 `f1-r29` 后半段一致），`01~04` = 房内床位序号。
- 该编号是**本项目定义的演示编号规范**，不代表任何真实医院的既有床号；6.1 报告中「无法证实 `留观-01` 对应的三维床位」的结论依然成立，本阶段不是「补出证据」，而是**重新声明一套自有的演示身份**。
- 因此 `bedBindings.json` 的 `bindingStatus` 从 `UNCONFIRMED` 变为 `BOUND`，但 `evidence` 必须写 `"DEMO-STANDARD-v1（阶段 6.2A 定义的演示编号规范）"`，**禁止**填写任何「查到了真实业务资料」类表述。

### 6.2 完整映射表（16 条，设计值）

| sceneBedId | sceneRoomId | demoBedNo | bedType | areaCode | demoData | 映射依据 |
| ---------- | ------ | -------- | --------- | ------- | -------- | -------- | -------- |
| b29-01 | f1-r29 | OBS-29-01 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b29-02 | f1-r29 | OBS-29-02 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b29-03 | f1-r29 | OBS-29-03 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b29-04 | f1-r29 | OBS-29-04 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b30-01 | f1-r30 | OBS-30-01 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b30-02 | f1-r30 | OBS-30-02 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b30-03 | f1-r30 | OBS-30-03 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b30-04 | f1-r30 | OBS-30-04 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b31-01 | f1-r31 | OBS-31-01 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b31-02 | f1-r31 | OBS-31-02 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b31-03 | f1-r31 | OBS-31-03 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b31-04 | f1-r31 | OBS-31-04 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b32-01 | f1-r32 | OBS-32-01 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b32-02 | f1-r32 | OBS-32-02 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b32-03 | f1-r32 | OBS-32-03 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |
| b32-04 | f1-r32 | OBS-32-04 | OBSERVATION | ED-OBS | true | DEMO-STANDARD-v1 |

> 抢救室 8 张床（b25~b28）**不进入**本表，6.3 再处理，且届时使用 `RESCUE` 类型与独立编号段（例如 `RSC-25-01`）。

### 6.3 单一真源与产物生成【建议新增】

```
spatial/mapping/emergency-beds.json          ← 唯一真源（16 条 + numberingPolicy + version）
        │
        ├─ spatial/tools/build-emergency-beds.mjs（生成器）
        │        ├─→ frontend/src/pages/DigitalTwin/data/bedBindings.json      （前端静态身份）
        │        └─→ backend/src/main/resources/demo/emergency-beds.json       （后端种子主数据）
        │
        └─ spatial/tools/verify-emergency-beds.mjs（校验器，含 --api 联机断言）
```

**为什么不直接把 JSON 放到 `frontend/src` 并让后端读它？**

- 后端以 jar 运行，无法读取仓库相对路径；
- 前端 Vite 根目录为 `frontend`，跨根目录 import 需要放宽 `server.fs.allow`，属于构建配置侵入。

因此采用「真源 + 生成」的方式，与项目已有 [build-space-map.mjs](file:///d:/Study/JAVA/medica-project/hospital/spatial/tools/build-space-map.mjs) 的做法一致，且能保证前后端不可能各自维护一套编号。

真源文件的字段设计：

```json
{
  "version": "phase6.2",
  "numberingPolicy": {
    "pattern": "^OBS-(29|30|31|32)-(0[1-4])$",
    "description": "本项目演示编号：OBS-<房间后缀>-<房内床位序号>，不代表任何真实医院床号"
  },
  "beds": [
    {
      "sceneBedId": "b29-01",
      "sceneRoomId": "f1-r29",
      "demoBedNo": "OBS-29-01",
      "bedType": "OBSERVATION",
      "areaCode": "ED-OBS",
      "demoData": true,
      "initialOperationalStatus": "AVAILABLE",
      "demoProfile": "OBSERVED_LONG_STAY"
    }
  ]
}
```

### 6.4 映射完整性的自动校验（禁止下标与模糊匹配）

`verify-emergency-beds.mjs` 必须断言：

1. 真源 `beds.length === 16`，`sceneBedId` / `demoBedNo` 均唯一；
2. `sceneBedId` 集合 **完全等于** `space-objects.json` 中 `roomId ∈ {f1-r29..f1-r32}` 的 bed 条目集合（不多不少）；
3. 每个 `sceneBedId` 在 GLB 中存在根节点（`extras.objectId === 'obj-bed-' + sceneBedId`）且根节点 `roomId` 与真源一致；
4. `demoBedNo` 匹配 `numberingPolicy.pattern`，且 `demoBedNo` 的房间段与 `sceneRoomId` 后缀一致、床位段与 `sceneBedId` 尾号一致（**这是对已声明规范的连通性检查，不是通过字符串推断映射**）；
5. 生成产物与真源逐字段一致（防止有人手改 `bedBindings.json`）；
6. 抢救室 8 张床（b25~b28）未被写入本真源；
7. `--api` 时：接口返回 `beds.length === 16`，且每个 `sceneBedId` 都能在真源中找到，`bedNo` 与真源一致。

映射查找实现要求（写入设计约束）：

- 前端只允许 `beds.find(b => b.sceneBedId === selectedBedId)` 或 Map 精确查找；
- **禁止** `indexOf` + 数组偏移、`includes`、`startsWith`、正则截取后推算；
- 后端只允许按 `sceneBedId` 或 `bedNo` 精确查询。

---

## 7. 第七部分：演示数据分布与初始化规则

### 7.1 演示患者设计

| 标识 | 载体 | 规则 |
| ---- | ---- | ---- |
| 匿名展示名 | `Patient.name = 演示患者-001 … 演示患者-008` | 明确非真实姓名 |
| 可判别证件号 | `Patient.idCard = DEMO0000000000000X`（`DEMO` + 14 位数字，**共 18 字符**） | 与真实身份证格式互斥，便于筛选「哪些是演示患者」；已核对 [Patient.java L37-38](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/Patient.java#L37-L38)：`varchar(18) unique not null` 且**无格式校验**，因此 18 字符的 `DEMO` 号不会导致初始化失败，也不会与既有 `110101…` 伪身份证冲突 |
| 不写入 | `phone`、`address` 留空 | 不伪造联系方式 |
| 性别 / 出生日期 | 固定值 | 不随机 |

> 现有种子中已有 100 名随机姓名患者（`seedPatients`）。本阶段**不复用**它们作为留观演示患者，避免「演示患者」与「随机患者」混在一起无法区分，也避免改动既有种子。

### 7.2 16 床初始状态分布（设计值）

| 床位 | demoBedNo | 初始床位状态 | 当前留观 | 演示患者 | 入观偏移 | 留观诊断 | 历史说明 |
| ---- | --------- | ------------ | -------- | -------- | -------- | -------- | -------- |
| b29-01 | OBS-29-01 | OCCUPIED | 有（在观） | 演示患者-001 | −26h | 急性胃肠炎 | — |
| b29-02 | OBS-29-02 | OCCUPIED | 有（在观） | 演示患者-002 | −9h | 泌尿系感染 | — |
| b29-03 | OBS-29-03 | AVAILABLE | 无 | — | — | — | 演示患者-003 −20h 入观、−15h 离观回家 → CLEANING → −14h 清洁完成 → AVAILABLE（3 条日志） |
| b29-04 | OBS-29-04 | CLEANING | 无 | — | — | — | 演示患者-004 −30h 入观、−1h 离观回家（正在清洁） |
| b30-01 | OBS-30-01 | OCCUPIED | 有（在观） | 演示患者-005 | −4h | 糖尿病酮症 | — |
| b30-02 | OBS-30-02 | OUT_OF_SERVICE | 无 | — | — | — | 原因：床栏损坏待维修 |
| b30-03 | OBS-30-03 | AVAILABLE | 无 | — | — | — | — |
| b30-04 | OBS-30-04 | AVAILABLE | 无 | — | — | — | — |
| b31-01 | OBS-31-01 | OCCUPIED | 有（在观） | 演示患者-006 | −52h | 社区获得性肺炎 | 长时留观（演示超时关注） |
| b31-02 | OBS-31-02 | AVAILABLE | 无 | — | — | — | 演示患者-007 −56h 入观、−50h 转住院（ADMITTED）→ CLEANING → −49h 清洁完成 → AVAILABLE（3 条日志） |
| b31-03 | OBS-31-03 | AVAILABLE | 无 | — | — | — | — |
| b31-04 | OBS-31-04 | OCCUPIED | 有（在观） | 演示患者-008 | −2h | 急性支气管炎 | — |
| b32-01 | OBS-32-01 | AVAILABLE | 无 | — | — | — | — |
| b32-02 | OBS-32-02 | AVAILABLE | 无 | — | — | — | — |
| b32-03 | OBS-32-03 | AVAILABLE | 无 | — | — | — | — |
| b32-04 | OBS-32-04 | AVAILABLE | 无 | — | — | — | — |

分布统计：**OCCUPIED 5 / CLEANING 1 / OUT_OF_SERVICE 1 / AVAILABLE 9**；有效留观 5 条；历史已离观 3 条（其中 2 条回家、1 条转住院）；演示患者 8 人。

> v1.2：历史上已释放的 2 张床位（`OBS-29-03`、`OBS-31-02`）都必须有 `RELEASED → CLEANING` 与 `CLEANING_COMPLETED → AVAILABLE` 两条后续日志，**不允许**出现「离观后直接 AVAILABLE」的历史记录；`OBS-29-04` 当前为 CLEANING，其最后一条日志是 `RELEASED`。

业务合理性说明：

- 5/16 占用率（31%）符合「留观区部分使用」的常态，既能看到红床也不至于满床无法演示分配；
- 清洁床与停用床各 1 张，保证「不可分配」的两条拒绝路径都能现场演示；
- 一条 52 小时长时留观用于演示交接班/超时关注场景；
- 留 9 张空床，便于连续演示「分配 → 离观 → 清洁 → 再分配」。

### 7.3 一致性规则（必须由种子数据本身满足）

| 规则 | 校验方式 |
| ---- | -------- |
| 每条 `OBSERVING` 记录都有 `bedId`，且对应床 `operationalStatus=AVAILABLE` | 种子构造时按顺序写入；校验脚本断言 |
| CLEANING / OUT_OF_SERVICE 床位**没有任何**在观记录 | 同上 |
| 已离观 / 已转住院记录 `dischargeTime` 非空、`bedId` 保留 | 同上 |
| 一张床最多一条在观记录 | 唯一性断言 |
| 一个 visit 只对应一条在观记录 | 同上 |
| 每个 obs 的 `visitId` 指向真实存在的 `EmergencyVisit` | 种子按顺序创建 triage → visit → observation |
| 每个 visit 的 `patientId` 指向真实存在的 `Patient`（DEMO 患者） | 同上 |
| 历史 `留观-01` 记录的 `bedId` 必须为 null | 见 7.5 |

> **注意**：`EmergencyObservation.visitId` / `patientId` 均非空且语义上必须指向真实记录，因此 8 条演示留观必须**同时**生成 8 条 `EmergencyTriage` + 8 条 `EmergencyVisit`（status：在观 → `OBSERVING`；已回家 → `COMPLETED + HOME`；已转住院 → `COMPLETED + ADMISSION`）。这是本设计里最容易被忽略的连带成本，必须在 6.2C 明确列出。

### 7.4 初始化机制、环境边界与幂等【需要修改 / 建议新增】

> 本节按技术审查意见重写。原设计「`@Profile("!prod")` + `count() > 0` 跳过」**不予采纳**。

#### 7.4.1 三重环境边界（不再用 `!prod` 判断）

| 环境 | 启动方式 | 数据源 | 是否加载演示床位数据 |
| ---- | -------- | ------ | -------------------- |
| 普通开发（默认） | `mvn spring-boot:run` | H2 内存（现有配置） | **否**（开关默认 `false`） |
| 普通开发（PostgreSQL） | `--spring.profiles.active=dev` | PostgreSQL + Redis | **否**（dev 显式置 `false`） |
| **独立演示环境** | `--spring.profiles.active=demo` | 新增 `application-demo.yml` 指定的 H2 演示库 `jdbc:h2:mem:hospital-demo` | **是** |
| 未来生产 | 任何非 demo profile | 生产库 | **否**；若被强行开启则**启动失败** |

```yaml
# application.yml（默认，新增）
app:
  demo-data:
    enabled: false
```

```yaml
# application-demo.yml（新增文件）
spring:
  datasource:
    url: jdbc:h2:mem:hospital-demo;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE
    username: sa
    password:
  jpa:
    hibernate:
      ddl-auto: update
app:
  demo-data:
    enabled: true
```

```yaml
# application-dev.yml（追加，显式关闭，防止误开）
app:
  demo-data:
    enabled: false
```

激活条件（双重显式条件，`@Profile("!prod")` 已被彻底删除）：

```java
@Component
@Order(2)   // 在现有 DataSeeder（@Order(1)）之后，复用其用户/科室数据
@Profile("demo")                                                   // 条件一：必须是 demo profile
@ConditionalOnProperty(name = "app.demo-data.enabled", havingValue = "true")  // 条件二：必须显式开启
public class EmergencyBedDemoSeeder implements CommandLineRunner { ... }
```

- 只满足其中一个条件都不会加载：`dev` + 开关 true → 不加载（无 `demo` profile）；`demo` + 开关 false → 不加载（属性关闭）；
- 额外启动守卫（`ApplicationRunner` 或 seeder 首行）：若 active profiles 含 `prod`、或同时含 `dev` 与 `demo`，直接抛 `IllegalStateException` 终止启动；
- 演示数据只写入 demo profile 的 H2 演示库，**不可能**写进 dev 的 PostgreSQL；
- `demo` profile 与 `dev` profile **互斥使用**，不得同时激活（启动守卫检测到同时激活即失败）。

**v1.2 补充：数据初始化边界 ≠ 结构变更边界**

| 操作 | 控制开关 | 允许发生的环境 | 禁止发生的环境 |
| ---- | -------- | -------------- | -------------- |
| 演示业务数据初始化（患者/就诊/留观） | `demo` profile + `app.demo-data.enabled=true` | `demo` 独立 H2 | 默认 H2、`dev` PG、生产 |
| 床位表/列/约束/索引的结构变更 | `app.db.constraints.mode=apply` + 库名白名单 | 默认内存 H2、`demo` H2、PG 独立测试库 | 现有 `hospital` dev 库、生产 |

两条边界必须分别满足：**「没写演示患者」不代表「没有改动 dev 库结构」**。因此 §10.4 规定 `dev` profile 的 `ddl-auto` 改为 `none`，且在 PG 上 `apply` 模式要求库名白名单，防止误连现有开发库时自动建表或加约束。

#### 7.4.2 幂等：整批完整性判定，禁止「count > 0 就跳过」

`count() > 0` 无法识别「上次只写了一半」。改为先只读检查、再决定动作：

```java
@Transactional(rollbackFor = Exception.class)
public void run(String... args) {
    SeedState state = inspect();            // 只读，不写库
    switch (state) {
        case COMPLETE: log.info("演示床位数据完整，跳过"); return;
        case PARTIAL:  throw new IllegalStateException("演示数据不完整：" + detail + "，请重建演示库");
        case CONFLICT: throw new IllegalStateException("演示数据编号冲突：" + detail);
        case ABSENT:   seedAll(); break;      // 同事务写完全量，失败整体回滚
    }
}
```

`inspect()` 判定口径（全部满足才算 COMPLETE）：

| 检查项 | 期望 |
| ------ | ---- |
| 床位主数据 | 16 个 `OBS-29-01 … OBS-32-04` 全部存在，`sceneBedId` 与真源逐条一致 |
| 演示患者 | 8 名 `DEMO…` 患者全部存在且证件号与固定列表一致 |
| 就诊链路 | 8 条 `TRG-DEMO-*` / 8 条 `ERV-DEMO-*` / 8 条 `OBS-DEMO-*` 数量与编号一致 |
| 在观一致性 | 5 条 `OBSERVING` 且分别对应 5 张推导为 OCCUPIED 的床；CLEANING / OUT_OF_SERVICE 床无在观记录 |
| 状态日志 | 每张非 AVAILABLE 床至少有 1 条日志，且 `from/to` 合法 |

- **PARTIAL**（部分存在、缺关联、编号重复）→ 抛异常并列出具体缺失项，**绝不静默跳过**，也不会把不完整的库当成「已初始化」；
- **CONFLICT**（用户手工创建了同编号记录）→ 报错，不覆盖、不删除；
- **ABSENT** → 单事务写入全量；任一记录失败整体回滚，数据库保持「干净的空」而不是半成品；
- 全程无 `delete`、无 `merge` 覆盖现有业务数据；
- 二次启动：COMPLETE → 直接跳过，不产生重复数据。

#### 7.4.3 固定编号与时间基准

| 要求 | 值 |
| ---- | -- |
| 固定编号 | `obsNo = OBS-DEMO-001…008`、`visitNo = ERV-DEMO-001…008`、`triageNo = TRG-DEMO-001…008`；不得复用现有随机的 `generateNo` |
| 时间基准 | `anchor = LocalDate.now().atTime(8, 0)`，所有入观/离观时间 = `anchor.plusMinutes(固定偏移)` |
| 可复现性 | 同一启动日内完全可复现；跨日重启只影响展示日期，不影响业务关系与状态分布 |
| 禁止 | 不使用 `LocalDateTime.now()` 直接作为业务时间，不使用 `Random` / `ThreadLocalRandom` |

【暂不实施】改造现有 `DataSeeder` 的随机时间为固定值——影响面大且与本阶段目标无关，属于 6.6 数据层统一时再评估。

### 7.5 历史记录 `留观-01` 的处理

- 保留原记录（`bedNo="留观-01"`、`bedId=null`、`status=OBSERVING`、`visitId` 指向种子生成的外伤就诊）；
- **不绑定**到任何 `sceneBedId`，也不修改其 `bedNo`；
- API 通过 `unlinkedObservationCount`（以及 `legacyRecords[]`）单独暴露，面板不把它算到任何三维床位上；
- 演示时可在「数据说明」中说明：这是 6.1 之前遗留的样例记录，缺少床位资源关联，因此不参与 3D 状态计算。

> 这样既满足「不删除原有业务记录」，也避免用一个无法证实的绑定去污染 16 张床的状态。

---

## 8. 第八部分：API 设计

### 8.1 查询接口：`GET /api/twin/observation-beds`【需要修改】

保持路径不变（唯一消费方是本项目前端），返回结构升级为「兼容 + 新增」：

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "schemaVersion": "phase6.2",
    "sourceEntity": "EmergencyBed + EmergencyObservation",
    "dataScope": "demo-profile-seed",
    "syncedAt": "2026-11-15T08:00:00",
    "summary": {
      "total": 16,
      "available": 9,
      "occupied": 5,
      "cleaning": 1,
      "outOfService": 1,
      "activeObservationCount": 5,
      "unlinkedObservationCount": 1
    },
    "beds": [
      {
        "sceneBedId": "b29-01",
        "bedNo": "OBS-29-01",
        "bedType": "OBSERVATION",
        "areaCode": "ED-OBS",
        "sceneRoomId": "f1-r29",
        "bedStatus": "OCCUPIED",
        "statusReason": null,
        "statusChangedAt": "2026-11-10T09:20:00",
        "lastEventAt": "2026-11-14T06:00:00",
        "lastEventType": "ASSIGNED",
        "dataConsistency": "OK",
        "demoData": true,
        "currentObservation": {
          "observationId": 101,
          "demoData": true,
          "patientRef": "演示患者-001",
          "obsDiagnosis": "急性胃肠炎",
          "admitTime": "2026-11-14T06:00:00",
          "durationMinutes": 1560,
          "status": "OBSERVING",
          "statusLabel": "在观"
        },
        "updatedAt": "2026-11-15T08:00:00"
      }
    ],
    "legacyRecords": [
      { "bedNo": "留观-01", "status": "OBSERVING", "admitTime": "..." }
    ],
    "stateSemantics": "OCCUPIED 由存在有效留观记录推导；AVAILABLE/CLEANING/OUT_OF_SERVICE 为床位运营状态；不代表设备在线或故障",
    "privacy": "患者信息仅当留观记录 demoData=true 且患者证件号为 DEMO 标识时返回匿名演示标识与演示诊断；否则一律匿名且不返回诊断"
  }
}
```

兼容策略：

- 保留 6.1 的 `activeBedNos` / `duplicateActiveBedNos` / `records` / `totalRecordCount` 等字段**一个阶段**，6.2F 验收通过后再删除；
- `records[]` 语义调整为「按 `bedId` 关联的在观记录」，不再按 `bedNo` 字符串匹配；
- 新增 `beds[]` 为前端主数据源。

患者信息脱敏规则（写死在 Service，**判定依据是留观记录 + 患者标识，不是床位**）：

| 字段 | 规则 |
| ---- | ---- |
| `patientName` | **永不返回**（任何角色、任何 profile） |
| `patientRef` | 仅当 `observation.demoData == true` **且** 该患者 `idCard` 以 `DEMO` 开头时返回 `演示患者-00X`；否则返回 `匿名患者` |
| `obsDiagnosis` | 仅当 `observation.demoData == true` **且** 患者为 `DEMO` 标识时返回；否则一律 `null` |
| `idCard / phone / address / patientId / visitId` | **永不返回** |
| `EmergencyBed.demoData` | **只**用于 UI 上的「演示床位资源」标识，**不得**作为放行患者信息的依据 |

> 关键边界：即使一张 `demoData=true` 的演示床位被安排了一位**非演示**患者，接口也不会返回其姓名、诊断或联系方式——此时只显示「匿名患者」。6.2F 的 `--api` 断言必须包含这一负向用例。

### 8.2 列表接口：`GET /api/emergency/beds`【建议新增】

供 `EmergencyDepartment` 留观页与（可选）演示操作弹窗使用，返回 16 张床的资源信息 + 当前留观 + 最近 3 条状态日志（不含患者姓名等 PII）。

### 8.3 业务操作接口【建议新增 / 需要修改】

| 接口 | 类型 | 说明 | 关键校验 |
| ---- | ---- | ---- | -------- |
| `POST /api/emergency/beds/{sceneBedId}/observations` | 新增 | 安排留观（body：`visitId`、`obsDiagnosis`、`obsProgress`） | 床 AVAILABLE、无在观记录、visit 存在且未在观 |
| `POST /api/emergency/observations/{id}/discharge` | 修改（沿用路径） | 离观（query：`destination`、`note`） | **`destination` 只允许 `DISCHARGED`**；传入 `ADMITTED` 返回 400「转住院请使用转住院流程」；记录在观；释放后床位**固定为 CLEANING**（不提供跳过清洁的参数） |
| `POST /api/emergency/transfer-to-inpatient` | 修改（沿用路径） | 转住院 | 成功后关闭关联留观并释放急诊留观床 |
| `POST /api/emergency/beds/{sceneBedId}/cleaning/complete` | 新增 | 清洁完成 | **仅允许 CLEANING**；无在观记录 |
| `POST /api/emergency/beds/{sceneBedId}/out-of-service` | 新增 | 停用（body：`reason` 必填） | 无在观记录；当前为 AVAILABLE 或 CLEANING |
| `POST /api/emergency/beds/{sceneBedId}/restore` | 新增 | 恢复使用 | **仅允许 OUT_OF_SERVICE**；**不接受 CLEANING**（清洁中必须走 `cleaning/complete`） |

**`cleaning/complete` 与 `restore` 的边界（修订点 R4）**：

| 调用 | 床为 CLEANING | 床为 OUT_OF_SERVICE | 床为 AVAILABLE |
| ---- | ------------- | ------------------- | -------------- |
| `cleaning/complete` | 允许 → AVAILABLE | 400「停用床位不在清洁流程中」 | 400「床位当前不处于清洁中」 |
| `restore` | **400「清洁中床位请走清洁完成」** | 允许 → AVAILABLE | 400「床位当前可用，无需恢复」 |

所有写操作：`@Transactional(rollbackFor = Exception.class)`，且在 Service 内完成「锁 → 校验 → 变更 → 写日志」；Controller 不做业务判断。

**不使用** `PUT /beds/{id}` 之类的通用「改状态」接口：状态必须由业务动作驱动，开放通用改状态等于绕过状态机。

对 6.1 遗留 `POST /api/emergency/observation` 的处理【需要修改】：

- 保留路径，但请求体由 `bedNo`（自由文本）改为 `sceneBedId`（精确）；
- 若仍收到 `bedNo`，则要求它能在 `EmergencyBed` 中精确命中，否则 400；
- 前端「收住留观」弹窗的床位输入改为**下拉选择**（只列出 `AVAILABLE` 的留观床），不再允许手输。

### 8.4 权限

- 沿用 `AuthInterceptor` + `X-Auth-Token`；
- 所有写操作必须经过 Service，前端不得直接改状态（不存在这样的接口）；
- 【暂不实施】按角色细分（护士可分配/清洁、医生可停用）——现有项目未对急诊操作做角色区分，本阶段不引入新的权限维度，避免与整体权限模型冲突。

---

## 9. 第九部分：三维场景联动设计【需要修改】

### 9.1 状态 → 颜色（与设备/房间色不冲突）

在 [twinTheme.ts](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/DigitalTwin/data/twinTheme.ts#L6-L18) 中新增/复用一个独立映射：

| bedStatus | 颜色 | 说明 |
| --------- | ---- | ---- |
| `AVAILABLE` | `#52C41A` | 与现有 available 一致 |
| `OCCUPIED` | `#FF4D4F` | 与现有 occupied 一致 |
| `CLEANING` | `#FAAD14` | 与现有 cleaning 一致 |
| `OUT_OF_SERVICE` | `#8C8C8C` | 新增（现有 `maintenance` 用 `#D9D9D9`，灰度太浅，3D 中不可辨） |

区分策略：床位用状态色**填充床体主材质**，设备继续沿用现有状态语义（设备色只作用于设备对象），二者不共享材质，见 9.2。

### 9.2 着色实现要点（基于实测的 GLB 结构）

实测：24 张床 = 24 个根节点 + 432 个 `bed_component` 组件，**432 个 mesh 各自唯一，但只共用 9 个 material**。因此：

1. **必须按床位克隆材质**：遍历某床的 18 个组件 mesh，`mesh.material = mesh.material.clone()`，再对新材质 `color.set(状态色)`；否则一张床变红会让所有床（甚至其他对象）一起变红。
2. **缓存克隆结果**：`Map<sceneBedId, THREE.Material[]>`，只在状态变化时更新颜色，10s 轮询不重复克隆。
3. **卸载时释放**：组件卸载或切换场景时 `material.dispose()`，并恢复原材质引用，避免内存泄漏（现有 `disposeTree` 只处理场景整体释放）。
4. **不改 GLB、不改 Blender**：全部在运行时完成。
5. **拾取逻辑不动**：`GlbScene` 现有的 extras 聚合逻辑保持不变（床根节点 `displayName=b29-01` → `bedId`）。

`GlbScene` 需要新增一个受控属性（不改变其生命周期语义）：

```ts
type Props = {
  src: string;
  kind: 'campus' | 'floor';
  onSelect: (data: Record<string, unknown> | null) => void;
  bedStatusById?: Record<string, 'AVAILABLE' | 'OCCUPIED' | 'CLEANING' | 'OUT_OF_SERVICE'>;
};
```

内部用一个独立 `useEffect` 监听 `bedStatusById` 做增量着色，**不**放进模型加载 effect（否则每次轮询都会重载 GLB）。

### 9.3 点击面板设计（在 6.1 三段式基础上扩展为四段）

| 区块 | 内容 | 数据来源 |
| ---- | ---- | -------- |
| A. 空间信息 | 床位类型、所属房间名、三维对象 ID | 空间映射 + 生成的前端 JSON |
| B. 床位业务身份 | 演示床位编号 `OBS-29-01`、床位状态（彩色 Tag）、**最近业务事件时间 `lastEventAt` + 事件类型 `lastEventType`**（不展示「状态变更时间」这种含义模糊的字段）、数据属性「开发环境演示数据」 | `/api/twin/observation-beds` |
| C. 当前留观 | 匿名患者 `演示患者-001`、留观诊断、入观时间、已留观时长、留观状态 | 同上 |
| D. 演示操作 | 收住留观 / 记病程 / 离观 / 转住院 / 清洁完成 / 停用 / 恢复（按当前状态只显示合法动作） | 8.3 接口 |

约束：

- 空床**不显示**任何患者信息（不渲染占位假姓名）；
- 清洁/停用显示 `statusReason` 与「不可分配」提示；
- 接口失败时保留 A 段空间信息，B~D 段显示红色「业务数据获取失败」+ 错误信息；
- 所有状态变更成功后立即触发一次数据刷新（不等 10s 轮询），并避免与轮询请求叠加（用 `refreshing` 标记）。

### 9.4 静态数据的退出

| 文件 | 处理 |
| ---- | ---- |
| `floor1Beds.ts` | 保留 `id / roomId`（三维拾取与房间详情需要），**留观床的 `status / patient / diagnosis` 不再展示**；抢救床仍可暂用静态值（6.3 处理） |
| `index.tsx` 面板 | 删除「静态演示状态 · floor1Beds.ts」这一行（留观床），改为后端状态 |
| `RoomDetailModal.tsx` | 留观室的床位列表状态改为「优先取接口，失败回退静态」并标注来源 |
| `TwinScene.tsx` | 【暂不实施】未使用组件，不复活、不删除（避免无关改动） |

### 9.5 刷新与清理要求（逐条对应）

| 要求 | 实现方式 |
| ---- | -------- |
| 不产生重复请求 | 轮询只在 `useCampusData` 一处；操作后刷新复用同一函数并做在途判断 |
| 卸载清理 | `clearInterval` + 着色 effect 的 cleanup 释放材质 |
| 不破坏既有面板 | 设备分支、房间弹窗、抢救床分支代码路径保持不变 |

---

## 10. 第十部分：数据库变更、引用完整性与迁移策略

### 10.1 现状

| 项 | 现状 |
| -- | ---- |
| Spring Boot / JPA | 2.7.18 / spring-boot-starter-data-jpa（Hibernate 5.6） |
| 默认库 | H2 内存 `jdbc:h2:mem:hospital;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE` |
| dev 库 | PostgreSQL（`application-dev.yml`） |
| Schema 生成 | 默认 H2 为 `ddl-auto: update`；**dev 自 6.2B 起为 `ddl-auto: none`**（禁止 Hibernate 改动现有 `hospital` 库结构） |
| 迁移工具 | **无** Flyway / Liquibase（pom 无依赖） |
| 现有外键 | 全项目裸 `Long` 关联，**数据库层没有任何外键**（`bed.occupiedBy`、`observation.patientId` 等全部无约束） |

**必须正视的事实**：`ddl-auto: update` 对「新增表 / 新增可空列」是可靠的，但对以下三类对象**不保证创建**，且 H2 与 PostgreSQL 的行为不一致：

1. `@Column(unique = true)` 在部分 Hibernate 版本/方言下只建唯一索引不建唯一约束，且对**已存在表新增列**时可能静默跳过；
2. 索引（`@Table(indexes = ...)`）在 `update` 模式下经常不生成；
3. 外键——**裸 `Long` 字段本身就不会生成任何 FK**。

因此本项目不能以「启动后没报错」作为约束成立的证据。

### 10.2 目标结构（表 / 列 / 约束 / 索引）

**表 1：`emergency_bed`（新）**

| 列 | 类型 | 约束 |
| -- | ---- | ---- |
| `id` | `BIGINT` | PK |
| `bed_no` | `VARCHAR(16)` | NOT NULL, **UNIQUE** |
| `scene_bed_id` | `VARCHAR(16)` | NOT NULL, **UNIQUE** |
| `bed_type` | `VARCHAR(16)` | NOT NULL |
| `area_code` | `VARCHAR(16)` | NOT NULL |
| `scene_room_id` | `VARCHAR(16)` | NOT NULL |
| `operational_status` | `VARCHAR(16)` | NOT NULL |
| `status_reason` | `VARCHAR(255)` | NULL |
| `status_changed_at` | `TIMESTAMP` | NULL |
| `demo_data` | `BOOLEAN` | NOT NULL DEFAULT FALSE |
| `created_at` / `updated_at` | `TIMESTAMP` | |

**`demo_data` 默认值的实际状态（6.2B）**：上表的 `NOT NULL DEFAULT FALSE` 是**目标结构**。当前实现只在 JPA 实体上声明 `private Boolean demoData = Boolean.FALSE`（对象级默认值），Hibernate 生成的列仅有 `NOT NULL`，**没有**数据库级 `DEFAULT FALSE`；`constraints-pg.sql` 也未追加 `SET DEFAULT`。因此：

- 「新建实体默认 `demoData=false`」已实现，可验证；
- 「原生 SQL INSERT 省略 `demo_data` 时取 FALSE」**未实现**，必须在后续独立 schema migration 中显式 `ALTER TABLE ... ALTER COLUMN demo_data SET DEFAULT FALSE`，并纳入 PG 侧验收清单；
- 本阶段未在 PostgreSQL 部署该默认值，不得记为已完成。

**表 2：`emergency_bed_status_log`（新）**

| 列 | 类型 | 约束 |
| -- | ---- | ---- |
| `id` | `BIGINT` | PK |
| `bed_id` | `BIGINT` | NOT NULL, **FK → `emergency_bed(id)` ON DELETE RESTRICT** |
| `scene_bed_id` | `VARCHAR(16)` | NOT NULL（快照） |
| `event_type` | `VARCHAR(24)` | NOT NULL |
| `from_status` / `to_status` | `VARCHAR(16)` | NULL |
| `observation_id` | `BIGINT` | NULL, **FK → `emergency_observation(id)` ON DELETE RESTRICT** |
| `reason` | `VARCHAR(255)` | NULL |
| `operator_id` | `BIGINT` | NULL |
| `changed_at` | `TIMESTAMP` | NOT NULL |

**表 3：`emergency_observation`（改）**

| 列 | 类型 | 约束 |
| -- | ---- | ---- |
| `bed_id` | `BIGINT` | NULL, **FK → `emergency_bed(id)` ON DELETE RESTRICT** |
| `active_bed_id` | `BIGINT` | NULL, **UNIQUE**，在观时恒等于 `bed_id`（由 `ck_obs_active_consistency` 强制） |
| `active_visit_id` | `BIGINT` | NULL, **UNIQUE**，在观时恒等于 `visit_id`（由 `ck_obs_active_consistency` 强制） |
| `demo_data` | `BOOLEAN` | NOT NULL DEFAULT FALSE |

> `active_bed_id` / `active_visit_id` 是「一床最多一条在观记录」「一次就诊最多一条在观记录」的数据库级保证。之所以不用 PostgreSQL 部分唯一索引（`UNIQUE (bed_id) WHERE status='OBSERVING'`），是因为 H2 不支持，而本项目默认库就是 H2；可空唯一列在两种数据库语义完全一致。

**表 3 的表级 CHECK：`ck_obs_active_consistency`**

UNIQUE 只防重复值，不保证 active 字段与原始关联字段一致、也不保证结束记录清空。因此新增一条表级 CHECK，只允许以下**三种形态**：

| 形态 | 判定条件（全部为显式 TRUE/FALSE，不留 UNKNOWN） | 覆盖场景 |
| ---- | -------- | -------- |
| A. 有效在观（已绑定床位） | `bed_id IS NOT NULL` 且 `visit_id IS NOT NULL` 且 `status IS NOT NULL` 且 `status='OBSERVING'` 且 `discharge_time IS NULL` 且 **`active_bed_id IS NOT NULL`** 且 **`active_visit_id IS NOT NULL`** 且 `active_bed_id=bed_id` 且 `active_visit_id=visit_id` | 6.2C 起的所有新在观记录 |
| B. 已结束（曾绑定床位） | `bed_id IS NOT NULL` 且 **`visit_id IS NOT NULL`** 且 `status IS NOT NULL` 且 **`status IN ('DISCHARGED','ADMITTED')`** 且 `discharge_time IS NOT NULL` 且 `active_bed_id IS NULL` 且 `active_visit_id IS NULL` | 已离观 / 已转住院的演示记录 |
| C. 6.1 历史遗留 | `bed_id IS NULL` 且 `active_bed_id IS NULL` 且 `active_visit_id IS NULL` | `留观-01` 等无床位关联的旧记录；不要求补全、不要求改 `status` 与 `discharge_time` |

**为什么这三支不会被 UNKNOWN 绕过**：

- 每支都以 `IS NULL` / `IS NOT NULL` 这类**永不返回 UNKNOWN** 的谓词开头或贯穿；在 `AND` 运算中只要有一个 `FALSE`，整支即为 `FALSE`；
- 形态 A 中的 `active_bed_id = bed_id` 只有在两个值都非空时才可能为 `TRUE`，而前面已强制两者 `IS NOT NULL`，因此不会因 NULL 产生 `UNKNOWN`；
- 形态 B 用 `status IN ('DISCHARGED','ADMITTED')` 而不是 `status <> 'OBSERVING'`，避免「其它非法状态值」被接受；
- 因此三支全部为 `FALSE` 时整体为 `FALSE`，不存在整体 `UNKNOWN` 的路径（`CHECK` 只在结果为 `FALSE` 时拒绝，`UNKNOWN` 会被放行——这正是 v1.2 的漏洞）。

任何不满足 A/B/C 之一的行（例如 `active_bed_id` 与 `bed_id` 不一致、在观却 active 为空、在观却已填离观时间、已结束却仍有 active 值、`status` 为 NULL 且绑定了床位）都会被数据库直接拒绝。

**C 分支的已知边界（v1.3 核查补充，必须由 Service 层补位）**：

- C 支的判定只有 `bed_id IS NULL` + 两个 active 为空，**它无法区分「6.1 历史记录」与「6.2 之后新建的一条无床留观记录」**——两者在数据库眼里完全一样，都会通过 CHECK；
- 因此「新建留观记录必须绑定床位」**不能靠 CHECK 保证**，必须由 `EmergencyBedService#admit` 在写库前强制校验 `sceneBedId` 非空且解析出 `bedId`，解析失败即返回 400，不进入 INSERT；
- 该要求必须有一条 Service 层负向用例：不带 `sceneBedId` 调用入观接口 → 400，且 `emergency_observation` 不新增任何行（数据库层不会替我们拦住）；
- 另需注意 `visit_id` 是**既有非空列**，B 支的 `visit_id IS NOT NULL` 属于防御性冗余，不改变语义，但可让约束定义文本自证完整，避免后人误删。

**索引**

| 索引 | 目的 |
| ---- | ---- |
| `idx_obs_bed_status (bed_id, status)` | 按床查在观记录（最热的查询） |
| `idx_obs_active_visit (active_visit_id)` | 已由唯一约束隐含，无需重复建；文档中说明即可 |
| `idx_bed_log_bed_changed (bed_id, changed_at)` | 面板「最近 5 条操作」 |
| `idx_obs_demo (demo_data)` | 演示数据排查；演示库数据量小，可【暂不实施】 |

### 10.3 引用完整性：为什么这次必须有真外键

| 论点 | 说明 |
| ---- | ---- |
| 与「Java 层裸 Long」不冲突 | 对象模型轻量是**序列化与懒加载**层面的选择；数据库约束是**数据正确性**层面的选择，二者正交。项目历史缺 FK 是历史包袱，不是应当继承的规范 |
| 新模型必须自证完整 | `bed_id` 指向一张不存在的床，会导致 3D 着色逻辑直接 NPE 或静默丢弃，且没有任何日志线索 |
| 删除语义明确 | `ON DELETE RESTRICT`：不允许「删掉床、留下指向它的留观记录」。想重置演示数据只能整库重建或显式按顺序清理，杜绝半删状态 |
| 失败会更早暴露 | 种子数据写错 `bedId` 时，事务在插入阶段即失败并回滚，而不是等到演示现场才发现某张床永远灰着 |

**不建外键的对象及理由**

| 字段 | 处理 |
| ---- | ---- |
| `active_bed_id` | 不单独建 FK：它非空时恒等于已受 FK 保护的 `bed_id`，再建一条只是重复；靠 UNIQUE 承担并发职责 |
| `operator_id` | 不建 FK：审计日志不应因用户被清理而无法写入（历史日志需要长期保留） |
| `emergency_observation.visit_id` / `patient_id` | 本次不改动既有列（避免给旧数据补 FK 的迁移风险）；列为 6.6 统一数据层任务 |
| `status_log.observation_id` | 建 FK（可空）。理由：`ASSIGNED` / `RELEASED` 事件必须指向真实记录，写错即应失败 |

### 10.4 H2 与 PostgreSQL 的 DDL 差异说明

统一采用**小写标识符 + 标准 SQL + `IF NOT EXISTS` 幂等写法**。H2 以 `MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE` 运行，同一份语句在两种库上均合法：

```sql
-- 1) 唯一约束（建列时已由 ddl-auto 创建则跳过；先查 information_schema 再执行）
ALTER TABLE emergency_bed ADD CONSTRAINT uk_emergency_bed_bed_no UNIQUE (bed_no);
ALTER TABLE emergency_bed ADD CONSTRAINT uk_emergency_bed_scene_bed UNIQUE (scene_bed_id);
ALTER TABLE emergency_observation ADD CONSTRAINT uk_obs_active_bed UNIQUE (active_bed_id);
ALTER TABLE emergency_observation ADD CONSTRAINT uk_obs_active_visit UNIQUE (active_visit_id);

-- 2) 外键
ALTER TABLE emergency_observation
  ADD CONSTRAINT fk_obs_bed FOREIGN KEY (bed_id) REFERENCES emergency_bed (id) ON DELETE RESTRICT;
ALTER TABLE emergency_bed_status_log
  ADD CONSTRAINT fk_log_bed FOREIGN KEY (bed_id) REFERENCES emergency_bed (id) ON DELETE RESTRICT;
ALTER TABLE emergency_bed_status_log
  ADD CONSTRAINT fk_log_observation FOREIGN KEY (observation_id) REFERENCES emergency_observation (id) ON DELETE RESTRICT;

-- 3) 索引（两种库都支持 IF NOT EXISTS）
CREATE INDEX IF NOT EXISTS idx_obs_bed_status ON emergency_observation (bed_id, status);
CREATE INDEX IF NOT EXISTS idx_bed_log_bed_changed ON emergency_bed_status_log (bed_id, changed_at);

-- 4) active 字段一致性 CHECK（只允许 A/B/C 三种形态，见 10.2；显式 IS NOT NULL 防 UNKNOWN 绕过）
ALTER TABLE emergency_observation
  ADD CONSTRAINT ck_obs_active_consistency CHECK (
    (bed_id IS NULL AND active_bed_id IS NULL AND active_visit_id IS NULL)
    OR
    (bed_id IS NOT NULL
       AND visit_id IS NOT NULL
       AND status IS NOT NULL
       AND status = 'OBSERVING'
       AND discharge_time IS NULL
       AND active_bed_id IS NOT NULL
       AND active_visit_id IS NOT NULL
       AND active_bed_id = bed_id
       AND active_visit_id = visit_id)
    OR
    (bed_id IS NOT NULL
       AND visit_id IS NOT NULL
       AND status IS NOT NULL
       AND status IN ('DISCHARGED', 'ADMITTED')
       AND discharge_time IS NOT NULL
       AND active_bed_id IS NULL
       AND active_visit_id IS NULL)
  );
```

**约束名称必须全局一致**（DDL / 初始化器 / 自检 / 回滚脚本使用同一组名字，禁止在某一处改名）：

| 类型 | 名称 | 数量 |
| ---- | ---- | ---- |
| 外键 | `fk_obs_bed`、`fk_log_bed`、`fk_log_observation` | 3 |
| 唯一约束 | `uk_emergency_bed_bed_no`、`uk_emergency_bed_scene_bed`、`uk_obs_active_bed`、`uk_obs_active_visit` | 4 |
| CHECK | `ck_obs_active_consistency` | 1 |
| 索引 | `idx_obs_bed_status`、`idx_bed_log_bed_changed` | 2 |

差异与注意事项：

| 项 | H2 | PostgreSQL |
| -- | -- | ---- |
| `ADD CONSTRAINT` 幂等性 | H2 2.1.x 支持 `ADD CONSTRAINT IF NOT EXISTS`；为兼容性统一采用「先查 `information_schema.table_constraints` 再执行」 | 不支持 `ADD CONSTRAINT IF NOT EXISTS`，同样用 `information_schema.table_constraints` 判定；或 `DO $$ BEGIN ... EXCEPTION WHEN duplicate_object THEN NULL; END $$;` |
| 约束名大小写 | `DATABASE_TO_LOWER=TRUE`，约束名全部用小写，避免引号大小写陷阱 | 不加引号即折叠为小写，行为一致 |
| `BOOLEAN` / `TIMESTAMP` | 原生支持 | 原生支持 |
| 唯一约束 vs 唯一索引 | 语义等价，`information_schema.table_constraints` 可见 | 同上 |
| 表级 `CHECK` 语法 | 支持 `AND / OR / IS NULL / =` 组合；`ADD CONSTRAINT` 时校验已有行 | 同语法；`ADD CONSTRAINT ... CHECK` 会扫描全表校验已有行 |
| `CHECK` 中的枚举比较 | 枚举以 `@Enumerated(EnumType.STRING)` 存储为字符串，可直接 `status = 'OBSERVING'` | 同上 |
| 外键错误码 | `23506`（引用完整性违反） | `23503` |
| `CHECK` 错误码 | `23513`（check constraint violation） | `23514` |

**执行方式（v1.2：按环境分级，禁止连接或修改现有 `hospital` 开发库）**

| 环境 | `ddl-auto` | 约束模式 | 行为 |
| ---- | ---------- | -------- | ---- |
| 默认 H2 内存（`mvn spring-boot:run`） | `update` | `apply`（仅当 URL 为 `jdbc:h2:mem:`） | 每次启动重建，自动补约束并自检 |
| `demo`（独立 H2 演示库） | `update` | `apply` | **唯一允许「自动建表 + 补约束 + 写演示业务数据」的环境** |
| `dev`（现有 `hospital` PostgreSQL） | **`none`（6.2B 调整）** | `off` | **不建表、不加列、不加约束、不加索引**；启动日志明确提示「6.2 结构未在 dev 应用」 |
| PostgreSQL 独立测试库（如 `hospital_phase62_test`） | `update` / `none` | `apply` | 可丢弃库；库名必须在白名单内，否则拒绝 |
| 未来生产 | `validate` | `verify`（只读） | DBA 执行审核后的脚本，应用只校验、不写入 |

守卫规则（写入设计，6.2B 实现）：

1. `DatabaseConstraintInitializer` 存在三种模式 `off / apply / verify`，由 `app.db.constraints.mode` 显式指定；
2. `apply` 模式在 **PostgreSQL** 下要求当前库名 ∈ `app.db.constraints.allowed-databases`（默认 `hospital_phase62_test,hospital_phase62_ci`），否则**拒绝执行并终止启动**——即使有人误把 dev 指过来，也不会改动 `hospital` 库；
3. `dev` profile 的 `ddl-auto` 改为 `none`，Hibernate 不再自动新增床位表/列/约束/索引；
4. **schema 变更**与**演示业务数据初始化**是两套独立开关：前者由 `app.db.constraints.mode` 控制，后者由 `app.demo-data.enabled` + `demo` profile 控制；任何一个打开都不代表另一个可以打开；
5. 现有 PostgreSQL `hospital` 库在本阶段**只允许被读取，不允许被连接后自动变更结构**；如需要 PG 验证，使用一次性测试库，用完即删。

两者共用同一批 SQL 常量，避免「脚本与代码不一致」。**结论：不依赖 `ddl-auto: update` 的推断结果，约束是否成立以启动自检与 `information_schema` 查询为准。**

### 10.5 启动自检（必须实现，失败即阻止启动）

`DatabaseConstraintInitializer` 在应用 DDL（或只读校验模式）之后按下列 **10 项**断言，任一不满足即抛 `IllegalStateException` 并打印缺失项：

| # | 断言 | 校验方式 |
| - | ---- | -------- |
| 1 | `emergency_bed` 有 UNIQUE(`bed_no`) | `information_schema.table_constraints` where `constraint_type='UNIQUE'` |
| 2 | `emergency_bed` 有 UNIQUE(`scene_bed_id`) | 同上 |
| 3 | `emergency_observation` 有 UNIQUE(`active_bed_id`) | 同上 |
| 4 | `emergency_observation` 有 UNIQUE(`active_visit_id`) | 同上 |
| 5 | **`fk_obs_bed`：`emergency_observation.bed_id → emergency_bed.id`** | `DatabaseMetaData.getImportedKeys("emergency_observation")`，比对 `FKCOLUMN_NAME / PKTABLE_NAME / PKCOLUMN_NAME` 三元组 |
| 6 | **`fk_log_bed`：`emergency_bed_status_log.bed_id → emergency_bed.id`** | `getImportedKeys("emergency_bed_status_log")`，同上 |
| 7 | **`fk_log_observation`：`emergency_bed_status_log.observation_id → emergency_observation.id`** | 同上；**第三条外键不得遗漏**（v1.2 修订） |
| 8 | `ck_obs_active_consistency` 存在，且定义文本同时包含 `bed_id IS NOT NULL`、`status IS NOT NULL`、`active_bed_id IS NOT NULL`、`active_visit_id IS NOT NULL`、`active_bed_id = bed_id`、`active_visit_id = visit_id`、`status IN ('DISCHARGED'` | PostgreSQL：`information_schema.table_constraints` + `check_constraints.check_clause`；H2：`INFORMATION_SCHEMA.CONSTRAINTS`（`CONSTRAINT_TYPE='CHECK'`）读取定义文本；缺少任一关键词即判定不合格（防退回 v1.2 的 UNKNOWN 漏洞）；再以 7 条负向插入（10.5.1）做行为验证 |
| 9 | 索引 `idx_obs_bed_status` 存在 | `DatabaseMetaData.getIndexInfo` |
| 10 | 索引 `idx_bed_log_bed_changed` 存在 | 同上 |

> **不只检查约束名称，必须检查真实列关系**：例如仅凭「存在一个叫 `fk_obs_bed` 的约束」不足以证明它指向 `emergency_bed(id)`，因此第 5~7 项用 JDBC `getImportedKeys` 返回的列级元数据比对。自检通过时输出 10 行 `constraint OK: ...`，作为 6.2B 的验收证据。
>
> 自检必须**同时覆盖 H2 与 PostgreSQL**（PG 只在独立测试库验证）；`verify` 模式下不写入任何 DDL，仅做上述只读断言。

### 10.5.1 CHECK 约束的负向验证（必须真实执行，不能只看约束名）

6.2B 需在 H2 与独立 PG 测试库各执行一遍下列插入，并断言**前 6 条被数据库拒绝、第 7 条成功**。每条都放在独立事务中，失败后回滚，不污染数据：

| # | 构造的数据 | 期望 |
| - | ---------- | ---- |
| 1 | `bed_id=1, visit_id=1, status='OBSERVING', discharge_time=NULL, active_bed_id=NULL, active_visit_id=NULL` | **拒绝**（在观却无 active，v1.2 漏洞的回归用例） |
| 2 | `bed_id=1, status='OBSERVING', discharge_time=NULL, active_bed_id=1, active_visit_id=NULL` | **拒绝**（active 只填一个） |
| 3 | `bed_id=1, status=NULL, discharge_time=NULL, active_bed_id=1, active_visit_id=1` | **拒绝**（status 为空） |
| 4 | `bed_id=1, status='DISCHARGED', discharge_time=now(), active_bed_id=1, active_visit_id=1` | **拒绝**（已结束仍保留 active） |
| 5 | `bed_id=1, status='OBSERVING', discharge_time=NULL, active_bed_id=2, active_visit_id=1` | **拒绝**（active_bed_id ≠ bed_id） |
| 6 | `bed_id=1, status='OBSERVING', discharge_time=NULL, active_bed_id=1, active_visit_id=2` | **拒绝**（active_visit_id ≠ visit_id） |
| 7 | `bed_id=NULL, status='OBSERVING', discharge_time=NULL, active_bed_id=NULL, active_visit_id=NULL` | **允许**（6.1 历史形态 C） |

> 若第 1 条能插入成功，说明 CHECK 仍存在 UNKNOWN 绕过路径，**必须停止 6.2B 并修复约束**，不得以「自检显示约束存在」为由继续。

### 10.6 可重复执行脚本与回滚说明

| 脚本 | 内容 | 幂等策略 |
| ---- | ---- | -------- |
| `spatial/db/phase6.2/constraints-h2.sql` | §10.4 全部语句（4 UNIQUE + 3 FK + 1 CHECK + 2 INDEX） | 先查 `information_schema` 再执行；`CREATE INDEX IF NOT EXISTS` |
| `spatial/db/phase6.2/constraints-pg.sql` | 同上 | 同上，`DO $$ ... EXCEPTION WHEN duplicate_object` |
| `spatial/db/phase6.2/rollback-pg.sql` | 见下方「逆序清单」 | 每步 `IF EXISTS` |

**PostgreSQL 结构回滚逆序清单（逐项，不允许笼统写「删除新增列」）**

```sql
-- 1) 先删 CHECK（依赖 active_bed_id / active_visit_id / bed_id）
ALTER TABLE emergency_observation DROP CONSTRAINT IF EXISTS ck_obs_active_consistency;
-- 2) 再删 3 个外键（顺序：日志 → 观察）
ALTER TABLE emergency_bed_status_log DROP CONSTRAINT IF EXISTS fk_log_observation;
ALTER TABLE emergency_bed_status_log DROP CONSTRAINT IF EXISTS fk_log_bed;
ALTER TABLE emergency_observation    DROP CONSTRAINT IF EXISTS fk_obs_bed;
-- 3) 再删 4 个唯一约束
ALTER TABLE emergency_observation DROP CONSTRAINT IF EXISTS uk_obs_active_visit;
ALTER TABLE emergency_observation DROP CONSTRAINT IF EXISTS uk_obs_active_bed;
ALTER TABLE emergency_bed        DROP CONSTRAINT IF EXISTS uk_emergency_bed_scene_bed;
ALTER TABLE emergency_bed        DROP CONSTRAINT IF EXISTS uk_emergency_bed_bed_no;
-- 4) 再删 2 个索引
DROP INDEX IF EXISTS idx_obs_bed_status;
DROP INDEX IF EXISTS idx_bed_log_bed_changed;
-- 5) 再删 emergency_observation 的 4 个新增列（逐列，顺序：active → bed_id → demo_data）
ALTER TABLE emergency_observation DROP COLUMN IF EXISTS active_visit_id;
ALTER TABLE emergency_observation DROP COLUMN IF EXISTS active_bed_id;
ALTER TABLE emergency_observation DROP COLUMN IF EXISTS bed_id;
ALTER TABLE emergency_observation DROP COLUMN IF EXISTS demo_data;
-- 6) 最后删两张新表（先日志后床位）
DROP TABLE IF EXISTS emergency_bed_status_log;
DROP TABLE IF EXISTS emergency_bed;
```

**回滚时明确保留、不得删除**：

| 保留对象 | 原因 |
| -------- | ---- |
| `emergency_observation.bed_no` | 6.1 及更早的既有列，回滚不涉及 |
| `emergency_observation` 全部历史行 | 业务数据，不因结构回滚而删除 |
| `patient` / `emergency_visit` / `emergency_triage` / `emergency_rescue` 全部数据 | 与本阶段结构变更无关 |
| `bed`（住院床位）表 | 与急诊留观床无关 |

**代码回滚与结构回滚是两件事**：

| 类型 | 做法 | 说明 |
| ---- | ---- | ---- |
| 代码回滚 | `git revert` 6.2B~6.2F 的提交 | 只影响运行时代码 |
| 结构回滚 | 执行 `rollback-pg.sql`（或丢弃 H2 内存库） | **`git reset` / `git revert` 不会改变任何数据库结构** |
| 数据回滚 | 演示库整库重建；生产不自动删除任何业务行 | 生产数据删除必须走人工审批 |

回滚边界：

- H2（内存）：重启即重建，结构回滚等价于重启；
- PostgreSQL：严格按上述 1→6 逆序执行；先删约束再删列/表，否则 `RESTRICT` 会阻止 `drop table`；
- 回滚前必须确认没有指向 `emergency_bed` 的在观记录（否则 `drop table` 会因 FK 失败——这是**期望行为**，说明约束真的生效了）。

### 10.7 兼容性处理

| 项 | 处理 |
| -- | ---- |
| 旧 `EmergencyObservation.bedNo` 数据 | `bedNo` 列保留；`留观-01` 的 `bedId` 为 null；不批量回填 |
| 旧 API 字段 | 保留一个阶段（见 8.1） |
| H2 内存库 | 每次启动重建；`DatabaseConstraintInitializer` 自动补 FK/UNIQUE/CHECK/索引 |
| dev PostgreSQL（现有 `hospital` 库） | **本阶段不连接、不修改结构**：`ddl-auto: none` + 约束模式 `off`；旧行无需迁移，API 以 `unlinkedObservationCount` 暴露历史记录 |
| PostgreSQL 独立测试库 | 允许 `apply` 建表与约束，用于验证 H2 与 PG 行为一致；用完即删 |
| 未来生产迁移 | `bed_id` 回填必须由业务确认，禁止按编号/序号自动匹配（沿用 6.1 结论）；生产只用 `verify` 模式，DDL 由 DBA 执行审核后的版本化脚本 |

### 10.8 迁移工具建议

- 6.2B ~ 6.2F：H2 / `demo` 环境由 `ddl-auto: update` 建表建列 + 初始化器补约束；**dev PG 为 `none`**，结构与数据均不自动变更；
- 6.6（统一数据层）：**建议引入 Flyway**，把上述语句固化为 `V1 baseline + V2 bed-model`，届时 `ddl-auto` 改为 `validate`，初始化器退化为纯校验；
- 【暂不实施】现在引入 Flyway：需要为已有 20+ 张表补 baseline，超出本阶段范围，且容易在演示环境制造启动失败。

---

## 11. 第十一部分：实施拆分（6.2B ~ 6.2F）

### 6.2B 领域实体、数据库关系与完整性约束

| 项 | 内容 |
| -- | ---- |
| 新增文件 | `domain/EmergencyBed.java`、`domain/EmergencyBedStatusLog.java`、`domain/enums/EmergencyBedOperationalStatus.java`、`domain/enums/EmergencyBedDisplayStatus.java`、`domain/enums/EmergencyBedEventType.java`、`repository/EmergencyBedRepository.java`、`repository/EmergencyBedStatusLogRepository.java`、`init/DatabaseConstraintInitializer.java`、`spatial/db/phase6.2/constraints-h2.sql`、`constraints-pg.sql`、`rollback-pg.sql` |
| 修改文件 | `domain/EmergencyObservation.java`（新增 `bedId` / `activeBedId` / `activeVisitId` / `demoData` 与 `markActive()` / `markClosed()`）；**`repository/EmergencyVisitRepository`（新增 `lockVisit(visitId)`）**；`repository/EmergencyBedRepository`（新增 `lockBed(sceneBedId)`）；`repository/EmergencyObservationRepository`（仅留观记录查询：`findActiveByBedId` / `findActiveByVisitId` / `findByBedId`）；`application-dev.yml`（`ddl-auto: none`）；`application.yml`（`app.db.constraints.mode` 等配置） |
| Repository 职责（v1.2 修订） | `EmergencyVisitRepository#lockVisit` 锁 `EmergencyVisit`；`EmergencyBedRepository#lockBed` 锁 `EmergencyBed`；`EmergencyObservationRepository` **只查询留观记录，不承担其他实体的锁定**。禁止为图方便把 visit / bed 的锁定查询塞进 observation 仓储 |
| 数据关系 | `observation.bed_id → emergency_bed.id`、`status_log.bed_id → emergency_bed.id`、`status_log.observation_id → emergency_observation.id`，均为**数据库真外键**（`ON DELETE RESTRICT`）；Java 层仍是裸 `Long` |
| 约束 | 3 个 FK + 4 个 UNIQUE（`bed_no` / `scene_bed_id` / `active_bed_id` / `active_visit_id`）+ 1 个 CHECK（`ck_obs_active_consistency`）+ 2 个索引，由 `DatabaseConstraintInitializer` 幂等创建并自检 |
| 环境边界 | 结构验证只在**默认 H2 内存 / `demo` H2 / 一次性 PG 测试库**进行；不连接、不修改现有 `hospital` dev 库（10.4） |
| 依赖 | 无 |
| 验收 | `mvn -o compile` 通过；启动日志出现 **10 条 `constraint OK`**；`information_schema` 可见 3 FK（含 `fk_log_observation`）、4 UNIQUE、1 CHECK、2 索引；写入 `bed_id=999999` 失败；写入 `active_bed_id<>bed_id` 失败；写入「已结束但保留 active 值」失败；**`dev` 只做配置静态审查**（`ddl-auto: none`、约束模式 `off`、演示开关 `false`），不启动 dev 连接现有 PostgreSQL 库；旧接口行为不变 |
| 回滚 | 代码回滚（`git revert`）+ 结构回滚（`rollback-pg.sql`，逐列删除 `active_visit_id` / `active_bed_id` / `bed_id` / `demo_data`，再删两表）；`git reset` 不等于数据库回滚 |

### 6.2C 单一真源、显式演示环境与整批幂等初始化

| 项 | 内容 |
| -- | ---- |
| 新增文件 | `spatial/mapping/emergency-beds.json`、`spatial/tools/build-emergency-beds.mjs`、`spatial/tools/verify-emergency-beds.mjs`、`backend/.../init/EmergencyBedDemoSeeder.java`、`backend/src/main/resources/demo/emergency-beds.json`（生成物）、`backend/src/main/resources/application-demo.yml` |
| 修改文件 | `frontend/src/pages/DigitalTwin/data/bedBindings.json`（改为生成物，16 条 `BOUND`）、`spatial/tools/verify-bed-binding.mjs`（BOUND 规则适配）、`application.yml`（新增 `app.demo-data.enabled: false`） |
| 触发条件 | `@Profile("demo")` **且** `@ConditionalOnProperty(name="app.demo-data.enabled", havingValue="true")`；普通 dev / 默认 H2 环境均不加载 |
| 数据 | 16 床主数据 + 8 演示患者（`DEMO` + 14 位数字证件号）+ 8 triage + 8 visit + 8 observation + 初始状态日志（含 2 张床的 `RELEASED → CLEANING_COMPLETED` 完整历史） |
| 幂等判定 | `inspect()` 只读判定：`ABSENT` → 整批单事务 `seedAll()`；`COMPLETE` → 跳过；`PARTIAL` / `CONFLICT` → **阻断启动并打印缺失/冲突明细**（见 7.4） |
| 依赖 | 6.2B |
| 验收 | ① 默认启动（无 profile）不产生任何演示患者；② `dev` **不启动运行验证**，仅做配置静态审查（`ddl-auto: none`、约束模式 `off`、演示开关 `false`）；③ `demo` 启动两次不产生重复行；④ 人为删掉 1 张床后重启 → `PARTIAL` 报错且不写入；⑤ `verify-emergency-beds.mjs` 静态全 PASS；⑥ 16 床状态分布 9/5/1/1；⑦ 所有在观记录满足 CHECK 形态 A，历史记录满足 B 或 C |
| 回滚 | 删除 seeder、`application-demo.yml` 与生成物；H2 重启即恢复；PG 测试库直接丢弃，**不对现有 dev 库做任何删除** |

### 6.2D 床位业务 Service、状态机与原子事务

| 项 | 内容 |
| -- | ---- |
| 新增文件 | `service/EmergencyBedService.java`、`controller/EmergencyBedController.java`、`dto/ObservationAdmitRequest.java`（含 `sceneBedId`） |
| 修改文件 | `EmergencyRescueService#admit/#discharge`、`EmergencyService#transferToInpatient`、`EmergencyRescueController`、`TwinService#observationBeds`、`TwinController` |
| 入观前置校验（v1.3 核查补充） | 新建留观记录**必须**携带可解析的 `sceneBedId`：缺失或解析不到 `bedId` 直接 400，**不进入 INSERT**。原因见 10.2：CHECK 的 C 支无法区分历史记录与新建的无床记录，数据库不会拦截此类脏数据 |
| 并发实现 | `admit` 事务内固定顺序 `lockVisit(visitId) → lockBed(sceneBedId)`；`transferToInpatient` 固定顺序 `lockVisit → lockBed(在观床，若存在) → 住院 Bed`；校验 visit 与 bed 均无有效在观记录；插入时写 `activeBedId` / `activeVisitId`，由唯一约束与 CHECK 兜底 |
| 事务边界 | `transferToInpatient` 单事务 `PROPAGATION_REQUIRED`：锁 visit → 锁急诊床 → 住院登记 → 关闭留观 → 释放床位 → 写 `RELEASED` 日志；禁止 `REQUIRES_NEW`；旧 Service 不得自调用带事务的方法（见 3.4.1） |
| 离观入口 | `/discharge` 只接受 `DISCHARGED`，传入 `ADMITTED` 返回 400；`ADMITTED` 仅由 `transferToInpatient` 产生，`closeByVisit` 不暴露给普通 Controller |
| 状态机 | `cleaning/complete` 只接受 `CLEANING`；`restore` 只接受 `OUT_OF_SERVICE`；两者互不替代；**离观/转住院后一律 `OCCUPIED → CLEANING`，不存在 `OCCUPIED → AVAILABLE` 直达路径，`discharge` 不接收 `cleaningRequired` 参数**（见 5.3） |
| 关系 | 状态机全部实现在 `EmergencyBedService`；旧 Service 只调用，不重复实现 |
| 依赖 | 6.2B、6.2C |
| 验收 | 6 条合法转换全部通过、12 条非法操作全部 400；并发场景 A~E 结果符合 3.3.3（E = 入观与转住院抢同一 visit）；住院登记失败时留观仍 `OBSERVING`、床位仍 `OCCUPIED`、无 `RELEASED` 日志、住院侧无残留；转住院成功后留观 `ADMITTED`、床位 `CLEANING`；`/discharge` 传 `ADMITTED` 返回 400 且**不释放床位、不写日志**；不存在任何能把 `OCCUPIED` 直接改成 `AVAILABLE` 的接口或参数；单元测试覆盖状态机、锁顺序与事务回滚（新建 `src/test`） |
| 回滚 | 保留旧 `admit` 分支一个提交周期；接口层可通过开关回退到 6.1 行为（仅一个常量） |

### 6.2E 前端三维联动与详情面板

| 项 | 内容 |
| -- | ---- |
| 修改文件 | `api/twin.ts`（新类型）、`hooks/useCampusData.ts`、`GlbScene.tsx`（受控着色）、`index.tsx`（四段面板 + 操作按钮）、`RoomDetailModal.tsx`、`data/twinTheme.ts`、`types.ts` |
| 新增文件 | `components/AdmitObservationModal.tsx`（选择可用床位 + 待接诊患者） |
| 依赖 | 6.2D |
| 验收 | 16 床颜色与接口一致；点击任一床显示编号/状态/匿名患者/入观时间；空白点击清除；设备与房间面板不回归；`npm run build` 通过 |
| 回滚 | 着色与面板都基于新增字段，回退版本即可恢复 6.1 视图 |

### 6.2F 自动化测试与本机验收

| 项 | 内容 |
| -- | ---- |
| 新增文件 | `backend/src/test/java/.../EmergencyBedStateMachineTest.java`、`spatial/tools/acceptance-phase62.mjs` |
| 修改文件 | `spatial/tools/verify-bed-binding.mjs`（改为委托新校验器） |
| 验收 | 状态机单测全绿；`--api` 断言全 PASS；浏览器 E2E 走通「分配 → 离观 → 清洁 → 可用」并记录真实面板文本；`mvn -o compile` / `npm run typecheck` / `npm run build` 全 PASS |
| 回滚 | 测试与脚本可独立删除，不影响运行时代码 |

**实施顺序约束**：每个子阶段单独提交、单独验收；6.2C 未通过校验前不得开始 6.2D；6.2E 不得早于 6.2D。

---

## 12. 第十二部分：风险清单

| # | 风险 | 等级 | 影响 | 缓解 |
| - | ---- | ---- | ---- | ---- |
| R1 | GLB 中 432 个床组件共用 9 个材质，直接改色会「全床变色」 | 高 | 3D 联动错误且难以察觉 | 按床克隆材质 + 缓存 + 卸载释放（9.2）；E2E 中至少验证 2 张不同状态床位颜色互不影响 |
| R2 | `EmergencyService#transferToInpatient` 不关闭留观记录 | 高 | 患者已住院、留观床仍占用，演示自相矛盾 | 6.2D 必须修复并加测试用例 |
| R3 | 前端「收住留观」仍是自由文本 `bedNo` | 高 | 绕过床位资源校验，重新产生脏数据 | 6.2D 改下拉 + 后端只接受 `sceneBedId` |
| R4 | `ddl-auto: update` 不创建外键 / 唯一约束 / CHECK / 索引 | 高 | 「以为有约束，实际没有」，并发与完整性保护形同虚设 | 6.2B 的 `DatabaseConstraintInitializer` 幂等补 DDL + **10 项**启动自检；H2 与一次性 PG 测试库各自验证（10.4 / 10.5） |
| R5 | 演示编号被误解为真实床号 | 中 | 违背「不把演示数据描述为生产数据」 | 编号策略写入真源与文档；UI 常驻「开发环境演示数据」标识；报告中明确声明 |
| R6 | 静态 `floor1Beds.ts` 与后端状态并存导致展示不一致 | 中 | 面试演示时同一张床两种状态 | 6.2E 面板只信后端；房间弹窗标注数据来源；静态值仅用于抢救床 |
| R7 | 种子时间依赖启动日 | 低 | 跨天重启后留观时间「变新」 | 固定偏移 + 文档说明；不使用随机 |
| R8 | 旧 `留观-01` 记录持续为 `OBSERVING` | 低 | `unlinkedObservationCount` 恒为 1，可能被误读为异常 | 面板与文档明确说明其为 6.1 遗留样例 |
| R9 | 单一真源生成物被手改 | 中 | 前后端编号漂移 | 校验器逐字段比对真源，CI/本地脚本一键发现 |
| R10 | 并发分配：同一床位、同一 visit 双请求、**入观与转住院竞争** | 中 | 同一床两条在观记录，或同一就诊同时占两张床；或「已住院但留观仍有效」 | 固定锁顺序 `visit → 急诊 bed → 住院 bed`（3.3.1 / 3.4.1）+ `active_bed_id` / `active_visit_id` 双唯一列；场景 A~E 测试（3.3.3） || R11 | 未来 6.3 抢救床复用 `EmergencyBed` 时编号规则冲突 | 低 | 数据混杂 | 预留 `bedType` 与独立编号段（`RSC-*`），本阶段不落地 |
| R12 | 患者诊断返回造成隐私口径回退 | 中 | 与 6.1 隐私结论冲突 | 放行条件改为「`observation.demoData=true` **且** 患者证件号以 `DEMO` 开头」；床位 `demoData` 不作为依据；`--api` 断言非演示记录不含诊断（8.1） |
| R13 | 演示数据被写入 dev PostgreSQL / 未来生产库 | 高 | 真实开发库被虚构患者污染，且难以区分 | 默认关闭 + `demo` profile **且** `app.demo-data.enabled=true` 双条件；禁止 `!prod` 判据；prod 守卫（7.4） |
| R14 | 演示数据部分初始化被 `count()>0` 静默跳过 | 高 | 演示现场床位缺失/状态错乱，且无任何报错 | `inspect()` 只读判定 COMPLETE / PARTIAL / CONFLICT；PARTIAL 直接阻断启动并打印缺失清单（7.4） |
| R15 | 转住院中途失败留下半完成状态 | 高 | 患者已住院但留观未关闭，或床位已释放但住院失败 | 单事务 `PROPAGATION_REQUIRED`，禁止 `REQUIRES_NEW`；失败用例纳入 6.2D 验收（3.4.1） |
| R16 | `restore` 可处理 CLEANING，绕过清洁流程 | 中 | 未清洁床位被直接投入使用 | `cleaning/complete` 与 `restore` 严格分状态受理，非法转换 400；三处（状态表/接口表/用例）交叉核对（5.3 / 8.3） |
| R17 | `sceneRoomId` 被误当作业务房间号参与 6.4 接入 | 低 | 6.4 房间业务混淆 | 字段命名与注释明确「空间侧标识」；6.4 另设 `businessRoomId`（2.2） |
| R18 | 启动 `dev` profile 时 Hibernate 自动给现有 `hospital` PostgreSQL 加表/列/约束 | 高 | 现有开发库结构被静默修改，回滚困难 | 6.2B 将 `dev` 的 `ddl-auto` 改为 `none`；`apply` 模式在 PG 要求库名白名单；**本阶段不启动 dev 连接 PG**，只做配置静态审查（10.4 / 13 6.2B-7） |
| R19 | UNIQUE 无法保证 `active_*` 与原始关联字段一致（写错值仍能通过） | 高 | 出现「active 有值但 bed_id 不同」的脏数据，推导状态错乱 | 新增 `ck_obs_active_consistency`，只允许 A/B/C 三种形态；启动自检第 8 项核对 CHECK 定义文本；6.2B 执行 7 条负向插入（10.2 / 10.5.1） |
| R20 | 保留 `cleaningRequired=false` 导致可跳过清洁 | 中 | 演示中出现「未清洁即可用」，与医院业务不符 | v1.2 删除该参数与 `OCCUPIED → AVAILABLE` 转换；接口、状态表、验收三处同步（5.3 / 8.3 / 13） |
| R21 | CHECK 使用裸等式，NULL 使结果为 UNKNOWN 而被放行 | 高 | 「在观但 active 为空」等非法行可以写入，约束形同虚设 | v1.3 在 A 支显式 `active_bed_id IS NOT NULL` / `active_visit_id IS NOT NULL`，B 支改用 `status IN ('DISCHARGED','ADMITTED')`；7 条负向插入验证（10.2 / 10.5.1 / 13 6.2B-6） |
| R22 | 普通离观接口接受 `ADMITTED`，可伪装成转住院 | 高 | 留观被标成已转住院，但住院登记根本没发生 | v1.3 `/discharge` 仅接受 `DISCHARGED`；`ADMITTED` 只由 `transferToInpatient` 在住院成功后写入；负向用例断言不释放床位、不写日志（5.3 / 8.3 / 13 6.2D-4） |

---

## 13. 验收标准（6.2A 之后每个子阶段的门槛）

**6.2B**
1. 新增两表可自动创建，旧接口返回不变；
2. `bedId` 可空且旧数据无需迁移；
3. 启动日志出现 **10 条 `constraint OK`**，且 `information_schema` 中可查到 **3 个外键（含 `fk_log_observation`）、4 个唯一约束、1 个 CHECK、2 个索引**；**H2 为必做项；PostgreSQL 仅在白名单内的一次性测试库执行，若无该库则记录 `PG 运行验证 NOT RUN`，不得连接现有 `hospital` 库替代**；
4. 故意插入 `bed_id=999999` 的留观记录必须被数据库拒绝（`fk_obs_bed` 生效证据）；
5. 故意插入两条 `active_bed_id` 相同的在观记录必须被拒绝（`uk_obs_active_bed` 生效证据）；
6. 按 10.5.1 执行 **7 条负向插入**：前 6 条必须被 `ck_obs_active_consistency` 拒绝（重点：在观但 active 为空、active 只填一个、status 为 NULL、已结束仍保留 active、两个等式不一致），第 7 条（历史形态 C）必须成功；
7. **`dev` 配置静态审查**（不连接数据库）：`application-dev.yml` 中 `ddl-auto: none`、`app.db.constraints.mode: off`、`app.demo-data.enabled: false`；本阶段**不启动 dev profile 连 PostgreSQL**；
8. `lockVisit` / `lockBed` 分别位于 `EmergencyVisitRepository` / `EmergencyBedRepository`，代码审查确认无名不副实的仓储方法；`transferToInpatient` 的锁顺序为 `visit → 急诊 bed → 住院 bed`。

**6.2C**
1. 16 床真源 → 生成物逐字段一致；
2. 16 床状态分布 = 9 AVAILABLE / 5 OCCUPIED / 1 CLEANING / 1 OUT_OF_SERVICE；
3. 重复启动不新增行（第二次启动日志为 `COMPLETE, skip`）；
4. 抢救 8 床未被写入；
5. **默认 profile 启动、`demo` profile 启动均不产生任何非预期演示数据**；`dev` 不启动运行验证，仅做配置静态审查（`ddl-auto: none`、约束模式 `off`、演示开关 `false`）；
6. 人为删除 1 张演示床后重启 → 日志明确 `PARTIAL` + 缺失编号清单，**启动失败且不写入任何补录数据**；
7. 人为制造编号冲突 → `CONFLICT` + 冲突字段清单，不覆盖已有行。

**6.2D**
1. **6 条合法转换**全部成功、**12 条非法操作**全部被拒绝且给出中文原因；
2. `cleaning/complete` 对 `AVAILABLE` / `OUT_OF_SERVICE` 均返回 400；`restore` 对 `AVAILABLE` / `CLEANING` 均返回 400（互不替代）；
3. 离观（回家）与转住院后，床位**均为 `CLEANING`**；不存在任何接口或参数可把 `OCCUPIED` 直接置为 `AVAILABLE`；`discharge` 传入 `cleaningRequired` 应被忽略或 400；
4. **`/discharge` 传入 `destination=ADMITTED` 必须返回 400**，且不得释放床位、不得写状态日志、不得产生任何住院记录或 `ADMITTED` 状态；
5. 转住院成功：留观 `ADMITTED`、床位 `CLEANING`、住院 `Bed` 被占用、日志出现 `RELEASED`；
6. 转住院失败（住院床位被占/患者不满足条件）：留观仍 `OBSERVING`、急诊床位仍 `OCCUPIED`、**无** `RELEASED` 日志、住院侧无残留记录；
7. 并发场景：
   - A. 两个请求同时分配同一床位 → 1 成功 + 1 失败（失败原因为「床位已被占用」），在观记录数 1；
   - B. 同一 visit 同时申请两张不同床位 → 1 成功 + 1 失败（失败原因为「该就诊已有在观记录」），在观记录数 1；
   - C. 两个不同 visit 申请两张不同床位 → 全部成功，两条在观记录各自 `active_visit_id` 唯一；
   - D. 同一请求重复提交（双击/重试）→ 第二次被唯一约束或幂等判断拒绝，不产生第二条记录；
   - E. **入观与转住院同时操作同一 visit** → 只出现一种合理结果（入观先成功则转住院随后关闭留观；转住院先成功则入观被拒），**不得同时出现「有效留观 + 已住院」**；
8. 不存在「CLEANING 床位有在观记录」的数据；
9. 非演示患者被分配到演示床位时，`/api/twin/observation-beds` 不返回其姓名、诊断、联系方式（隐私用例）；
10. **新建留观记录未携带/无法解析 `sceneBedId` 时，Service 必须返回 400 且不新增任何行**——数据库 CHECK 的 C 支会放行这类数据，此用例专门验证 Service 层补位（10.2「C 分支的已知边界」）。

**6.2E**
1. 16 床 3D 颜色与 `bedStatus` 一一对应，互不串色；
2. 点击空床不显示患者；点击占用床显示匿名患者 + 入观时间；
3. 接口失败时空间信息仍可读；
4. 设备/房间/抢救床面板无回归。

**6.2F**
1. 浏览器真实走通「分配 → 离观 → 清洁 → 可用」，面板文本与状态一致；
2. 全部校验脚本与工程检查 PASS；
3. 报告中如实记录未覆盖项。

---

## 14. Git 与变更声明

- 本阶段**仅新增**本文件：`spatial/phase6/phase6.2A-observation-bed-domain-design.md`；
- v1.1 / v1.2 / v1.3 三轮技术审查修订**同样只修改本文件**，未新增任何源码、配置、SQL、JSON、种子文件；
- 未修改任何源码、配置、数据库、种子、模型；
- 未执行数据库迁移，未启动会写入数据的业务流程；
- 所有「建议新增 / 需要修改」内容均为**设计**，不代表已实现。

---

## 15. 设计审查修订记录

### 15.1 v1.1 修订（第一轮审查，9 项）

第一版（v1.0）针对技术审查提出的 9 项问题做定点修订。**B′ 核心方案未变更**：`EmergencyBed`（床位资源）+ `EmergencyObservation.bedId`（过程关联）+ `EmergencyBedStatusLog`（资源状态历史），不新增独立分配表，16 床沿用 `OBS-29-01 … OBS-32-04`，`emergency-beds.json` 仍是单一真源。

| # | 审查意见 | 修订位置 | 修订内容 | 理由 |
| - | -------- | -------- | -------- | ---- |
| 1 | `@Profile("!prod")` 不足以界定演示环境 | §0-4、§7.4.1、§11 6.2C、§12 R13 | 删除 `!prod` 判据；改为**双条件显式开启**：`@ConditionalOnProperty(app.demo-data.enabled=true)`，且默认 `false`、`dev` 显式 `false`；新增 `application-demo.yml` 指向独立 H2 演示库；`demo` 与 `dev` 互斥；含 `prod` 且开关为 true 时**启动失败** | `production` / `release` / 无 profile 都不会被错误判为演示环境；dev 连接真实 PostgreSQL，不能仅因「不是 prod」就写入虚构患者 |
| 2 | 只锁床位无法防止同一 visit 占两张床 | §3.3（整节重写）、§11 6.2D、§12 R10、§13 6.2D-5 | 固定锁顺序 `lockVisit(visitId) → lockBed(sceneBedId)`；同事务内完成「visit 无在观 → 床 AVAILABLE → 床无在观 → 插入」；新增可空唯一列 `active_bed_id` / `active_visit_id` 作为数据库级兜底；给出无死锁论证与 A/B/C/D 四场景期望结果 | 两个请求锁不同床位时，只有 visit 级锁 + 唯一约束才能覆盖；仅靠 Service 校验在并发下必然失效 |
| 3 | 转住院缺少事务原子性 | §3.4.1（新增）、§11 6.2D、§12 R15、§13 6.2D-3/4 | 明确 `transferToInpatient` 为单事务：住院登记 → 关闭留观 → 释放急诊床位 → 写 `RELEASED`；统一 `PROPAGATION_REQUIRED`；**禁止 `REQUIRES_NEW`**（否则释放日志会先提交）；标注自调用会绕过代理；失败用例（住院登记失败必须全部回滚）纳入验收 | 原实现「不关闭留观」已是真实缺口；修复若拆成多事务，会把「半完成状态」从 bug 升级为设计缺陷 |
| 4 | `restore` 可处理 CLEANING，绕过清洁流程 | §5.3、§8.3、§12 R16、§13 6.2D-2 | `restore` 前置条件改为**必须为 `OUT_OF_SERVICE`**；`cleaning/complete` 必须为 `CLEANING`；新增 2×3 边界表与 4 条非法操作（含对 CLEANING 调 restore、对 OUT_OF_SERVICE 调 cleaning/complete）；三处（状态表 / 接口表 / 验收用例）交叉一致 | 清洁是感染控制环节，允许 restore 跳过会让「清洁中」状态形同虚设 |
| 5 | 裸 `Long` 导致数据库无引用完整性 | §3.2、§2.4、§10（整节重写）、§11 6.2B、§13 6.2B-3/4/5 | Java 层继续裸 `Long`，但数据库建立**真外键** `bed_id → emergency_bed(id)`、`status_log.bed_id`、`status_log.observation_id`，均 `ON DELETE RESTRICT`；4 个唯一约束 + 2 个索引；新增 `DatabaseConstraintInitializer` 幂等执行 DDL 并做启动自检（v1.1 为 6 项，**v1.2 已扩为 10 项**，见 15.2）；给出 H2/PG 差异、`constraints-*.sql` 与逆序回滚脚本 | `ddl-auto: update` 对外键/唯一约束/索引的创建不可靠，且 H2 与 PG 行为不同；「对象模型轻量」不能成为「数据可悬空」的理由 |
| 6 | `count() > 0` 无法识别部分初始化 | §7.4.2、§11 6.2C、§12 R14、§13 6.2C-3/5/6/7 | 改为 `inspect()` 只读判定四态：`ABSENT` 整批单事务写入、`COMPLETE` 跳过、`PARTIAL` / `CONFLICT` **抛异常阻断启动并列出明细**；全流程无 `delete`、无覆盖；明确 5 项判定口径 | 部分初始化若被静默跳过，会留下「宣称 16 床、实际 13 床」的演示环境，且没有任何线索 |
| 7 | 隐私放行只依据床位 `demoData` | §2.2、§3.1、§8.1、§12 R12、§13 6.2D-7 | 新增 `EmergencyObservation.demoData`（默认 false）；诊断放行条件改为「`observation.demoData=true` **且** 患者证件号以 `DEMO` 开头」；床位 `demoData` 明确**不得**作为放行依据；身份字段（姓名/电话/住址/证件号）继续不出现在孪生 API；确认 `Patient.idCard = varchar(18) unique not null` 且无格式校验，`DEMO`+14 位数字正好 18 字符可安全使用 | 真实患者被安排到演示床时，若按床位放行就会泄露真实诊断，属于隐私口径回退 |
| 8 | 字段语义：`roomCode` 与状态时间含混 | §2.2、§5.4、§6.2、§6.3、§8.1、§9.3、§12 R17 | `roomCode` 更名 `sceneRoomId`，并注明「空间侧房间标识，不是已证实业务房间号」，6.4 另设 `businessRoomId`；`statusChangedAt` 限定为**运营状态**变更时间；新增三种时间语义表（运营状态时间 / 占用发生时间 / 业务事件时间），API 与面板统一展示 `lastEventAt + lastEventType` | 避免把 `f1-r29` 误当业务房间号；避免床位变成 OCCUPIED 后面板仍显示上一次清洁时间 |
| 9 | 需要逐项修订记录 | 本节、文档头部版本号 | 文档升级为 v1.1，新增本节，逐项记录修订位置与理由 | 让后续 6.2B 实施者能区分「原方案」与「审查后强制要求」，避免回退到被否决的做法 |

### 15.2 v1.2 修订（第二轮审查，7 项）

第二轮审查认可 B′ 架构与 6.2B~6.2F 拆分，仅要求闭合以下细节。

| # | 审查意见 | 修订位置 | 修订内容 | 理由 |
| - | -------- | -------- | -------- | ---- |
| 10 | §10.5 自检漏掉第三条外键 `fk_log_observation` | §10.4、§10.5、§10.6、§11 6.2B、§13 6.2B-3 | 自检从 6 项扩为 **10 项**：3 条外键全部逐条校验，且用 `DatabaseMetaData.getImportedKeys` 比对「引用列 → 被引用表.列」三元组，而非只看约束名；统一约束名 `fk_obs_bed` / `fk_log_bed` / `fk_log_observation` | 只检查部分外键会制造「全部通过」的假象；日志与留观记录的关联一旦缺失，历史追溯会出现悬空 ID |
| 11 | UNIQUE 不能保证 `active_*` 与原始字段一致 | §3.1、§10.2、§10.4、§10.5、§11 6.2B、§12 R19、§13 6.2B-6 | 新增表级 `ck_obs_active_consistency`：只允许 A 有效在观（`active_bed_id=bed_id` 且 `active_visit_id=visit_id` 且 `status='OBSERVING'` 且 `discharge_time IS NULL`）、B 已结束（active 均为 NULL 且 `discharge_time IS NOT NULL`）、C 6.1 历史（`bed_id IS NULL` 且 active 均为 NULL）；自检第 8 项核对 CHECK 定义文本 | 唯一约束只能防重复值，不能防「字段写错」；CHECK 才能把「active 必须等于原始关联」变成数据库不可违反的规则 |
| 12 | dev PostgreSQL 的结构变更边界不清晰 | §7.4.1、§10.4、§10.7、§10.8、§11 6.2B/6.2C、§12 R18、§13 6.2B-7/6.2C-5 | 明确「结构变更」与「数据初始化」是两套边界：`dev` 的 `ddl-auto` 改为 **`none`**、约束模式 `off`；`apply` 在 PG 下要求库名 ∈ 白名单（默认仅 `hospital_phase62_test` / `hospital_phase62_ci`）；6.2B 结构验证优先在默认 H2 / `demo` H2 / 一次性 PG 测试库完成；现有 `hospital` 库只读不写 | 没有插入演示患者，不代表没有改动开发库结构；`ddl-auto: update` 会在启动时静默加表加列 |
| 13 | `lockVisit` / `lockBed` 被放进 `EmergencyObservationRepository` | §11 6.2B、§13 6.2B-8 | `lockVisit` → `EmergencyVisitRepository`；`lockBed` → `EmergencyBedRepository`；`EmergencyObservationRepository` 只保留 `findActiveByBedId` / `findActiveByVisitId` / `findByBedId`；锁顺序仍为 `visit → bed` | 仓储职责与锁定实体一致，避免「在 observation 仓储里锁 visit」的语义错位，也降低后续维护误用风险 |
| 14 | `cleaningRequired=false` 允许跳过清洁 | §3.4、§3.4.1、§5.3（删 T4、重编号 T4~T6）、§7.2、§8.3、§11 6.2D、§12 R20、§13 6.2D-3 | 删除 `OCCUPIED → AVAILABLE` 转换与 `cleaningRequired` 参数；离观/转住院统一 `OCCUPIED → CLEANING`；删除日志中两张历史床位的说明补上 `CLEANING_COMPLETED`；状态表/接口表/演示交互/验收四处同步 | 医院场景下清洁是必要环节；保留快捷分支会让「清洁中」状态可被绕过，演示价值也下降 |
| 15 | 回滚脚本只写「删除新增列」 | §10.6 | 逐列列出 `active_visit_id`、`active_bed_id`、`bed_id`、`demo_data` 的删除顺序；完整逆序为 CHECK → 3 FK → 4 UNIQUE → 2 索引 → 4 列 → 2 表；明确保留 `bed_no`、全部历史行、患者/就诊/留观/住院床位数据；区分代码回滚（`git revert`）与结构回滚（SQL），声明 `git reset` 不等于数据库回滚 | 笼统描述会在真实回滚时漏项，导致列/约束残留 |
| 16 | 版本与一致性检查 | 文档头、§0-6、§5.3、§10、§11、§12、§13、本节 | 版本升级 v1.2；自检数量、约束数量、合法/非法转换数量在 DDL/初始化器/自检/回滚/验收五处对齐 | 避免同一事实在不同章节出现不同数字 |


### 15.3 v1.3 修订（第三轮审查，7 项）

| # | 审查意见 | 修订位置 | 修订内容 | 理由 |
| - | -------- | -------- | -------- | ---- |
| 17 | CHECK 使用裸等式，NULL → UNKNOWN 会被放行 | §3.1、§10.2、§10.4、§10.5（新增 10.5.1）、§11 6.2B、§12 R21、§13 6.2B-6 | A 支补 `visit_id IS NOT NULL`、`status IS NOT NULL`、`active_bed_id IS NOT NULL`、`active_visit_id IS NOT NULL`；B 支把 `status <> 'OBSERVING'` 改为 `status IN ('DISCHARGED','ADMITTED')`；C 支保持不变；新增 7 条负向插入用例，前 6 条必须被拒、第 7 条必须成功；自检第 8 项改为校验定义文本是否含这些谓词 | SQL 三值逻辑下 CHECK 允许 UNKNOWN 通过；只写等式无法保证 active 非空，等于约束失效 |
| 18 | 转住院缺少 visit 级锁，可能与入观交错 | §3.3.3（新增场景 E）、§3.4.1、§11 6.2D、§12 R10、§13 6.2D-7 | `transferToInpatient` 入口先 `lockVisit`，再查有效留观、锁急诊床、最后锁住院 Bed；统一全序 `EmergencyVisit → EmergencyBed → 住院 Bed`；要求审查 `InpatientService.admit` 不得反向锁急诊资源；新增 A~E 并发验收 | 只保证原子性不保证互斥；两个流程交错会留下「已住院 + 有效留观」 |
| 19 | 普通离观接口接受 `ADMITTED` | §3.4、§5.3、§8.3、§11 6.2D、§12 R22、§13 6.2D-4 | `/discharge` 仅接受 `DISCHARGED`，传 `ADMITTED` 返回 400 且不释放床位、不写日志；`ADMITTED` 只能由 `transferToInpatient` 写入；`closeByVisit` 不暴露给普通 Controller | 否则可以「只改状态不办住院」，业务状态与实际操作脱节 |
| 20 | §13 要求启动 dev 对比现有 PG，与「不连现有库」矛盾 | §11 6.2C-5、§12 R18、§13 6.2B-3/7、§13 6.2C-5 | 删除「启动 dev 对比表/列」；改为配置静态审查（`ddl-auto: none`、约束模式 `off`、演示开关 `false`）；PG 运行验证仅限白名单测试库，无测试库则记录 `NOT RUN`；H2 承担主要运行验证 | 不能一边禁止连接现有库，一边把「启 dev 对比结构」作为验收项 |
| 21 | `dataScope: "dev-seed-demo"` 与实际环境不符 | §8.1 | 改为 `"demo-profile-seed"` | 数据来自 demo profile 的独立 H2，不是 dev PostgreSQL，标识必须准确 |
| 22 | 版本与一致性检查 | 文档头、§0、§15、附录 | 版本升级 v1.3；新增本节；在一致性核对表中补充 v1.3 的五项结论 | 让最终审核能逐项确认边界问题已关闭 |

**修订后的一致性核对（v1.3）**

| 核对项 | 结论 |
| ------ | ---- |
| B′ 核心方案 | 未推翻：仍为 `EmergencyBed` + `EmergencyObservation.bedId` + `EmergencyBedStatusLog`，仍不建 `EmergencyBedAssignment` |
| 状态转换表 / API 表 / 验收用例 | 三处全部对齐 **T1~T6**、`cleaning/complete` 与 `restore` 互斥、**12 条非法操作**；不存在 `OCCUPIED → AVAILABLE`；`/discharge` 只接受 `DISCHARGED`；验收见 §13 6.2D-1/2/3/4 |
| 演示环境隔离（数据） | 默认关闭 + `demo` profile + 显式属性；dev/生产不可能自动写入演示患者（§7.4.1、§12 R13、§13 6.2C-5） |
| 数据库结构边界（v1.3） | dev PG 为 `ddl-auto: none` + 约束模式 `off`；**不启动 dev 连接 PG**，仅静态审查；PG 运行验证仅限白名单测试库，无库则 `NOT RUN`（§10.4、§12 R18、§13 6.2B-3/7） |
| 并发防护（v1.3） | 同一 visit 与同一床位均有「锁 + 唯一约束」；入观与转住院统一全序 `visit → 急诊 bed → 住院 bed`，场景 A~E 覆盖（§3.3、§3.4.1、§13 6.2D-7） |
| 转住院原子性与入口 | 单事务 + 禁止 `REQUIRES_NEW` + 失败回滚；`ADMITTED` 仅由 `transferToInpatient` 产生（§3.4.1、§8.3、§13 6.2D-4/5/6） |
| 引用完整性（v1.3） | **3 条真外键**（含 `fk_log_observation`）+ 4 UNIQUE + 1 CHECK + 2 索引 + **10 项**启动自检 + 逐列回滚（§10、§13 6.2B） |
| active 字段语义（v1.3） | CHECK 显式 `IS NOT NULL` + `status IN (...)`，无 UNKNOWN 绕过路径；7 条负向插入为强制验收（§10.2、§10.5.1、§13 6.2B-6） |
| 清洁流程（v1.3） | 删除 `cleaningRequired`；离观/转住院一律进入 CLEANING，无任何绕过路径（§3.4、§5.3、§8.3、§13 6.2D-3） |
| 部分初始化 | `PARTIAL` / `CONFLICT` 阻断启动，不静默（§7.4.2、§13 6.2C-6/7） |
| 隐私依据 | 基于 `observation.demoData` + `DEMO` 证件号，而非床位标记；`dataScope=demo-profile-seed`（§8.1、§13 6.2D-9） |
| 回滚（v1.3） | CHECK → 3 外键 → 4 唯一约束 → 2 索引 → 4 个新增列 → 2 张新表；保留 `bed_no` 与全部历史数据；代码回滚与结构回滚分开（§10.6） |

### 15.4 v1.3 最终 SQL 核查（第四轮，仅核查）

审查方要求对 §10.4 的**实际 SQL 原文**逐条核对，而不是复述摘要。核查结论：

| 核查项 | 结论 | 处理 |
| ------ | ---- | ---- |
| A 支是否含 `bed_id IS NOT NULL` | **已存在**（不是摘要遗漏） | 无需修改，原文保留 |
| A 支是否含 `visit_id IS NOT NULL` / `status IS NOT NULL` / 两个 `active_* IS NOT NULL` | **已存在** | 无需修改 |
| B 支是否含 `status IS NOT NULL` | **已存在** | 无需修改 |
| B 支是否含 `visit_id IS NOT NULL` | **原先缺失** | 本轮补入（`visit_id` 为既有非空列，属防御性冗余，不改变语义） |
| C 支是否兼容 6.1 历史记录 | 是 | 保留 |
| C 支能否区分历史记录与新建无床记录 | **不能** | 新增「C 分支的已知边界」说明，并在 §11 6.2D、§13 6.2D-10 明确由 Service 层强制 `sceneBedId` |
| 是否存在 UNKNOWN 绕过路径 | 否 | 三支均以 `IS NULL` / `IS NOT NULL` 贯穿，任一 FALSE 即整支 FALSE，整体不会为 UNKNOWN |

本轮仅修改本文件的 §10.2、§10.4、§11 6.2D、§13 6.2D 与本节；**未执行任何 SQL、未连接任何数据库**。

---

## 附录 A：术语与状态对照

| 概念 | 取值 | 载体 |
| ---- | ---- | ---- |
| 床位运营状态 | `AVAILABLE` / `CLEANING` / `OUT_OF_SERVICE` | `emergency_bed.operational_status`（持久化） |
| 床位展示状态 | `AVAILABLE` / `OCCUPIED` / `CLEANING` / `OUT_OF_SERVICE` | API 计算（不持久化） |
| 留观状态 | `OBSERVING` / `DISCHARGED` / `ADMITTED` | `emergency_observation.status`（已存在） |
| 床位事件 | `ASSIGNED` / `RELEASED` / `CLEANING_COMPLETED` / `OUT_OF_SERVICE` / `RESTORED` | `emergency_bed_status_log.event_type` |
| 急诊就诊状态 | `WAITING` / `IN_TREATMENT` / `RESCUING` / `OBSERVING` / `COMPLETED` | `emergency_visit.status`（已存在） |

## 附录 B：本设计对 6.1 结论的继承与变更

| 6.1 结论 | 6.2A 处理 |
| -------- | --------- |
| 16 张床全部 `UNCONFIRMED`，`bedNo=null` | 继承其**事实判断**（当时确无证据）；6.2A 通过「声明演示编号规范 + 单一真源」建立自有身份，`bindingStatus` 变为 `BOUND` 且 `evidence=DEMO-STANDARD-v1` |
| 禁止按序号推算 `b29-01 → 留观-01` | **继续禁止**；新编号不恢复旧字符串，也不声称与 `留观-01` 有任何对应关系 |
| 不得把 `留观-01` 分配给某张三维床 | **继续遵守**；该记录保持 `bedId=null` |
| 无在观记录 ≠ 床位空闲 | **继续遵守**；空闲由 `operationalStatus=AVAILABLE` 显式表达 |
| 留观床状态由业务记录派生 | 继承，并明确「OCCUPIED 推导 + 其余显式存储」的边界 |
