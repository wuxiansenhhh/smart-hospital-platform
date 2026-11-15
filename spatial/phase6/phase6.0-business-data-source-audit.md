# 阶段 6.0：核心业务对象数据源审计与接入方案设计

- 项目：`D:\Study\JAVA\medica-project\hospital`
- 审计基线：`feature/phase5.2-equipment-link`，HEAD `f87f3f1`，审计开始前工作区干净
- 本阶段性质：**只读审计**。未修改任何源代码、实体、Schema、数据库记录、空间映射 JSON、GLB 或设备映射体系；仓库中唯一新增文件是本报告
- 数据口径：本报告所有"有/没有"的结论均标注文件与行号，未逐项核实的字段明确写"未核实"
- 隐私：不输出任何患者姓名、身份证、电话，仅使用字段名与统计数量

---

## 0. 一句话结论（先看这里）

| 问题 | 结论 |
| -- | -- |
| 24 张急诊展示床能否接后端？ | **只有留观室 16 张存在可用业务锚点**（`EmergencyObservation.bedNo`），但该字段是自由文本（种子数据写死 `"留观-01"`），与三维 `b29-01` 之间**没有映射**；抢救室 8 张**完全没有床位锚点**（`EmergencyRescue` 无 roomId/bedNo） |
| 68 个房间能否接后端？ | **不能直接接**。数据库**不存在**通用房间实体（`HospitalRoom`/`ClinicRoom`/`ExamRoom` 均未发现），只有 `OperatingRoom`（手术室）一个专用实体，而 1F 的 68 个房间中**没有任何一个手术室**，故 68 个房间当前**全部无业务实体** |
| 医生—诊室能否建立绑定？ | **不能，现在没有任何字段可支撑**。`Doctor` 只有 `deptId`，`Schedule` 只有 `doctorId/deptId/visitDate/timeSlot`，`Appointment`/`Visit` 均无房间字段。任何"按科室推诊室""按数组顺序分配诊室"都是伪造关联 |
| 设备链路是否需要返工？ | **不需要**。但必须明确：`/api/twin/equipment` 的 `status` 是**检查任务状态聚合**，不是设备在线/故障状态 |
| 下一个闭环应该做什么？ | **留观床位（16 张）优先于房间**：它是唯一同时具备"业务实体 + 业务状态 + 空间锚点文本"的对象，代价最小、语义最干净 |

---

## 1. 现有业务实体清单

后端 `backend/src/main/java/com/hospital/domain/` 实测（字段取自实体声明，未逐项列出审计字段）：

| 业务实体 | 实体路径 | 主要字段（实测） | 关联实体 | 业务含义 | Service | API |
| -- | -- | -- | -- | -- | -- | -- |
| Bed | domain/Bed.java | `id, bedNo, wardName, deptId, deptName, genderLimit, status, occupiedBy, createdAt`（+ 响应字段 `patientName`） | 裸 `deptId`/`occupiedBy` | **住院床位**（病区级，无房间字段） | InpatientService.listBeds() | `GET /api/beds` |
| BedStatus | domain/enums/BedStatus.java | `EMPTY / OCCUPIED / CLEANING` | — | 空床/占用/消毒备用 | — | — |
| Department | domain/Department.java | `id, code, name, category, location, intro` | 无 | 科室；`location` 是**文本位置**（非 roomId） | DepartmentController | `GET /api/departments` |
| Doctor | domain/Doctor.java | `id, deptId, name, title, gender, intro, status` | 裸 `deptId` | 医生；**无任何房间字段** | DoctorController | `GET /api/doctors` |
| Schedule | domain/Schedule.java | `id, doctorId, deptId, visitDate, timeSlot, totalQuota, fee` | 裸 `doctorId/deptId` | 排班号源；**无房间字段** | ScheduleController | `/api/schedules` |
| Appointment | domain/Appointment.java | `id, appointmentNo, patientId, scheduleId, doctorId, deptId, visitDate, timeSlot, seqNo, fee` | 裸 id | 预约；**无诊室字段** | AppointmentController | `/api/appointments` |
| Visit | domain/Visit.java | `id, visitNo, appointmentId, patientId, doctorId, deptId, startedAt, endedAt` | 裸 id | 门诊就诊；**无诊室字段** | VisitController | `/api/visits` |
| ExamRequest | domain/ExamRequest.java | `id, examNo, visitId, patientId, doctorId, examType, itemName, modality, bodyPart, status, reportText, ...` | 裸 id | 检查申请；**无检查室/设备字段** | ExamController | `/api/exams` |
| ExamStatus / ExamType | domain/enums/ | `ORDERED/RECEIVED/IN_PROGRESS/COLLECTED/...`、`CT/MRI/DR/LIS/...`（以枚举定义为准） | — | 检查任务状态 | — | — |
| OperatingRoom | domain/OperatingRoom.java | `id, roomNo, roomName, deptId, deptName, laminarFlow, status, currentSurgeryId` | 裸 id | **手术室**（唯一"房间"实体） | SurgeryController / TwinService | `/api/surgery/rooms` 等 |
| RoomStatus | domain/enums/RoomStatus.java | `IDLE / IN_USE / CLEANING / MAINTENANCE` | — | 手术室状态 | — | — |
| Surgery | domain/Surgery.java | `id, surgeryNo, patientId, deptId, surgeonId, roomId, roomNo, scheduledStart, actualStart, actualEnd, ...` | `roomId` → OperatingRoom | 手术记录 | SurgeryController | `/api/surgery/*` |
| InpatientAdmission | domain/InpatientAdmission.java | `id, patientId, bedId?, admitTime, dischargeTime, status`（未逐项核实全部字段） | 裸 id | 住院入出院 | InpatientService | `/api/inpatient/*` |
| EmergencyTriage | domain/EmergencyTriage.java | `id, triageNo, patientId, nurseId, visitId, chiefComplaint, 生命体征, triageTime` | 裸 `visitId/patientId` | 急诊分诊；**无房间/床位字段** | EmergencyController | `/api/emergency/triage` |
| EmergencyVisit | domain/EmergencyVisit.java | `id, visitNo, triageId, patientId, doctorId, triageLevel, visitTime, doctorTime, endTime` | 裸 id | 急诊就诊；**无房间/床位字段** | EmergencyController | `/api/emergency/*` |
| EmergencyRescue | domain/EmergencyRescue.java | `id, rescueNo, visitId, patientId, leadDoctor, startTime, endTime, duration, outcome` | 裸 `visitId/patientId` | 抢救记录；**无 roomId / bedNo** | EmergencyRescueController | `/api/emergency/rescue/*` |
| EmergencyObservation | domain/EmergencyObservation.java | `id, obsNo, visitId, patientId, **bedNo**, obsDiagnosis, admitTime, dischargeTime, status, dischargeDestination` | 裸 id | 急诊留观；**唯一含床位的急诊实体** | EmergencyController | `/api/emergency/observation/*` |
| Patient | domain/Patient.java | `id, name, gender, idCard, phone, birthDate, address, allergyHistory, pastHistory` | — | 患者主索引 | PatientController | `/api/patients` |
| **HospitalRoom / ClinicRoom / ExamRoom** | — | — | — | **未发现**（全库检索无此类实体） | — | — |

