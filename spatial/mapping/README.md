# 数字孪生空间数据与业务映射规范（阶段二交付）

> 真源：`spatial/mapping/space-objects.json` + `business-map.json`（由 `spatial/tools/build-space-map.mjs` 生成并校验）。
> 任何坐标/房间/床位改动：先改 `frontend/src/pages/digitaltwin/data/*.ts` 或 `spatial/floors/**/floor.json`，再重跑 `node spatial/tools/build-space-map.mjs`，校验必须 EXIT=0。

## 1. 对象总量（脚本实测，校验通过）

| 类型 | 数量 | 说明 |
|---|---|---|
| building | 7 | 门诊5F/住院7F/急诊2F/医技3F/行政4F/后勤3F/药库2F |
| floor | 26 | 各楼楼层之和；仅 b-outpatient-f1 有房间数据 |
| room | 68 | f1-r01~f1-r68（r63~r68 为候诊/连廊） |
| bed | 24 | b25-01~b32-04（抢救 8 + 留观 16） |
| equipment | 4 | CT(f1-r37)/MRI(f1-r38)/DR(f1-r36)/LIS(f1-r42) |

楼层平面包围盒：x ∈ [-26, 36]，z ∈ [-18, 27]（米，中心点坐标制）。

## 2. 模型对象命名规范（GLB/Three.js 强制）

| 对象 | 规则 | 示例 | 业务 ID |
|---|---|---|---|
| 建筑 | `BLDG-<TYPE>` | `BLDG-OUTPATIENT` | b-outpatient |
| 楼层 | `FLOOR-<TYPE>-F<n>` | `FLOOR-OUTPATIENT-F1` | b-outpatient-f1 |
| 房间 | `ROOM-F1-R<nn>` | `ROOM-F1-R37` | f1-r37 |
| 床位 | `BED-B<nn>-<nn>` | `BED-B25-01` | b25-01 |
| 设备 | `EQUIP-<TYPE>-001` | `EQUIP-CT-001` | ExamRequest 聚合 |

换算函数（前后端统一）：大写 + 下划线转连字符。`f1-r37 → ROOM-F1-R37`，`b25-01 → BED-B25-01`。
前缀差异警告：floor.json 使用 `Room_`/`Bed_` 前缀，前端 TS 不带前缀，映射时必须 strip。

## 3. Blender 建模规范

- **单位**：米；**坐标系**：Y 向上，房间/建筑坐标为**中心点**（x, z），y 为标高。
- **原点**：楼层平面原点在演示楼层包围盒中心（x≈5, z≈4.5）；园区原点在园区中心。
- **层高**：房间 h=3.0m（可视化墙高 2.4m 剖切）；园区各楼 floorHeight 见 buildings 数据。
- **房间**：按 position + w/d 建模，墙厚 0.12m，门朝最近走廊（现有 getDoorSide 逻辑，阶段四固化到 GLB）。
- **床位**：2.1×0.95m，房间内网格排布（spacingX=1.8, spacingZ=2.5，现状 TwinScene 逻辑），GLB 阶段写入精确 position。
- **设备**：CT 放 f1-r37 中心、MRI 放 f1-r38、DR 放 f1-r36。
- **面数预算**：单房间 < 2k tris，整层 < 150k tris；园区 < 80k tris；GLB ≤ 15MB。
- **导出**：glTF Separate 或 GLB，+Y up，应用全部变换（Apply Transforms）。

## 4. 业务映射方案（不碰 DB / API）

| 空间对象 | 业务来源 | 动态数据源 | 绑定方式 |
|---|---|---|---|
| 建筑×7 | buildings.ts（无 DB 实体） | — | buildingId |
| 房间×68 | floor1Rooms.ts（无 DB 实体） | /twin/overview: examRooms / doctors / alerts | roomId（检查室 4 间经 EXAM_ROOM_BINDING） |
| 急诊床×24 | floor1Beds.ts（**无 DB 实体**，DB Bed 表为住院床位） | 暂无（静态） | bedId；阶段六评估接 EmergencyRescue |
| 设备×4 | 无设备表 | /twin/equipment（ExamRequest+OperatingRoom 聚合） | TwinEquipment.id ↔ EQUIP-* |

已知不一致（如实记录，阶段六处理）：
1. 急诊 24 床状态纯静态，与数据库无联动；DB 住院床位不在本楼层。
2. 1F 为聚合演示楼层（门诊+急诊+医技同层），与 7 栋楼的楼层归属未一一对应，现挂 b-outpatient-f1。
3. 医生→诊室为顺序映射（前 12 个 clinic 房间），无真实排班房间字段，脆弱。

## 5. 前端映射层

- `data/twinMapping.ts`：ID 换算、`EXAM_ROOM_BINDING`（取代 TwinScene 硬编码 EXAM_ROOM_MAP）、objectId/gltfName 查询。
- `data/twinTheme.ts`：状态色**单一真源**（bed/examRoom/doctor），`bedStatusColor` 与 TwinScene 两个 COLOR map 已改为引用它。
- 校验：`node spatial/tools/build-space-map.mjs` 比对 TS 数据、floor.json、映射完整性，CI 可用 exit code 门禁。
