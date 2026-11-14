# 阶段 5.2：医疗设备对象映射修复与真实业务数据联通

- 项目：`D:\Study\JAVA\medica-project\hospital`
- 分支：`feature/phase5.2-equipment-link`
- 起点提交（阶段 5.1 稳定基线）：`df99b87`（docs(phase5.1): 修正提交计数表述）
- 本阶段提交：`3f1b73c`（feat(phase5.2): 打通设备三维对象与后端业务数据链路），7 files changed, 610 insertions(+), 31 deletions(-)
- 本阶段范围：仅 1F 四台医疗设备（CT / MRI / DR / 检验科流水线），未改动床位数据模型、房间、医生、数据库 Schema、GLB 模型与 Three.js 渲染架构
- 验证环境：后端 Spring Boot 8080（H2 开发库）、前端 Vite 5173、本机 headless Chrome（CDP 9250）

---

## 1. 修改前的设备标识关系（实测）

GLB 节点 extras（`frontend/public/models/clinical-floor-1f/clinical-floor-1f.glb`）与 `spatial/mapping/space-objects.json`、后端 `TwinService.equipment()` 三方在改造前并不共享同一套标识：

| 设备 | GLB objectId | GLB displayName / gltfName | 前端空间对象 ID | 后端业务 ID | 数据来源 |
| -- | -- | -- | -- | -- | -- |
| CT | `obj-equip-ct` | `EQUIP-CT-001` | 无独立 ID（旧代码用 `EXAM_ROOM_BINDINGS.equipment = CT`） | `CT-01` | GLB extras + space-objects.json + TwinService |
| MRI | `obj-equip-mri` | `EQUIP-MRI-001` | 同上（`MRI`） | `MRI-01` | 同上 |
| DR | `obj-equip-dr` | `EQUIP-DR-001` | 同上（`DR`） | `DR-01` | 同上 |
| 检验科流水线 | `obj-equip-lis` | `EQUIP-LIS-001` | 同上（`检验`） | `LAB-01` | 同上 |

补充实测事实：

- GLB 设备**根节点** `displayName` 是短名（`CT`/`MRI`/`DR`/`LIS` 语义值），**组件节点** `displayName` 才是 `EQUIP-CT-001` 这类编号；组件节点 extras 含 `targetObjectId=obj-equip-ct`、`equipmentId=CT`、`pickable=true`、`geometryRole=equipment_component`。
- 根节点 extras 另有 `businessId`（CT/MRI/DR/检验）、`roomId`（f1-r37 / f1-r38 / f1-r36 / f1-r42）、`placementSource=derived-for-visualization`。
- `space-objects.json` 中 4 台设备的 `businessId` 为 `CT / MRI / DR / LIS`；GLB 根节点 LIS 的 `businessId` 为 `检验`，与 JSON 不一致（身份以 `objectId` 为准，见第 8 节校验脚本仅作 info 提示，未改 GLB）。

### 旧代码的确定性缺陷（已复核，与 5.1 报告结论一致）

1. **设备被当成房间**：`index.tsx` 的 `onSelect` 用
   `const id = String(data.bedId ?? data.equipmentId ?? data.objectId ?? ... ?? data.roomId ?? '')`。
   设备命中后 `data.equipmentId` 存在（值为 `CT`），`id` 变为 `CT`；随后 `roomId = data.roomId`（`f1-r37`）命中 `rooms`，于是走 `handleRoomClick` 弹出房间弹窗。
2. **结构化设备面板永不命中**：
   `EXAM_ROOM_BINDINGS.find(e => e.gltfName === objectId || e.gltfName === selectedObject.targetObjectId)`，
   左侧是 `EQUIP-CT-001`，右侧是 `obj-equip-ct`，两个命名域永远不相等，只能落到兜底 `<b>{displayName}</b>`，所以"只能显示名称"。
3. 旧面板用 `name.includes(equipment)` 之类的方式反查后端设备，属于按名称模糊匹配，不是稳定关联。

---

## 2. 修改后的设备映射规则（稳定契约）

唯一真源：`frontend/src/pages/DigitalTwin/data/equipmentBindings.json`