证据要点：

- `Doctor` 字段清单：`domain/Doctor.java:26-46`，无 room 字段。
- `Schedule` 字段清单：`domain/Schedule.java:30-52`，无 room 字段。
- `Appointment` 字段清单：`domain/Appointment.java:34-94`，无 room 字段。
- `Visit` 字段清单：`domain/Visit.java:31-83`，无 room 字段。
- `ExamRequest` 字段清单：`domain/ExamRequest.java:33-121`，无 roomId，只有 `itemName/modality`。
- 唯一房间实体：`domain/OperatingRoom.java:29-56`。
- `Surgery.roomId/roomNo` 指向 `OperatingRoom`：`domain/Surgery.java:84-87`。

---

## 2. 24 张急诊展示床位数据源审查

### 2.1 这批床位的业务定位（实测）

- 前端数据文件：`frontend/src/pages/DigitalTwin/data/floor1Beds.ts`，24 条静态记录，字段仅 `{ id, roomId, status, patient, diagnosis }`，**全部是硬编码演示内容**（含虚构患者名与诊断）。文件首行注释即写明"仅急诊抢救室和留观室有床位"。
- 状态取值：`occupied / available / cleaning`（`BedStatus` 类型的子集），颜色与标签取 `twinTheme.ts`。
- 三维侧：`spatial/mapping/space-objects.json` 的 24 条 `objectType=bed`，`businessId` **全部为 null**，`businessSource` 明确写：
  > `static(floor1Beds.ts) + floor.json precision beds：急诊演示床位（DB Bed 表为住院床位，不属本楼层）`
- 布局：抢救室 4 间各 2 床（f1-r25~r28，共 8 床）+ 留观室 4 间各 4 床（f1-r29~r32，共 16 床），合计 24。

结论：**这 24 张床位在现有代码里没有任何业务定义**——没有床位类型枚举、没有入住/离床/转运/清洁生命周期、没有床位分配记录、没有与患者或急诊业务的外键。它们的状态是纯演示值。

### 2.2 现有 `Bed` 实体能否复用

| 审查项 | 实测结论 | 证据 |
| -- | -- | -- |
| Bed 代表什么 | 住院床位（病区级） | `Bed.java:30-57`，字段 `wardName` |
| 是否属于住院管理 | 是，`InpatientService.listBeds()` 提供列表 | `service/InpatientService.java:159-201` |
| 是否有房间字段 | **没有**，只有 `wardName`（如"内科一病区"） | `Bed.java:36` |
| 状态枚举 | `EMPTY / OCCUPIED / CLEANING` | `enums/BedStatus.java:3-13` |
| 种子数据 | 8 条，`bedNo = 01-01 ~ 02-04`，前 4 条内科一病区、后 4 条外科一病区，默认 EMPTY，2 条 OCCUPIED、1 条 CLEANING | `init/DataSeeder.java:797-890` |
| 能否表示急诊抢救床 | **不能**。它没有床位类型、没有区域、没有急诊语义，且业务归属是住院楼病区 | 同上 |
| 能否建立空间位置关联 | **不能**。没有 roomId，也没有与 1F 的空间编码对应 | 同上 |
| 能否把状态映射到 24 张展示床 | **严禁**。8 条住院床位与 24 张急诊演示床位是两套概念，硬关联即为伪造 | `business-map.json` notes 第 3 条已明确声明 |

### 2.3 急诊业务的床位锚点

| 实体 | 是否有床位/区域字段 | 能否定位到某一间抢救室/留观室 |
| -- | -- | -- |
| EmergencyRescue | **无**（只有 `rescueNo/visitId/patientId/leadDoctor/startTime/endTime/outcome`） | 不能 |
| EmergencyObservation | **有 `bedNo`（String，自由文本）** | 仅能靠 `bedNo` 文本，且无房间字段 |
| EmergencyVisit | 无 | 不能 |
| EmergencyTriage | 无 | 不能 |

关键证据：`EmergencyObservation.java:43` 定义 `private String bedNo;`；`DataSeeder.java:939-986` 中留观记录写死 `obs.setBedNo("留观-01")`。即：**后端确实有一个床位编号文本，但取值域与三维 `b29-01`…`b32-04` 完全不对应，且没有任何校验或外键。**

### 2.4 24 张床位逐项审查表

