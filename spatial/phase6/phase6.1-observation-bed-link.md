# 阶段 6.1：急诊留观床位业务数据接入与三维联动

- 分支：`feature/phase6.1-observation-bed-link`
- 基线提交：`docs(phase6.0): complete business data source audit`
- 报告日期：2026-11-15
- 报告性质：实现 + 真实验收报告（不含任何推断映射）

---

## 0. 一句话结论

**16 张留观床位全部完成了空间侧登记，但在现有代码与数据中没有任何一条能证明 `bedNo` 与具体三维床位对应的证据，因此 16 条绑定全部标记为 `UNCONFIRMED`、`bedNo = null`；本阶段交付的是“可验证的映射机制 + 只读业务接口 + 明确区分未关联/未知的三维面板”，而不是 “16/16 已接入业务状态”。**

这条链路本身已经打通并且可以追溯到真实后端数据：

```
三维床位节点 → bedBindings.json(sceneBedId) → EmergencyObservation.bedNo
                                   ↓（当前 0 条 BOUND，故不参与匹配）
        GET /api/twin/observation-beds → 前端床位详情面板
```

必须先说清楚的一个事实：后端当前确实有 1 条“在观”留观记录，业务床号为 `留观-01`。**但这只说明留观业务存在床位字段，不能说明 `留观-01` 是三维场景里的哪一张床。** 因此本阶段没有把它分配给 `b29-01`，也没有据此生成 `留观-02` … `留观-16`。

---

## 1. 实际床位映射表（16 张留观床，逐张）

映射真源文件：[bedBindings.json](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/DigitalTwin/data/bedBindings.json)（16 条，`sceneBedId` 唯一）。

| # | sceneBedId | gltfName | roomId | bedType | bedNo | bindingStatus | 映射证据 |
| - | ---------- | -------- | ------ | ------- | ----- | ------------- | -------- |
| 1 | b29-01 | BED-B29-01 | f1-r29 | OBSERVATION | null | UNCONFIRMED | 无可用证据（见 1.1） |
| 2 | b29-02 | BED-B29-02 | f1-r29 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 3 | b29-03 | BED-B29-03 | f1-r29 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 4 | b29-04 | BED-B29-04 | f1-r29 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 5 | b30-01 | BED-B30-01 | f1-r30 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 6 | b30-02 | BED-B30-02 | f1-r30 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 7 | b30-03 | BED-B30-03 | f1-r30 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 8 | b30-04 | BED-B30-04 | f1-r30 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 9 | b31-01 | BED-B31-01 | f1-r31 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 10 | b31-02 | BED-B31-02 | f1-r31 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 11 | b31-03 | BED-B31-03 | f1-r31 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 12 | b31-04 | BED-B31-04 | f1-r31 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 13 | b32-01 | BED-B32-01 | f1-r32 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 14 | b32-02 | BED-B32-02 | f1-r32 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 15 | b32-03 | BED-B32-03 | f1-r32 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |
| 16 | b32-04 | BED-B32-04 | f1-r32 | OBSERVATION | null | UNCONFIRMED | 无可用证据 |

统计：`BOUND = 0`，`UNCONFIRMED = 16`。

### 1.1 为什么 16 张全部无法确认（逐条排除的取证）