```json
{
  "objectId": "obj-equip-ct",
  "gltfName": "EQUIP-CT-001",
  "spatialBusinessId": "CT",
  "examRoomType": "CT",
  "businessEquipmentId": "CT-01",
  "roomId": "f1-r37",
  "displayName": "CT 扫描仪",
  "equipmentType": "CT"
}
```

解析规则（`twinMapping.ts`）：

1. **类型判定**：`isEquipmentPick(picked)` —— `objectType === 'equipment'` 或存在字符串 `equipmentId`。命中即判定为设备，**一个对象只会被解析成一种类型**，不再落入房间/床位分支。
2. **身份解析**：`resolveEquipmentBinding(picked)` —— 先用 `objectId`（回退 `targetObjectId`）与绑定表 **精确相等** 匹配；仅当 objectId 缺失时才用 `displayName === gltfName` 做精确兜底（不是模糊包含）。
3. **业务关联**：`businessEquipmentId` 与 `/api/twin/equipment` 返回的 `id` 精确相等才关联；没有该字段则标记"业务数据未关联"。

明确禁止并已从代码中移除的做法：数组下标、`id % n`、`includes()` 模糊匹配、按中文显示名猜测后端、改 GLB objectId、改 gltfName、改后端业务 ID、改数据库主键。

前端未新建平行机制：契约文件与 `space-objects.json` / GLB extras 一一对应，由校验脚本强制双向覆盖（第 8 节）。

---

## 3. 四台设备逐项对应关系（改造后）

| 设备 | GLB objectId | gltfName（设备编号） | 空间映射 ID | 后端业务 ID | 所属房间 | 三维到业务的关联方式 |
| -- | -- | -- | -- | -- | -- | -- |
| CT 扫描仪 | `obj-equip-ct` | `EQUIP-CT-001` | `CT` | `CT-01` | CT 检查室（f1-r37） | objectId 精确匹配绑定表 → businessEquipmentId |
| MRI 磁共振 | `obj-equip-mri` | `EQUIP-MRI-001` | `MRI` | `MRI-01` | MRI 检查室（f1-r38） | 同上 |
| DR 拍片机 | `obj-equip-dr` | `EQUIP-DR-001` | `DR` | `DR-01` | DR 检查室（f1-r36） | 同上 |
| 检验科流水线 | `obj-equip-lis` | `EQUIP-LIS-001` | `LIS` | `LAB-01` | 检验科采血室（f1-r42） | 同上 |

四台设备均为"一设备对一后端记录"，不存在一拖多；后端另有 4 条设备记录没有对应 1F 三维对象：`ECG-01 十二导联心电图机`、`OR-01/02/03 手术间`（见 8、10 节）。

---

## 4. 后端实际接口与数据来源（未改动）

- Controller：`backend/src/main/java/com/hospital/controller/TwinController.java`
  - `@RequestMapping("/api/twin")` + `@GetMapping("/equipment")` → `ApiResponse<List<Map<String,Object>>> equipment()`
- Service：`TwinService.equipment()`（第 263 行起）
  - 设备 ID/名称/类型/位置来自**固定定义表** `defs = {{"CT-01",...},{"MRI-01",...},{"DR-01",...},{"ECG-01",...},{"LAB-01",...}}`
  - 状态由当日 `ExamRequest` 聚合派生：
    - `IN_PROGRESS` 或 `COLLECTED` → `RUNNING`（运行中）
    - 仅 `ORDERED`/`RECEIVED` → `BUSY`（待检）
    - 否则 `IDLE`（空闲）
    - `queueCount = queued + inProgress`，`todayCount = 当日相关申请数`
  - 手术间状态来自 `OperatingRoom` 实体
- 返回字段：`id, name, type, location, status, statusLabel, queueCount, todayCount`
- 鉴权：前端 `api/client.ts` 统一注入 `X-Auth-Token`，本阶段未绕过认证、未新增接口、未新增表、未改 ExamRequest / OperatingRoom 语义。

---

## 5. 前端数据处理流程