| 三维床位 ID | 显示名称 | 当前数据来源 | 可用业务实体 | 是否存在显式关联 | 能否展示动态状态 | 需要补充什么 |
| -- | -- | -- | -- | -- | -- | -- |
| `obj-bed-b25-01`（b25-01） | 抢救室 1 · 床位 b25-01 | `floor1Beds.ts` 静态，演示值 occupied（占用），space-objects `businessId=null` | EmergencyRescue（无 roomId / 无 bedNo） | 否（抢救记录不含床位） | 否 | 需先为抢救记录增加床位/房间字段（Schema 变更，单独评审） |
| `obj-bed-b25-02`（b25-02） | 抢救室 1 · 床位 b25-02 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyRescue（无 roomId / 无 bedNo） | 否（抢救记录不含床位） | 否 | 需先为抢救记录增加床位/房间字段（Schema 变更，单独评审） |
| `obj-bed-b26-01`（b26-01） | 抢救室 2 · 床位 b26-01 | `floor1Beds.ts` 静态，演示值 occupied（占用），space-objects `businessId=null` | EmergencyRescue（无 roomId / 无 bedNo） | 否（抢救记录不含床位） | 否 | 需先为抢救记录增加床位/房间字段（Schema 变更，单独评审） |
| `obj-bed-b26-02`（b26-02） | 抢救室 2 · 床位 b26-02 | `floor1Beds.ts` 静态，演示值 cleaning（消毒中），space-objects `businessId=null` | EmergencyRescue（无 roomId / 无 bedNo） | 否（抢救记录不含床位） | 否 | 需先为抢救记录增加床位/房间字段（Schema 变更，单独评审） |
| `obj-bed-b27-01`（b27-01） | 抢救室 3 · 床位 b27-01 | `floor1Beds.ts` 静态，演示值 occupied（占用），space-objects `businessId=null` | EmergencyRescue（无 roomId / 无 bedNo） | 否（抢救记录不含床位） | 否 | 需先为抢救记录增加床位/房间字段（Schema 变更，单独评审） |
| `obj-bed-b27-02`（b27-02） | 抢救室 3 · 床位 b27-02 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyRescue（无 roomId / 无 bedNo） | 否（抢救记录不含床位） | 否 | 需先为抢救记录增加床位/房间字段（Schema 变更，单独评审） |
| `obj-bed-b28-01`（b28-01） | 抢救室 4 · 床位 b28-01 | `floor1Beds.ts` 静态，演示值 occupied（占用），space-objects `businessId=null` | EmergencyRescue（无 roomId / 无 bedNo） | 否（抢救记录不含床位） | 否 | 需先为抢救记录增加床位/房间字段（Schema 变更，单独评审） |
| `obj-bed-b28-02`（b28-02） | 抢救室 4 · 床位 b28-02 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyRescue（无 roomId / 无 bedNo） | 否（抢救记录不含床位） | 否 | 需先为抢救记录增加床位/房间字段（Schema 变更，单独评审） |
| `obj-bed-b29-01`（b29-01） | 留观室 1 · 床位 b29-01 | `floor1Beds.ts` 静态，演示值 occupied（占用），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b29-02`（b29-02） | 留观室 1 · 床位 b29-02 | `floor1Beds.ts` 静态，演示值 occupied（占用），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b29-03`（b29-03） | 留观室 1 · 床位 b29-03 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b29-04`（b29-04） | 留观室 1 · 床位 b29-04 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b30-01`（b30-01） | 留观室 2 · 床位 b30-01 | `floor1Beds.ts` 静态，演示值 occupied（占用），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b30-02`（b30-02） | 留观室 2 · 床位 b30-02 | `floor1Beds.ts` 静态，演示值 occupied（占用），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b30-03`（b30-03） | 留观室 2 · 床位 b30-03 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b30-04`（b30-04） | 留观室 2 · 床位 b30-04 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b31-01`（b31-01） | 留观室 3 · 床位 b31-01 | `floor1Beds.ts` 静态，演示值 occupied（占用），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b31-02`（b31-02） | 留观室 3 · 床位 b31-02 | `floor1Beds.ts` 静态，演示值 occupied（占用），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b31-03`（b31-03） | 留观室 3 · 床位 b31-03 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b31-04`（b31-04） | 留观室 3 · 床位 b31-04 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b32-01`（b32-01） | 留观室 4 · 床位 b32-01 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b32-02`（b32-02） | 留观室 4 · 床位 b32-02 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b32-03`（b32-03） | 留观室 4 · 床位 b32-03 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |
| `obj-bed-b32-04`（b32-04） | 留观室 4 · 床位 b32-04 | `floor1Beds.ts` 静态，演示值 available（空闲），space-objects `businessId=null` | EmergencyObservation.bedNo（String 自由文本，种子仅 "留观-01"） | 否（bedNo 与 sceneBedId 无映射） | 否 | 建立 bedNo ↔ sceneBedId 显式绑定表 + 校验脚本 |

### 2.5 方案比较（仅设计，不实施）

| 方案 | 业务语义 | 需要改动 | 难度 | 风险 | 维护成本 |
| -- | -- | -- | -- | -- | -- |
| **A. 继续保持静态** | 干净，不混淆 | 无 | 无 | 演示价值低，但零风险 | 无 |
| **B. 复用现有急诊数据，仅对可明确关联的床位显示状态** | 语义正确：留观床位由留观记录驱动 | 新增空间↔业务绑定表（如 `bedBindings.json`）+ 只读接口（可复用 `/twin/overview` 或新增 `/twin/beds`）；需为 `EmergencyObservation.bedNo` 定一套可校验编码 | 中 | `bedNo` 是自由文本，若不建立强约束，仍会变成"按名字猜" | 中 |
| **C. 新增独立急诊床位业务模型（与住院 Bed 隔离）** | 最正确，但改动最大 | 新实体 + 表 + 分配记录 + 接口 + 种子数据 | 高 | 本阶段禁止改 Schema；且会与 A/B 并行造成两套床位概念 | 高 |
| **D. 只做 A 级真实关联，其余一律标注"未接入"** | 与 5.2 一致的原则（宁可显示未关联） | 仅前端标注 + 1 个绑定表 | 低 | 演示观感一般 | 低 |