| 可能的证据来源 | 实际情况 | 代码/文件证据 |
| -------------- | -------- | ------------- |
| 空间映射文件 | 床位条目只有 `objectId/name/gltfName/roomId`，`businessId` 为 `null`，无床号 | `spatial/mapping/space-objects.json`（`objectType=bed` 共 24 条，`businessId` 全为 null） |
| 楼层精度数据 | `floor.json` 的 `beds[]` 只有几何位置与尺寸，没有 `bedNo` | `spatial/floors/demo-1f/floor.json` |
| GLB 节点 extras | 床位根节点 extras 仅 `objectId / objectType / displayName(=bXX-YY) / roomId / pickable`，组件节点为 `displayName(=BED-BXX-YY) / geometryRole=bed_component`；**没有任何床号字段** | `spatial/models/clinical-floor-1f/clinical-floor-1f.glb`（离线解析 JSON chunk） |
| 前端床位数据 | 24 条静态记录只有 `id / roomId / status / patient / diagnosis`，患者名为虚构演示值 | [floor1Beds.ts](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/DigitalTwin/data/floor1Beds.ts#L12-L52) |
| 业务实体 | `EmergencyObservation.bedNo` 为自由文本，`length=16`，无外键、无唯一约束、无编码规则 | [EmergencyObservation.java](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/EmergencyObservation.java#L41-L43) |
| 种子数据 | 全库仅出现一个床号字面量 `留观-01`，且该记录没有任何指向三维床位的字段 | `init/DataSeeder.java`（急诊留观种子段，`obs.setBedNo("留观-01")`） |
| 其他业务实体 | `EmergencyRescue` 无 `bedNo`/`roomId`；`EmergencyTriage`、`EmergencyVisit` 无房间/床位字段 | `domain/EmergencyRescue.java`、`EmergencyTriage.java`、`EmergencyVisit.java` |
| 住院 Bed 表 | `bed_no` 为 `01-01 ~ 02-04` 的住院病区床位，无 `roomId`，与 1F 急诊展示床无关联字段 | [Bed.java](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/Bed.java#L30-L57) |

**结论：把 `留观-01` 分配给 `b29-01` 只能依靠“序号巧合”这一推断，属于本阶段明令禁止的行为，因此不建立该绑定。**

---

## 2. 后端数据来源

### 2.1 使用的实体与仓储

| 项 | 内容 |
| -- | ---- |
| Entity | `com.hospital.domain.EmergencyObservation`（表 `emergency_observation`） |
| Repository | `com.hospital.repository.EmergencyObservationRepository`（直接复用，未新增方法） |
| Service | `com.hospital.service.TwinService#observationBeds()`（新增只读聚合方法） |
| Controller | `com.hospital.controller.TwinController#observationBeds()` → `GET /api/twin/observation-beds` |
| 认证 | 沿用 `AuthInterceptor` + `X-Auth-Token`，未新增任何放行规则 |
| DTO | 直接返回 `LinkedHashMap`，与现有 `/api/twin/*` 风格一致；未新增 DTO 类 |

关键代码：

- [TwinService.java](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/service/TwinService.java#L610-L668)
- [TwinController.java](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/controller/TwinController.java#L51-L55)

### 2.2 “当前有效留观记录”的判定口径

```
status == ObservationStatus.OBSERVING && dischargeTime == null
```

依据：

- `EmergencyObservation.status` 是枚举字段（`@Enumerated(EnumType.STRING)`），默认 `OBSERVING`（[第 59-61 行](file:///d:/Study/JAVA/medica-project/hospital/backend/src/main/java/com/hospital/domain/EmergencyObservation.java#L59-L61)）。
- `ObservationStatus` 的取值只有 `OBSERVING`（在观）/ `DISCHARGED`（离观）/ `ADMITTED`（转住院）。
- `dischargeTime` 在离观时写入，`admitTime` 入观时由 `@PrePersist` 兜底。

因此 `DISCHARGED` / `ADMITTED` 的历史记录不会被计入“当前在观”，避免把历史留观误读为当前占用。若同一 `bedNo` 存在多条在观记录，接口通过 `duplicateActiveBedNos` 暴露冲突，前端显示“需人工核对”，不做取舍。

### 2.3 能够推导什么、不能推导什么

| 问题 | 结论 | 依据 |
| ---- | ---- | ---- |
| 一条记录代表什么 | 一次急诊留观就诊的业务记录（含床号、入观/离观时间、留观诊断/病程、去向） | 实体字段 |
| 是否代表当前在观患者 | **是**（仅当 `status=OBSERVING` 且未写离观时间） | 状态枚举 + `dischargeTime` |
| 是否有开始/结束时间 | 有：`admitTime` / `dischargeTime` | 实体字段 |
| 是否有离观、出院、转病区状态 | 有：`DISCHARGED` / `ADMITTED` + `dischargeDestination` | 枚举 + 字段 |
| 同一 bedNo 是否可能多条历史记录 | **可能**（无唯一约束），因此必须按状态过滤 | 表结构无唯一索引 |
| 能否判定“床位占用” | **不能**。只有在观记录能说明“该床号有留观业务”；无记录既可能是空床，也可能是尚未登记留观的占用床 | 无床位状态机、无床位分配记录 |
| 能否判定“床位空闲” | **不能**。空缺在观记录 ≠ 床位空闲 | 同上 |
| 能否判定设备/床位在线 | **不能**，本接口与设备层完全无关 | 无传感器/心跳数据 |

因此接口对外只提供 `activeObservationCount / activeBedNos / records[]` 这类**业务记录口径**的数据，并显式返回 `stateSemantics` 说明其不代表物理床位状态。

---

## 3. API 验证

### 3.1 真实请求（本机 Spring Boot 8080 + H2 开发 profile）

```
POST /api/auth/login            {"username":"admin","password":"123456"}   → 200, code=0
GET  /api/twin/observation-beds  Header: X-Auth-Token: <token>              → 200, code=0
GET  /api/twin/observation-beds  无 token                                   → 400（被拦截器拒绝）
```

同一轮回归还验证了 `GET /api/twin/equipment`、`/overview`、`/patients`、`/metrics` 均返回 200 / code=0。

### 3.2 真实响应（原样，2026-11-15T12:25:45）

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "sourceEntity": "EmergencyObservation",
    "sourceField": "bedNo",
    "dataScope": "dev-seed-sample",
    "syncedAt": "2026-11-15T12:25:45.6360225",
    "totalRecordCount": 1,
    "activeObservationCount": 1,
    "unassignedBedNoCount": 0,
    "activeBedNos": ["留观-01"],
    "duplicateActiveBedNos": [],
    "records": [
      {
        "bedNo": "留观-01",
        "status": "OBSERVING",
        "statusLabel": "在观",
        "admitTime": "2026-11-15T11:31:00.596033",
        "dischargeTime": null
      }
    ],
    "stateSemantics": "ACTIVE 仅表示留观记录处于在观状态，不代表物理床位占用/空闲，也不代表设备在线或故障",
    "privacy": "不含患者姓名、证件号、联系方式与诊断内容"
  }
}
```

字段级说明：

- `dataScope = dev-seed-sample`：明确标注这是**开发环境样例数据**，不是真实医院生产数据。
- `records[]` 只含 `bedNo / status / statusLabel / admitTime / dischargeTime`，**不返回** `patientId`、`patientName`、`obsDiagnosis`、`obsProgress`、`visitId`、`obsNo`。
- `totalRecordCount = 1` 与 `activeObservationCount = 1` 相同，说明当前没有历史留观记录；逻辑上二者可以不同（历史记录会增加前者）。

### 3.3 隐私与口径自动断言（`verify-bed-binding.mjs --api`）

脚本对真实响应做了以下断言，全部通过：

1. `sourceEntity === 'EmergencyObservation'`；
2. `dataScope === 'dev-seed-sample'`；
3. `activeObservationCount === records.length`；
4. 响应 JSON 中不存在 `patientName / name / idCard / phone / diagnosis / obsDiagnosis / patientId / visitId` 任一字段名；
5. `records[]` 中每条都是 `status=OBSERVING` 且 `dischargeTime=null`；
6. 所有已确认 `bedNo`（当前 0 条）必须能在后端在观床号集合中找到。

---

## 4. 前端实现

### 4.1 数据加载

| 文件 | 变更 |
| ---- | ---- |
| [api/twin.ts](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/api/twin.ts) | 新增 `TwinObservationBeds` / `TwinObservationBedRecord` 类型与 `getTwinObservationBeds()` |
| [useCampusData.ts](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/DigitalTwin/hooks/useCampusData.ts) | 在原有 4 个并发请求中加入第 5 个 `getTwinObservationBeds()`，共用同一 10s 轮询与 `error` 状态；`Promise.all` 失败时保留上一次成功数据并把错误暴露给面板 |

- 页面卸载时 `clearInterval`，不会残留定时器；轮询只有一处，不会重复请求。
- 未改动 Three.js 场景加载逻辑（`GlbScene.tsx` 未修改）。

### 4.2 映射逻辑

| 文件 | 变更 |
| ---- | ---- |
| [bedBindings.json](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/DigitalTwin/data/bedBindings.json) | 新增：16 条留观床位绑定，唯一真源 |
| [twinMapping.ts](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/DigitalTwin/data/twinMapping.ts) | 新增 `BedBinding` 类型、`BED_BINDINGS`、`resolveBedBinding(sceneBedId)`、`boundBedNoOf(binding)` |

匹配规则（与阶段 5.2 设备映射一致）：

1. 只用 `selectedObject.bedId`（GLB extras）→ `sceneBedId` 精确查找；
2. **只有 `bindingStatus === 'BOUND'` 且 `bedNo` 非空**的记录才参与后端数据匹配；
3. `UNCONFIRMED` 记录一律不匹配任何业务记录，不读取、不猜测、不填充；
4. 不使用显示名称、房间名称、数组下标或房内序号。

### 4.3 详情面板

[index.tsx](file:///d:/Study/JAVA/medica-project/hospital/frontend/src/pages/DigitalTwin/index.tsx#L279-L350) 的床位分支重构为三段：

**A. 空间基础信息**（来自空间映射与前端静态数据）

- 床位类型：`急诊留观床位` / `急诊抢救床位`
- 所属房间、三维对象 ID
- 静态演示状态 + 明确标注“floor1Beds.ts，非后端业务数据”

**B. 留观业务信息**（仅留观床显示，数据来自 `/api/twin/observation-beds`）

| 行 | 未确认映射时的显示 |
| -- | ------------------ |
| 业务床位编号 | `未确认（UNCONFIRMED）` |
| 空间—业务映射 | `未建立`（橙色 Tag） |
| 留观记录 | `未关联（空间—业务映射未确认）` |
| 当前业务状态 | `未知（无法判定占用或空闲）` |
| 数据来源 | `EmergencyObservation.bedNo（只读）` |
| 数据属性 | `开发环境样例数据` |
| 同步时间 | 接口 `syncedAt` |

另外在未确认时追加一行说明：“后端当前在观记录 N 条（业务床号：留观-01），因空间映射未确认，未归属到本床。”，避免用户误以为接口失败。

已确认映射（BOUND）时的分支也已实现并保留：`在观 · 入观时间 …` / `无在观记录（不能据此判定床位空闲）` / 冲突时 `需人工核对`。

**C. 数据说明**

- 留观床：`留观状态由业务记录派生，不是病床传感器或实时检测结果；无在观记录不等于床位空闲。`
- 抢救床：`抢救床位当前为静态演示数据，未接入后端业务数据（EmergencyRescue 无床位字段）。`

异常处理：接口失败时 B 区显示红色 `业务数据获取失败` 并追加“接口异常：<message>”，同时保留 A 区空间信息可读。

> 上述文案已在真实浏览器中逐条读取确认，原文见 5.4 节。

### 4.4 抢救 8 张床

- 未登记进 `bedBindings.json`，因此 `resolveBedBinding()` 返回 `undefined`，`isObservation=false`；
- 面板不渲染 B 区，不会出现任何留观 API 返回值；
- C 区明确写“静态演示数据，未接入业务数据”；
- 不存在把留观数据错误显示在抢救床上的代码路径（B 区渲染条件是 `isObservation && binding`）。

---

## 5. 验证结果

### 5.1 静态映射验证

```
node spatial/tools/verify-bed-binding.mjs
```

断言项与结果：

| # | 断言 | 结果 |
| - | ---- | ---- |
| 1 | 绑定条目数 = 16 | PASS |
| 2 | `sceneBedId` 唯一 | PASS |
| 3 | `objectId / gltfName / roomId` 与 `space-objects.json` 一致 | PASS |
| 4 | `gltfName` 与 GLB 根节点 `name`、组件 `displayName` 一致 | PASS |
| 5 | GLB 床位根节点数 = 空间映射床位数（24） | PASS |
| 6 | 每个 `objectId` 都有 `pickable=true` 的 `bed_component` 节点 | PASS |
| 7 | `UNCONFIRMED` 记录 `bedNo` 必须为 `null` | PASS |
| 8 | `BOUND` 记录 `bedNo` 非空、不重复、`evidence` 不为“未发现可验证依据” | PASS（当前 0 条） |
| 9 | 抢救室 8 张床未被登记进留观绑定 | PASS |
| 10 | `floor1Beds.ts` 24 条床位包含全部已登记 `sceneBedId` | PASS |

输出：`PASS：留观床位绑定、空间映射与 GLB 节点一致`

### 5.2 联机 API 验证

```
node spatial/tools/verify-bed-binding.mjs --api=http://localhost:8080
```

结果：PASS（含 3.3 节全部断言）。

### 5.3 工程检查

| 检查 | 命令 | 结果 |
| ---- | ---- | ---- |
| TypeScript | `npm run typecheck` | PASS（退出码 0） |
| 前端构建 | `npm run build` | PASS（退出码 0） |
| 后端编译 | `mvn -o compile` | PASS（退出码 0） |
| 后端启动 | `mvn -o spring-boot:run`（8080） | PASS |
| 前端启动 | `npm run dev`（5173） | PASS |

### 5.4 浏览器真实交互验证

环境：Chrome（`--headless=new` + SwiftShader）+ CDP `Input.dispatchMouseEvent` / `Runtime.evaluate`，视口 1600×1000，画布 1302×532。

定位方式：固定楼层视图（5 次滚轮缩放到同一层级）后，以 12px 步长像素扫描 + 4px 精扫（共 5684 次真实点击），每次点击后读取面板 DOM 判定命中对象。最终命中坐标如下，并据此逐一复点读取面板全文：

| 对象 | 命中像素 | 结果 |
| ---- | -------- | ---- |
| 留观床 b29-01 | (370,523) | PASS |
| 留观床 b29-02 | (390,551) | PASS |
| 留观床 b29-03 | (470,511) | PASS |
| 留观床 b29-04 | (482,511) | PASS |
| 留观床 b31-01 | (426,599) | PASS |
| 留观床 b31-02 | (454,631) | PASS |
| 留观床 b31-03 | (530,551) | PASS |
| 留观床 b31-04 | (558,579) | PASS |
| 抢救床 b25-01 | (288,398) | PASS（无留观业务区） |
| 抢救床 b26-01 | (328,446) | PASS（无留观业务区） |
| 抢救床 b26-02 | (348,470) | PASS（无留观业务区） |
| 设备对象（obj-equip-mri） | (1017,296) | PASS（设备详情面板） |
| 房间（横向走廊 C，f1-r58） | (600,500) | PASS（房间详情弹窗） |
| 空白处点击 | (1500,690) | PASS（取消选中，面板消失） |

真实面板文本（DOM 归一化后原文，未做改写）：

```text
床位 b29-01
床位类型 急诊留观床位
所属房间 留观室 1
三维对象 ID b29-01
静态演示状态 占用
floor1Beds.ts，非后端业务数据
留观业务信息 · /api/twin/observation-beds（10s 轮询）
业务床位编号 未确认（UNCONFIRMED）
空间—业务映射 未建立
留观记录 未关联（空间—业务映射未确认）
当前业务状态 未知（无法判定占用或空闲）
数据来源 EmergencyObservation.bedNo（只读）
数据属性 开发环境样例数据
同步时间 2026-11-15T12:31:04.1971046
后端当前在观记录 1 条（业务床号：留观-01），因空间映射未确认，未归属到本床。
未确认依据：未发现可验证依据：space-objects.json / floor.json / GLB extras 均无业务床号；DataSeeder 仅出现 "留观-01"，且无空间指向
留观状态由业务记录派生，不是病床传感器或实时检测结果；无在观记录不等于床位空闲。
```

```text
床位 b25-01
床位类型 急诊抢救床位
所属房间 抢救室 1
三维对象 ID b25-01
静态演示状态 占用
floor1Beds.ts，非后端业务数据
抢救床位当前为静态演示数据，未接入后端业务数据（EmergencyRescue 无床位字段）。
```

b31-01 / b29-02 / b29-03 / b31-04 的面板文本与 b29-01 结构一致，仅“所属房间 / 三维对象 ID / 静态演示状态”不同（分别为 留观室 3、留观室 1、留观室 1、留观室 3；b29-03 与 b31-04 静态状态为“空闲”）。b26-01 与 b26-02 的面板文本与 b25-01 结构一致（抢救室 2、静态演示状态“消毒中”）。

结论：
1. 8 张留观床均渲染 B 区，全部显示“未确认 / 未建立 / 未关联 / 未知”，没有任何一张床把 `留观-01` 显示为自己的业务床号；
2. 3 张抢救床均不渲染 B 区，符合 4.4 节设计；
3. 接口确实返回了 1 条在观记录，面板以“后端当前在观记录 1 条”如实提示，而不是吞掉数据；
4. 空白点击后面板消失，未出现残留选中状态。

Console：仅 2 条既有噪声（`favicon.ico 404`、`autocomplete` 建议），无 JS 异常（`Runtime.exceptionThrown = 0`）。Network：除 `favicon.ico` 404 外无 ≥400 响应。

> 覆盖率说明：本轮像素扫描命中 **11 张不同床位**，其中留观 8 张（b29-01~04、b31-01~04）、抢救 3 张（b25-01、b26-01、b26-02）。**剩余 8 张留观床（b30-01~04、b32-01~04）未被像素命中**，仅由静态校验 + 同一面板代码路径覆盖。未命中的原因是这些床位在同一缩放层级下被上层墙体/顶板遮挡，属于可视化遮挡问题（阶段 6.0 已记录），本阶段不处理，也没有为了凑满 16/16 而调整相机或伪造点击结果。

---

## 6. 尚未完成事项

1. **16 张床位的业务床号全部未确认**：现有代码/数据中不存在可追溯的 `sceneBedId ↔ bedNo` 证据，`BOUND = 0`。
2. **没有任何一张床位展示真实业务状态**：因为没有已确认映射，前端按设计显示“未建立 / 未知”，而不是伪造占用或空闲。
3. **无法判定床位占用/空闲**：`EmergencyObservation` 没有床位状态机、没有床位分配记录、没有床位释放事件，只能判定“有/无在观业务记录”。
4. **`留观-01` 仍是一条未落位的业务记录**：后端有数据，但不知道是 3D 场景中的哪张床，需要业务方给出床位编号规范。
5. **抢救 8 张床未接入业务数据**：`EmergencyRescue` 无 `bedNo` / `roomId`，接入必须以独立业务模型为前提，本阶段禁止新增。
6. **8 张留观床（b30-01~04、b32-01~04）未在浏览器中被像素命中**（见 5.4 覆盖率说明），仅由静态校验与同一面板代码路径覆盖。
7. **68 个房间、医生—诊室绑定**：按阶段约束未触碰。

### 如何把 UNCONFIRMED 变成 BOUND（后续只需改数据，不改代码）

前提是业务侧提供**床位编号规范**（例如“留观室 1 的 4 张床依次为 留观-01~04，对应 roomId=f1-r29 内床位顺序为 …”），并给出可追溯出处。然后：

1. 在 `bedBindings.json` 对应记录写入 `bedNo`、`bindingStatus: "BOUND"`、`evidence`（出处）；
2. 重跑 `node spatial/tools/verify-bed-binding.mjs --api=http://localhost:8080`；
3. 前端无需改动，床位面板会自动展示真实留观状态。

---

## 7. Git 信息

- 分支：`feature/phase6.1-observation-bed-link`（从 `feature/phase5.2-equipment-link` 的 6.0 审计提交创建）
- 基线提交：`docs(phase6.0): complete business data source audit`（294a4f6）
- 本阶段提交：`feat(phase6.1): link observation beds to EmergencyObservation`（1cbf668，9 files changed, 1058 insertions(+), 6 deletions(-)）

变更文件：

| 文件 | 类型 |
| ---- | ---- |
| `backend/src/main/java/com/hospital/service/TwinService.java` | 修改（新增只读方法 + repository 注入） |
| `backend/src/main/java/com/hospital/controller/TwinController.java` | 修改（新增 GET 端点） |
| `frontend/src/api/twin.ts` | 修改（新增类型与请求函数） |
| `frontend/src/pages/DigitalTwin/hooks/useCampusData.ts` | 修改（并入第 5 个并发请求） |
| `frontend/src/pages/DigitalTwin/data/bedBindings.json` | 新增 |
| `frontend/src/pages/DigitalTwin/data/twinMapping.ts` | 修改（新增床位绑定解析） |
| `frontend/src/pages/DigitalTwin/index.tsx` | 修改（床位详情三段式面板） |
| `spatial/tools/verify-bed-binding.mjs` | 新增 |
| `spatial/phase6/phase6.1-observation-bed-link.md` | 新增（本报告） |

未修改：数据库 Schema、数据库记录、`EmergencyObservation` 实体、住院 `Bed` 实体、`EmergencyRescue`、68 个房间、`Doctor / Schedule / Appointment`、`space-objects.json`、`business-map.json`、GLB/Blender、设备绑定与设备链路。

- 未 push，未配置远程。