```
GLB 节点 (objectId/objectType/equipmentId)
  → GlbScene 拾取并向上合并 userData（原逻辑未改）
  → onSelect(data)
  → isEquipmentPick(data) 为真 → 只走设备分支（不再触发房间/床位）
  → resolveEquipmentBinding(data) → 命中 equipmentBindings.json
  → A 区：空间与设备基础信息（静态映射）
  → B 区：campusData.equipment.find(x => x.id === businessEquipmentId) → 业务运行状态
  → 未命中：显示"业务数据未关联"，不显示任何状态
  → campusData.error 存在：面板显示"接口异常 + 原因"
```

- 数据获取复用既有 `useCampusData`（内部 10s 轮询 `/api/twin/equipment`），未新增第二个轮询源，未引入 WebSocket/MQ。
- 本阶段仅给 `useCampusData` 补了 `error` 状态（原来异常被静默吞掉，面板无法提示失败）。
- 页面卸载时轮询随组件卸载清理（沿用原有实现）。

---

## 6. 详情面板字段与数据来源

**A. 空间与设备基础信息**

| 字段 | 数据来源 |
| -- | -- |
| 设备名称 | `equipmentBindings.json.displayName` |
| 设备类型 | `equipmentType` |
| 设备编号 | `gltfName`（= GLB 组件节点 displayName，已校验一致） |
| 所属房间 | `roomId` → `floor1Rooms` 名称 |
| 三维对象 ID | `objectId`（GLB 根/组件节点 objectId） |
| 空间映射 ID | `spatialBusinessId` |

**B. 业务运行状态**（`/api/twin/equipment`，10s 轮询）

| 字段 | 数据来源 |
| -- | -- |
| 业务设备 ID | `businessEquipmentId` ↔ API `id` |
| 业务设备名称 | API `name` |
| 当前业务状态 | API `statusLabel` + `status`（颜色取 `EQUIPMENT_STATUS_COLORS`） |
| 今日检查量 | API `todayCount` |
| 待检队列 | API `queueCount` |
| 业务位置 | API `location` |
| 数据来源 | 固定文案 `TwinService.equipment()（ExamRequest 聚合派生）` |

未编译/未展示后端不存在的字段；面板底部保留既有说明"位置来源：推导摆位，仅用于可视化"。

未关联设备的表现：仍可打开面板，A 区照常展示，B 区"当前业务状态"显示 **业务数据未关联**，不显示"正常/空闲"等伪造状态。

---

## 7. 修改文件清单与原因

| 文件 | 类型 | 原因 |
| -- | -- | -- |
| `frontend/src/pages/DigitalTwin/data/equipmentBindings.json` | 新增 | 设备跨系统身份绑定的唯一真源（objectId ↔ gltfName ↔ businessEquipmentId ↔ roomId） |
| `frontend/src/pages/DigitalTwin/data/twinMapping.ts` | 修改 | 移除旧 `EXAM_ROOM_BINDINGS`（gltfName 冒充 objectId 的错误匹配）；新增 `EquipmentBinding`、`isEquipmentPick`、`resolveEquipmentBinding`；`examRoomIdOf` 改为查新绑定表 |
| `frontend/src/pages/DigitalTwin/index.tsx` | 修改 | 设备优先分支（不再被 `equipmentId`/`roomId` 带入房间分支）；详情面板拆为 A/B 两区；未关联/加载中/接口异常三种显式状态 |
| `frontend/src/pages/DigitalTwin/data/twinTheme.ts` | 修改 | 新增 `EQUIPMENT_STATUS_COLORS`（IDLE/RUNNING/BUSY/MAINTENANCE/FAULT） |
| `frontend/src/pages/DigitalTwin/hooks/useCampusData.ts` | 修改 | 新增 `error`，接口异常不再静默 |
| `spatial/tools/verify-equipment-binding.mjs` | 新增 | 轻量校验脚本（零依赖），校验绑定唯一性/双向覆盖/GLB 节点一致性/后端 API 匹配 |

未改动：GLB、`space-objects.json`、`business-map.json`、后端 Java 代码、数据库 Schema、床位/房间/医生模型。

---

## 8. 自动验证命令与真实结果

```bash
node spatial/tools/verify-equipment-binding.mjs
node spatial/tools/verify-equipment-binding.mjs --api=http://localhost:8080
```