**推荐：先做 B 的"最小子集"——只接留观室 16 张，抢救室 8 张明确标注"业务数据未关联"。** 理由：

1. 留观床位是唯一同时具备业务实体、业务状态（`ObservationStatus`）、时间字段（`admitTime/dischargeTime`）和床位文本锚点的对象；
2. 不需要改 Schema，只需要一张显式绑定表把 `b29-01..b32-04` 与 `bedNo` 对齐（绑定表本身就是"可校验的唯一真源"，与 5.2 的 `equipmentBindings.json` 同构）；
3. 抢救室没有床位锚点，若强行按"每间 2 床、按顺序分配"就是把急救业务伪造出来，明确不做。

---

## 3. 68 个房间数据源审查

### 3.1 房间实体的全局事实

1. **数据库不存在通用房间实体。** 全库只有 `OperatingRoom`（`domain/OperatingRoom.java:29-56`，表 `operating_room`，字段 `roomNo/roomName/deptId/deptName/laminarFlow/status/currentSurgeryId`）。
2. **1F 的 68 个房间里没有任何手术室。** 房间类型分布（`space-objects.json` 的 `meta.roomType` 统计）：`clinic 12、service 9、corridor 7、lobby 5、office 5、lab 5、emergency_rescue 4、emergency_observation 4、radiology 3、treatment 3、nurse_station 3、restroom 3、amenity 2、pharmacy 1、emergency_triage 1、infusion 1` —— 无 `operating`。
3. 因此 `OperatingRoom` **不能**作为 68 个房间的真源，也不能"复用"成通用房间表。
4. `Department.location` 是文本（`Department.java:36`），不是房间编码，不能用于空间关联。
5. 68 个房间在空间映射中全部 `businessId = null`，`businessSource` 统一写：
   > `static(floor1Rooms.ts)：空间配置，数据库无房间实体；动态状态经 /twin/overview 派生`

### 3.2 唯一的"房间状态"来源其实是检查室关键词聚合

`TwinService.buildExamRooms()`（`service/TwinService.java:177-206`）用 5 条硬编码定义派生"检查室状态"：

```java
String[][] defs = {{"CT","CT 检查室","CT"},{"MRI","MRI 检查室","MRI"},{"DR","DR 检查室","DR"},{"超声","超声检查室","B超"},{"检验","检验科","LIS"}};
// itemName.contains(keyword) → inProgress / queued → status = 检查中 / 排队中 / 空闲
```

这意味着：

- 后端返回的"CT 检查室/排队中"**不是某个房间实体的状态**，而是**检查申请记录按物品名关键词聚合**的结果；
- 关键词匹配是 `itemName.contains(...)`（模糊包含），返回值里**没有 roomId**，无法与 `ROOM-F1-R37` 建立可校验关联；
- 68 个房间中只有 r36/r37/r38（DR/CT/MRI 检查室）与 r42~r46（检验科）勉强"名字对得上"，仍属**名称推断**，不是稳定关联。

### 3.3 68 个房间逐项审查表