真实输出（联机模式，节选）：

```
=== 设备身份绑定校验 ===
  obj-equip-ct   EQUIP-CT-001     CT-01    room=f1-r37  CT 扫描仪
  obj-equip-mri  EQUIP-MRI-001    MRI-01   room=f1-r38  MRI 磁共振
  obj-equip-dr   EQUIP-DR-001     DR-01    room=f1-r36  DR 拍片机
  obj-equip-lis  EQUIP-LIS-001    LAB-01   room=f1-r42  检验科流水线
  · obj-equip-lis：GLB 根节点 businessId=检验，space-objects.json businessId=LIS（身份以 objectId 为准）
  · GLB 设备：根节点 4 个，可拾取组件 22 个
  · obj-equip-ct → CT-01 | CT 扫描仪 | status=IDLE(空闲) | today=1 | queue=0
  · obj-equip-mri → MRI-01 | MRI 磁共振 | status=IDLE(空闲) | today=0 | queue=0
  · obj-equip-dr → DR-01 | DR 数字X线机 | status=IDLE(空闲) | today=1 | queue=0
  · obj-equip-lis → LAB-01 | 全自动生化分析仪 | status=RUNNING(运行中) | today=12 | queue=9
  · 后端存在 4 条未对应 1F 三维对象的设备记录：ECG-01(十二导联心电图机)、OR-01(1号手术间)、OR-02(2号手术间)、OR-03(3号手术间)

PASS：设备绑定、空间映射与 GLB 节点一致
```

覆盖的断言：

1. 4 台设备 objectId 不重复 ✔
2. 空间映射 ID 不重复 ✔
3. gltfName 不重复 ✔
4. 已填写的 businessEquipmentId 不重复 ✔
5. 每个 objectId 在 GLB 中存在根节点，且组件节点 `targetObjectId`、`displayName`、`roomId`、`pickable` 一致 ✔
6. businessEquipmentId 能在 `/api/twin/equipment` 实际返回中匹配 ✔（联机模式）
7. 未填写 businessEquipmentId 的设备标记未关联（当前 4 台均已填写，脚本对该分支保留逻辑）✔
8. 该脚本只能证明映射规则与 GLB 一致，**不代表浏览器交互通过**；浏览器结论见第 9 节

---

## 9. 浏览器真实验收（headless Chrome + CDP，1302×588 画布）

### 9.1 四台设备逐台结果

| 设备 | 点击坐标 | 尝试次数 | 面板分支 | objectId | gltfName | 空间映射 | 房间 | 业务 ID | 状态与 API 一致 | 今日量一致 |
| -- | -- | -- | -- | -- | -- | -- | -- | -- | -- | -- |
| CT 扫描仪 | (936,419) | 1 | 设备 | ✔ | ✔ | ✔ | ✔ | CT-01 | ✔ 空闲/IDLE | ✔ 1 |
| MRI 磁共振 | (964,428) | 1 | 设备 | ✔ | ✔ | ✔ | ✔ | MRI-01 | ✔ 空闲/IDLE | ✔ 0 |
| DR 拍片机 | (908,412) | 1 | 设备 | ✔ | ✔ | ✔ | ✔ | DR-01 | ✔ 空闲/IDLE | ✔ 1 |
| 检验科流水线 | (839,353)（旋转后） | 24 | 设备 | ✔ | ✔ | ✔ | ✔ | LAB-01 | ✔ 运行中/RUNNING | ✔ 12（队列 9） |

三类设备弹窗均未出现（`roomModalOpened=false`），即设备不再被误判为房间。

面板实测文本（CT）：

```
CT 扫描仪 | 设备类型 CT | 设备编号 EQUIP-CT-001 | 所属房间 CT 检查室 |
三维对象 ID obj-equip-ct | 空间映射 ID CT |
业务设备 ID CT-01 | 业务设备名称 CT 扫描仪 | 当前业务状态 空闲 IDLE |
今日检查量 1 | 待检队列 0 | 业务位置 医技楼 1F 影像科 |
数据来源 TwinService.equipment()（ExamRequest 聚合派生）
```

### 9.2 LIS 的视角限制（如实说明）