| 三维房间 ID | 房间名称 | 房间类型 | 当前业务数据源 | 后端实体/字段 | 是否有显式关联 | 建议处理方式 |
| -- | -- | -- | -- | -- | -- | -- |
| `obj-room-f1-r01`（f1-r01） | 门诊大厅 | lobby | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r02`（f1-r02） | 挂号收费窗口 1 | service | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r03`（f1-r03） | 挂号收费窗口 2 | service | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r04`（f1-r04） | 挂号收费窗口 3 | service | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r05`（f1-r05） | 挂号收费窗口 4 | service | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r06`（f1-r06） | 药房 | pharmacy | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `Drug`/`DrugStock`（无房间字段） | 否 | 保持静态 |
| `obj-room-f1-r07`（f1-r07） | 药房取药窗口 | service | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r08`（f1-r08） | 内科诊室 1 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r09`（f1-r09） | 内科诊室 2 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r10`（f1-r10） | 内科诊室 3 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r11`（f1-r11） | 内科诊室 4 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r12`（f1-r12） | 内科诊室 5 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r13`（f1-r13） | 内科诊室 6 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r14`（f1-r14） | 内科治疗室 | treatment | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r15`（f1-r15） | 内科护士站 | nurse_station | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态（C 级空间配置） |
| `obj-room-f1-r16`（f1-r16） | 外科诊室 1 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r17`（f1-r17） | 外科诊室 2 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r18`（f1-r18） | 外科诊室 3 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r19`（f1-r19） | 外科诊室 4 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r20`（f1-r20） | 外科诊室 5 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r21`（f1-r21） | 外科诊室 6 | clinic | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 无房间实体；仅 `Doctor.deptId`/`Schedule.deptId`（科室级） | 否 | 暂保持静态；等 6.2 诊室分配方案 |
| `obj-room-f1-r22`（f1-r22） | 外科换药室 | treatment | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r23`（f1-r23） | 外科护士站 | nurse_station | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态（C 级空间配置） |
| `obj-room-f1-r24`（f1-r24） | 急诊分诊台 | emergency_triage | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `EmergencyTriage`（无 roomId） | 否 | 保持静态 |
| `obj-room-f1-r25`（f1-r25） | 抢救室 1 | emergency_rescue | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `EmergencyRescue`（无 roomId / bedNo） | 否 | 由床位子集反向聚合；先做 6.1b 床位字段 |
| `obj-room-f1-r26`（f1-r26） | 抢救室 2 | emergency_rescue | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `EmergencyRescue`（无 roomId / bedNo） | 否 | 由床位子集反向聚合；先做 6.1b 床位字段 |
| `obj-room-f1-r27`（f1-r27） | 抢救室 3 | emergency_rescue | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `EmergencyRescue`（无 roomId / bedNo） | 否 | 由床位子集反向聚合；先做 6.1b 床位字段 |
| `obj-room-f1-r28`（f1-r28） | 抢救室 4 | emergency_rescue | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `EmergencyRescue`（无 roomId / bedNo） | 否 | 由床位子集反向聚合；先做 6.1b 床位字段 |
| `obj-room-f1-r29`（f1-r29） | 留观室 1 | emergency_observation | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `EmergencyObservation.bedNo`（自由文本） | 否 | 6.1：由床位映射反向聚合房间占用数 |
| `obj-room-f1-r30`（f1-r30） | 留观室 2 | emergency_observation | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `EmergencyObservation.bedNo`（自由文本） | 否 | 6.1：由床位映射反向聚合房间占用数 |
| `obj-room-f1-r31`（f1-r31） | 留观室 3 | emergency_observation | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `EmergencyObservation.bedNo`（自由文本） | 否 | 6.1：由床位映射反向聚合房间占用数 |
| `obj-room-f1-r32`（f1-r32） | 留观室 4 | emergency_observation | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `EmergencyObservation.bedNo`（自由文本） | 否 | 6.1：由床位映射反向聚合房间占用数 |
| `obj-room-f1-r33`（f1-r33） | 急诊护士站 | nurse_station | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态（C 级空间配置） |
| `obj-room-f1-r34`（f1-r34） | 急诊治疗室 | treatment | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r35`（f1-r35） | 急诊医生办公室 | office | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r36`（f1-r36） | DR 检查室 | radiology | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `ExamRequest.itemName` 关键词派生（TwinService L177-206） | 否（无 roomId，仅名称相近） | 可派生"检查任务状态"B 级指标，不作为房间状态 |
| `obj-room-f1-r37`（f1-r37） | CT 检查室 | radiology | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `ExamRequest.itemName` 关键词派生（TwinService L177-206） | 否（无 roomId，仅名称相近） | 可派生"检查任务状态"B 级指标，不作为房间状态 |
| `obj-room-f1-r38`（f1-r38） | MRI 检查室 | radiology | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `ExamRequest.itemName` 关键词派生（TwinService L177-206） | 否（无 roomId，仅名称相近） | 可派生"检查任务状态"B 级指标，不作为房间状态 |
| `obj-room-f1-r39`（f1-r39） | 影像登记处 | service | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r40`（f1-r40） | 影像科阅片室 | office | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r41`（f1-r41） | 影像科报告室 | office | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r42`（f1-r42） | 检验科采血室 | lab | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `ExamRequest.examType=LIS` 聚合派生（同上） | 否（无 roomId） | 可派生"检验任务量"，不定位到具体房间 |
| `obj-room-f1-r43`（f1-r43） | 检验科生化室 | lab | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `ExamRequest.examType=LIS` 聚合派生（同上） | 否（无 roomId） | 可派生"检验任务量"，不定位到具体房间 |
| `obj-room-f1-r44`（f1-r44） | 检验科免疫室 | lab | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `ExamRequest.examType=LIS` 聚合派生（同上） | 否（无 roomId） | 可派生"检验任务量"，不定位到具体房间 |
| `obj-room-f1-r45`（f1-r45） | 检验科体液室 | lab | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `ExamRequest.examType=LIS` 聚合派生（同上） | 否（无 roomId） | 可派生"检验任务量"，不定位到具体房间 |
| `obj-room-f1-r46`（f1-r46） | 检验科微生物室 | lab | `floor1Rooms.ts` 静态，space-objects `businessId=null` | `ExamRequest.examType=LIS` 聚合派生（同上） | 否（无 roomId） | 可派生"检验任务量"，不定位到具体房间 |
| `obj-room-f1-r47`（f1-r47） | 检验科报告发放 | service | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r48`（f1-r48） | 输液大厅 | infusion | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r49`（f1-r49） | 输液配药室 | service | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r50`（f1-r50） | 茶水间 | amenity | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r51`（f1-r51） | 卫生间（男） | restroom | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r52`（f1-r52） | 卫生间（女） | restroom | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r53`（f1-r53） | 无障碍卫生间 | restroom | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r54`（f1-r54） | 医患沟通室 | office | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r55`（f1-r55） | 主走廊 | corridor | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r56`（f1-r56） | 横向走廊 A | corridor | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r57`（f1-r57） | 横向走廊 B | corridor | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r58`（f1-r58） | 横向走廊 C | corridor | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r59`（f1-r59） | 急诊专用走廊 | corridor | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r60`（f1-r60） | 母婴室 | amenity | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r61`（f1-r61） | 自助服务区 | service | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r62`（f1-r62） | 安保值班室 | office | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r63`（f1-r63） | 中央候诊厅 | lobby | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r64`（f1-r64） | 儿科候诊区 | lobby | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r65`（f1-r65） | 家属休息区 | lobby | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r66`（f1-r66） | 电梯厅 | corridor | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r67`（f1-r67） | 检验科候诊区 | lobby | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |
| `obj-room-f1-r68`（f1-r68） | 医疗街连廊 | corridor | `floor1Rooms.ts` 静态，space-objects `businessId=null` | 未发现 | 否 | 保持静态 |

### 3.4 房间业务模型设计建议（不实施）

**不建议**建设"大而全的 Room 表"。理由：1F 是聚合演示楼层（`sceneType=aggregated-demo-floor`），68 个房间里 25 个是走廊/大厅/卫生间/茶水间等纯空间要素，给它们建业务实体没有业务方。

分类型处理：

| 房间类型 | 建议 | 理由 |
| -- | -- | -- |
| 诊室（clinic，12） | 等 6.2 医生-诊室绑定设计完成后，再由"诊室分配"反推是否存在 `ClinicRoom` | 现在没有业务方，建表也是空表 |
| 检查室（radiology，3） | **不建房间实体**。把 `ExamRequest` 的模态/物品名映射到 `roomId` 是"业务侧新增字段"，属于 6.2/6.3 范畴 | 现有派生只到关键词级 |
| 检验业务用房（lab，5） | 同上，`ExamType=LIS` 只能派生"检验任务量"，不能定位到具体房间 | 同上 |
| 抢救室/留观室（8） | 先做床位映射（第 2 节），房间状态由床位聚合派生 | 床位先行，房间后置 |
| 手术室 | 1F 无手术室；`OperatingRoom` 保持独立，未来若 3F/4F 建模再复用 | 避免污染 |
| 走廊/大厅/卫生间/服务用房（约 35） | **永久保持 C 级静态空间配置**，不进入业务闭环 | 无业务语义 |

关键原则：**房间的业务身份应当通过"空间映射注册表"表达，而不是强制每个房间都有数据库记录。** 建议在 6.3 引入 `spatial/mapping/room-objects` 类的注册表（与现有 `space-objects.json` 同源），字段至少包含 `sceneRoomId / gltfName / roomType / businessRefType / businessRefId / statusSource`，其中 `businessRefType` 取值 `department | examRoom | operatingRoom | none`。

---

## 4. 医生与诊室绑定审查

### 4.1 实测字段与链路

| 医生业务 ID | 科室 ID | 可能的诊室字段 | 数据来源 | 是否能确定唯一诊室 | 当前风险 |
| -- | -- | -- | -- | -- | -- |
| `Doctor.id` | `Doctor.deptId` | **无** | `domain/Doctor.java:26-46` | **否** | 若按科室推诊室即伪造 |
| 同上 | 同上 | `Schedule.doctorId/deptId/visitDate/timeSlot` | `domain/Schedule.java:30-52` | **否**（无房间） | 排班只到"哪天上下午"，不含地点 |
| 同上 | 同上 | `Appointment.doctorId/deptId/visitDate/timeSlot/seqNo` | `domain/Appointment.java:34-94` | **否** | 预约单无诊室，患者到院后无目的地 |
| 同上 | 同上 | `Visit.doctorId/deptId/startedAt/endedAt` | `domain/Visit.java:31-83` | **否** | 就诊记录也不落房间 |

### 4.2 明确回答

1. `Doctor` 是否有 `roomId/clinicRoomId`：**没有**（`Doctor.java:26-46`）。
2. 是否通过排班关联诊室：**没有**（`Schedule.java:30-52`）。
3. 是否通过科室间接关联诊室：**只有科室，没有诊室**；`Department.location` 是文本（`Department.java:36`）。
4. 预约/就诊记录是否含诊室：**没有**（`Appointment.java`、`Visit.java` 字段清单已核）。
5. 是否存在真实门诊诊室分配流程：**未发现**任何分配表、分配接口或分配记录。
6. 是否存在下标映射或数组顺序关联：**当前代码中未发现**。全库检索 `roomId|clinicRoom|roomNo|诊室` 的全部命中为：`OperatingRoom.roomNo`（`domain/OperatingRoom.java:32`）、`Surgery.roomId/roomNo`（`domain/Surgery.java:84,87`）、`SurgeryScheduleRequest.roomId`（`dto/SurgeryScheduleRequest.java:19`）、`SurgeryService.updateRoomStatus`（`service/SurgeryService.java:295-296`）——均属手术业务；`EventService.java:81` 把 `"诊室"` 写死为事件的地点标签；`TwinService.java:551` 注释提到"诊室"。没有任何把医生/排班/预约映射到具体诊室 ID 的代码。
7. 医生与三维房间是否有稳定绑定：**没有**。

### 4.3 推荐设计（仅建议）

- **不要**在 `Doctor` 上增加固定 `roomId`：门诊医生会按班次换诊室，固定字段必然写错。
- 建议新增**排班-房间分配**关系（二选一，6.2 再定）：
  - 方案 1：`Schedule` 增加 `roomId`（最小改动，仅白天门诊，无独立表）；
  - 方案 2：独立 `DoctorRoomAssignment { id, doctorId, roomId, validFrom, validTo, weekday, timeSlot }`（支持多院区、临时停诊、换诊室）。
- 无论哪种，都必须满足：`roomId` 只能取**注册表**中的值（与三维 `sceneRoomId` 一一对应），禁止按"科室 → 第一个诊室"或数组下标推断。
- 在绑定未建立之前，三维诊室面板只能显示空间信息 + "业务数据未关联"，与 5.2 的未关联处理保持一致。

---

## 5. 已完成的设备业务链路复核