离线几何分析（`node` 直接解析 GLB + 光线投射，300 个顶点采样）显示：**默认相机方位下 LIS 的可见采样为 0**，被 `W_ROOM-F1-R07_S`（南墙）与顶板完全遮挡；旋转到近俯视（极角约 0.1 rad）后可见像素 44 个。浏览器中据此把相机拖到近俯视后点击命中，说明设备本身可拾取，只是默认视角被墙体/顶板遮住。

- 这是模型/摆位造成的可见性问题，本阶段按边界要求**未改 GLB、未改摆位**。
- DR 在默认视角仅有 7 个可点击像素（部分被 `W_ROOM-F1-R36_E` 遮挡），因此需要精确坐标点击；真实用户在小屏或高 DPI 下可能不容易点到，已列入第 10 节风险。

### 9.3 回归

| 项目 | 结果 |
| -- | -- |
| 床位点击（764,476） | 面板显示"床位 b25-01 / 抢救室 1 / 占用 / 静态演示床位数据（非住院 Bed 实体）"，未进入设备分支 ✔ |
| 房间点击（842,415） | 弹出"横向走廊 A / 走廊"房间弹窗，未进入设备分支 ✔ |
| 空白区域点击 | 面板清空、无弹窗 ✔ |
| 园区 ↔ 1F 往返 3 次 | 每次 canvas 数量均为 1，1F 就绪 ✔ |
| Console | 0 条 error / 0 exception ✔ |
| `/api/twin/equipment`、`/api/twin/overview` | 全部 200（本阶段共 21 次采样），无 401/403/404/500 ✔ |

---

## 10. 未完成事项与风险

1. **未映射的后端设备**：`ECG-01`、`OR-01/02/03` 在后端有业务记录，但 1F 场景没有对应三维对象。按边界要求未为它们新建模型/映射，详情面板不会凭空出现这些设备。
2. **DR 可点击区域极小**（默认视角 7 个像素）：不改变模型的前提下未解决，属于可见性/摆位问题（`placementSource=derived-for-visualization`）。
3. **LIS 默认视角不可见**：必须旋转相机才能点选。若后续需要"默认视角可点"，需要调整模型摆位或墙体/顶板几何，超出本阶段边界。
4. **LIS 的 businessId 语义不一致**：GLB 根节点 `检验` vs `space-objects.json` `LIS`。当前身份以 `objectId` 为准，不影响功能；若要彻底统一需要改 GLB 或改 JSON，本阶段按"不改 GLB"约束保留差异，并在校验脚本中提示。
5. **医生诊室、床位、房间业务化**：本阶段刻意未做（用户已明确下一阶段再议）。
6. **自动化脚本位置**：浏览器验收脚本与离线几何脚本放在临时目录 `D:\cache\temp\`，未纳入仓库（避免污染工程）；仓库内只保留零依赖的 `spatial/tools/verify-equipment-binding.mjs`。

---

## 11. 工程验证结果

| 检查 | 命令 | 结果 |
| -- | -- | -- |
| 前端类型检查 | `npm run typecheck`（frontend） | 退出码 0，无输出错误 |
| 前端构建 | `npm run build`（frontend） | 退出码 0，built in 1m 45s；`index-*.js 2,084.87 kB` 触发 chunk > 500 kB 警告（历史遗留，本阶段未做分包） |
| 后端编译 | `mvn -B -q compile`（backend） | 退出码 0，无错误输出 |
| 映射校验 | `node spatial/tools/verify-equipment-binding.mjs --api=http://localhost:8080` | PASS |

## 交付信息

| 项 | 值 |
| -- | -- |
| 分支 | `feature/phase5.2-equipment-link`（本地，未建远程、未 push） |
| 起点 commit | `df99b87` |
| 本阶段 commit | `3f1b73c` |
| 工作区状态 | 提交后 `git status --short` 为空（干净） |
| 前端 typecheck | 退出码 0 |
| 前端 build | 退出码 0 |
| 后端 compile | 退出码 0 |
| 映射校验 | PASS（离线 + 联机） |

## 脱敏说明

报告中不含任何密码、Token、连接串或密钥；演示账号仅用于本地验收，未写入仓库。