| 审查项 | 结论 | 证据 |
| -- | -- | -- |
| 4 台设备是否都有明确三维身份 | 是，`obj-equip-ct/mri/dr/lis`，GLB 组件节点 22 个，全部 `pickable=true` | 5.2 报告；`spatial/tools/verify-equipment-binding.mjs` PASS |
| `equipmentBindings.json` 是否仍是唯一真源 | 是，未发现第二套映射 | `frontend/src/pages/DigitalTwin/data/equipmentBindings.json` |
| 后端是否返回对应业务 ID | 是，`CT-01/MRI-01/DR-01/LAB-01` 均能在 `/api/twin/equipment` 命中 | 5.2 校验脚本联机 PASS |
| `status` 依据什么计算 | 当日 `ExamRequest` 状态：`IN_PROGRESS/COLLECTED → RUNNING`；仅 `ORDERED/RECEIVED → BUSY`；否则 `IDLE`；手术间取 `OperatingRoom.status` | `TwinService.java:261-328`（判定条件在第 290 行附近） |
| 是否只是业务数量聚合 | **是**。`todayCount` = 当日相关检查申请数，`queueCount` = `queued + inProgress` | 同上 |
| 是否存在语义差距 | **有**。见下方四点区分 | — |
| ECG-01 / OR-01~03 是否有必要进三维 | 当前 1F 无对应模型与坐标，**本阶段不建议补建模**；若未来做，必须明确它们的空间真源 | `space-objects.json` 仅 4 条 equipment |

必须严格区分的四种状态（当前系统只能提供第 1 种）：

- **业务任务状态**（有）：检查申请处于 已开单/已接收/检查中/已采集。
- **设备使用状态**（可近似派生）：由任务状态推断"忙/闲"，但这是"有没有任务"，不是"机器在不在跑"。
- **设备在线状态**（**没有**）：系统没有设备心跳、PACS/ modality worklist、HL7/DICOM 连接记录。
- **设备故障状态**（**没有**）：没有设备报修/故障工单实体。

因此 `/api/twin/equipment` 的 `RUNNING` 只能读作"有检查正在进行"，**不得**表述为"设备在线运行"、"设备健康"。当前前端文案为"当前业务状态"，与本结论一致；若后续要做真正的设备监控，需要新增设备主数据 + 状态上报两个模型，属于 7.0 范畴。

---

## 6. 数字孪生业务对象数据真实性分级

| 级别 | 定义 | 本阶段对象 |
| -- | -- | -- |
| **A 真实业务实体关联** | 有后端实体、稳定业务 ID、可校验关联 | 4 台设备（**身份**部分）、科室列表、医生列表、患者主索引、住院床位（8 条，住院楼）、手术室/手术记录 |
| **B 真实业务模块派生** | 由真实实体聚合，但不是设备/现场实时状态 | 设备 `status/todayCount/queueCount`、检查室"检查中/排队中/空闲"、KPI（门诊量/急诊量/床位占用/手术中/危急值/收入）、医生出诊状态 |
| **C 静态业务配置** | 稳定配置文件，非动态业务记录 | 7 栋建筑（`buildings.ts`）、楼层定义、68 个房间的空间配置、4 台设备的摆位（`placementSource=derived-for-visualization`） |
| **D 静态演示数据** | 前端固定演示内容 | 24 张急诊展示床位的状态/患者/诊断（`floor1Beds.ts`）、房间演示面积等信息 |
| **E 无业务数据来源** | 无实体、无映射 | 68 个房间的**业务状态**、医生**诊室位置**、抢救室**床位状态**、ECG-01/OR-01~03 的**三维表现** |

关键提醒：

- **A 级在开发环境下仍是 DataSeeder 样例**（8 科室、30 医生、100 患者、8 住院床位等，`DataSeeder.java:217-890`），报告中不得表述为"真实医院生产数据"。
- **B 级不得包装成实时监控**。
- **D 级必须显式标注"演示数据"**（当前床位面板已标注"静态演示床位数据"，符合要求）。

---

## 7. 后续业务闭环架构设计（具体到文件与字段）

### 7.1 统一绑定注册表（沿用 5.2 模式，不新建机制）

现状：设备已有 `equipmentBindings.json`；房间/床位没有。

建议（6.1 起逐步落地）：

| 文件 | 内容 | 谁维护 |
| -- | -- | -- |
| `frontend/src/pages/DigitalTwin/data/bedBindings.json` | `{ sceneBedId, gltfName, roomId, businessRefType, businessRefId, statusSource }` | 前端映射层唯一真源 |
| `frontend/src/pages/DigitalTwin/data/roomBindings.json` | `{ sceneRoomId, gltfName, roomType, businessRefType, businessRefId, statusSource }` | 同上 |
| `spatial/tools/verify-object-binding.mjs` | 校验唯一性、双向覆盖、GLB 节点一致、业务 ID 在 API 返回中存在 | 零依赖 Node 脚本 |

`statusSource` 枚举固定为：`examAggregate | observationRecord | rescueRecord | operatingRoom | none`，前端按此决定"能否显示状态"，`none` 一律显示"业务数据未关联"。

### 7.2 后端只读接口（不新增表、不改现有语义）

- **床位**：优先复用 `GET /api/twin/overview`（已含 `beds`）或新增只读 `GET /api/twin/beds`，返回 `{ bedNo, status, patientName?, admitTime?, obsNo? }`，数据源为 `EmergencyObservation` + （未来）急诊床位主数据。
- **房间**：新增只读 `GET /api/twin/rooms`，**不要**建房间表；返回的数据只能来自 `OperatingRoom`（手术室）与 `Department.location`（文本），其余房间 `businessRefType=none`。
- 所有接口沿用现有 `X-Auth-Token` 鉴权与 `ApiResponse` 包装，不改 AuthInterceptor。

### 7.3 前端数据流（与 5.2 同构）

```
三维对象 (objectId) → Raycaster → isXxxPick 判定
  → bedBindings/roomBindings 精确匹配
  → businessRefType === none → 面板显示"业务数据未关联"
  → 否则用 businessRefId 从 /twin/beds|rooms 精确取值
  → 接口失败：面板显示"业务数据获取失败"（复用 campusData.error 模式）
```

### 7.4 对原有业务系统的影响

- 6.1 床位：**零后端改动**即可完成留观 16 床（前提是 `bedNo` 值域与绑定表一致）；若要抢救 8 床，需要在 `EmergencyRescue` 增加 `bedNo`（属于业务字段变更，必须单独评审）。
- 6.2 医生-诊室：需要给 `Schedule` 加 `roomId` 或新增分配表 → **Schema 变更**，必须单独出方案并经确认。
- 6.3 适配层：纯前端 + 只读接口，无 Schema 变更。

---

## 8. 分阶段实施路线

| 阶段 | 任务 | 前置条件 | 是否改 Schema | 预计改动面 |
| -- | -- | -- | -- | -- |
| 6.1 | 留观 16 床业务闭环（`b29-*`~`b32-*` ↔ `EmergencyObservation.bedNo`） | 先确认 `bedNo` 编码规范并回填种子数据 | 否（仅种子数据 + 新增只读接口/绑定表） | 小 |
| 6.1b | 抢救 8 床 | 需 `EmergencyRescue.bedNo` 字段 | **是** | 中，需单独评审 |
| 6.2 | 医生-科室-诊室绑定 | 先确定诊室注册表与排班房间字段方案 | **是** | 中 |
| 6.3 | 统一孪生数据适配层（`statusSource` + 绑定注册表 + 校验脚本） | 6.1/6.2 至少一条跑通 | 否 | 中 |
| 7.0 | 业务态势/运行监控/可视化优化（含 DR 可点击面积、LIS 遮挡） | 6.3 完成 | 否 | 大 |

**6.1 的具体第一步（建议）：**

1. 读 `EmergencyObservation` 现有数据，列出 `bedNo` 的实际取值分布；
2. 定编码：`留观-01 … 留观-16` 与 `b29-01 … b32-04` 的映射规则（房间序号 + 床序号），写入 `bedBindings.json`；
3. 回填 `DataSeeder` 的留观记录使其覆盖 16 张床（**样例数据，需标注**）；
4. 前端床位面板接 `/api/twin/overview` 的留观派生数据；
5. 校验脚本断言：16 条 sceneBedId 唯一、`bedNo` 全部命中、其余 8 床标记 `none`。

---

## 9. 主要风险与优先级

| 风险 | 影响 | 优先级 | 缓解 |
| -- | -- | -- | -- |
| `EmergencyObservation.bedNo` 是自由文本，无约束 | 一旦拼写漂移，映射静默失效 | **高** | 绑定表 + 校验脚本；不使用 `contains` 匹配 |
| 有人试图"复用 8 张住院床位"填 24 张展示床 | 业务概念污染，报告失真 | **高** | 本报告已明确禁止；绑定表 `businessRefType` 只允许急诊相关来源 |
| 用 `Department.location` 文本推房间 | 变成字符串猜测，违反 5.2 原则 | **高** | 设计上禁止，`roomBindings` 只接受注册表 ID |
| 检查室关键词派生被当成"房间状态" | 展示误导 | 中 | 面板文案固定为"检查任务状态"，并注明派生来源 |
| `OperatingRoom` 被误当通用房间表 | 后续大规模返工 | 中 | 明确其仅服务手术业务 |
| LIS/DR 可见性问题 | 演示体验 | 低 | 7.0 处理，不改模型 |

---

## 10. 明确结论（回答报告要求）

1. **最适合优先实现下一个业务闭环的对象**：**留观室 16 张床位**。它同时具备业务实体（`EmergencyObservation`）、状态枚举、时间字段与床位文本锚点，且不需要改 Schema。
2. **必须新增业务模型才能闭环的对象**：抢救室 8 张床（需 `EmergencyRescue.bedNo`）；诊室/检查室（需诊室注册表与排班房间字段）；ECG-01/OR-01~03 的三维表现（需模型与坐标）。
3. **暂时应保持静态演示的对象**：68 个房间（全部）、24 张床中的抢救 8 张、走廊/大厅/卫生间等空间要素、7 栋建筑的内部状态。
4. **不能通过推断建立的关系**：医生 → 诊室（无字段）；科室 → 诊室（只有文本 location）；检查室 → 房间（只有关键词派生）；住院 Bed → 急诊展示床（业务概念不同）；床位顺序 → 床位编号（无编号规则）。
5. **下一阶段应先实现**：6.1 留观床位链路，并在动工前先确认 `bedNo` 编码规范；不要先做房间，也不要做医生-诊室。

---

## 附录：本报告的证据索引

| 结论 | 文件 : 行号 |
| -- | -- |
| Bed 无房间字段、8 条住院床位 | `domain/Bed.java:30-57`、`init/DataSeeder.java:797-890` |
| 留观唯一含 bedNo | `domain/EmergencyObservation.java:43`、`init/DataSeeder.java:939-986` |
| 抢救无床位字段 | `domain/EmergencyRescue.java:31-110` |
| 无通用房间实体 | `domain/` 全目录检索；唯一房间实体 `domain/OperatingRoom.java:29-56` |
| 医生无诊室字段 | `domain/Doctor.java:26-46` |
| 排班/预约/就诊无诊室 | `domain/Schedule.java:30-52`、`domain/Appointment.java:34-94`、`domain/Visit.java:31-83` |
| 检查申请无房间 | `domain/ExamRequest.java:33-121` |
| 检查室状态为关键词派生 | `service/TwinService.java:177-206` |
| 设备状态由检查申请聚合 | `service/TwinService.java:261-328` |
| 孪生端点清单 | `controller/TwinController.java:14-48` |
| 空间映射已声明无房间实体 / 床位未接入 | `spatial/mapping/space-objects.json`（room/bed 条目的 `businessSource`）、`spatial/mapping/business-map.json` 的 `notes` |
| 24 张床位为静态演示 | `frontend/src/pages/DigitalTwin/data/floor1Beds.ts:12-52` |
| 设备映射真源 | `frontend/src/pages/DigitalTwin/data/equipmentBindings.json` |
