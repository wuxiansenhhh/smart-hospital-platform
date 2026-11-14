# 1F 综合医疗演示楼层 · 建模规划（阶段四）

> 真源：`spatial/floors/demo-1f/floor.json`（房间 68 + 床位 24 + 走廊 5）+ `spatial/mapping/space-objects.json`（命名/extras 真源，由 `build-space-map.mjs` 生成）+ `frontend/src/pages/DigitalTwin/builders.ts`（getDoorSide/走廊矩形/墙高/墙厚/房间 floor 颜色/床位外观/设备外观）+ `frontend/src/pages/DigitalTwin/data/twinMapping.ts`（EXAM_ROOM_BINDINGS）+ `frontend/src/pages/DigitalTwin/data/floor1Beds.ts`（床位 ID/房间绑定/状态）。

## 1. 数据完备性

| 类型 | 数量 | 坐标源 | 位置已就位 |
|---|---:|---|---|
| 房间 | 68 | floor.json：66 普通 + 5 corridor（r55-59 type=corridor）+ 3 候诊厅（r63-65）+ 3 连廊（r66,r68） | ✅ 全部 (x, z, w, d) |
| 床位 | 24 | floor.json：房间局部坐标 position 字段 | ✅ 全部精确；但 space-objects.json 里 null（本阶段写回） |
| 设备 | 4 | floor.json 无 position → 房间中心推导 | ❌ 推导，placementSource=derived-for-visualization |

房间包围盒：x ∈ [-26, 36]、z ∈ [-18, 27]（米，floor.json 原始值，中心点坐标制）。

## 2. 坐标系与转换

沿用第三阶段：Blender (x_blender, y_blender, z_blender) = (three.x, -three.z, three.y)，glTF 导出 +Y up。楼层原点 **不做任何平移**，Blender 原点 (0,0,0) = floor.json 原点。

## 3. 房间建模参数（复用 builders.ts 硬编码，逐值对齐）

| 参数 | 值 | 来源 |
|---|---|---|
| 可视墙高 | 2.4 m | `builders.ts` `const h = 2.4` |
| 墙厚 | 0.12 m | `builders.ts` `const wt = 0.12` |
| 门宽 | 0.9 m | 设计假设（builders.ts 无硬编码，规划标记为默认值） |
| 门高 | 2.0 m | 设计默认值 |
| 门位置 | 墙中心 | builders.ts buildWallX/Z 墙中心开豁口 |
| 门朝向 | 见第 4 节 getDoorSide | **必须完全复制 builders.ts 算法** |
| 天花板 | 1 片（可选，渲染时可能隐藏） | |
| 地面 | 1 整片（按房间类型不同颜色） | ROOM_FLOOR_COLORS |

## 4. 门朝向 — 完全对齐 getDoorSide

builders.ts 走廊矩形（5 条，**硬编码**，与 floor.json r55-59 对应但 hw/hd 不同）：

| # | cx | cz | hw | hd |
|---|---:|---:|---:|---:|
| A | -12 | -10 | 22 | 1.5 |
| B | -12 | 4 | 22 | 1.5 |
| C | -12 | 16 | 15 | 1.5 |
| D | 28 | 4 | 2 | 18 |
| E | -22 | 18 | 9 | 1.5 |

算法（builders.ts 逐行复制，无任何修改）：
1. 每房间取四面墙的中点：north=(x, z - d/2)、south=(x, z + d/2)、east=(x + w/2, z)、west=(x - w/2, z)
2. 对每条走廊矩形计算 distPointRect = max(|px - cx| - hw, 0)² + max(|pz - cz| - hd, 0)² 开方
3. 取 5 条走廊最小距离，选出最佳 side

**corridor 房间（r55-59 type=corridor）跳过门**（它本身就是走廊，不需要门）。

## 5. 床位位置

floor.json 已写精确房间局部坐标，直接用：

```
BLENDER 床位根 = (room.x + bed.position.x, -(room.z + bed.position.z), 0.12 + 0.0)
```

（床模型高 0.6m，floor1Beds.ts bed.position.y=0.12 对应床架底部高度）。

抢救室 8 床（4 间 5×5m）：2 床/间，spacingX=1.6、spacingZ=3.4
留观室 16 床（4 间 4×6m）：4 床/间，2×2 网格，spacingX=1.6、spacingZ=1.6
→ 与 TwinScene runtime 结果（1.8/2.5 spacing）略有差异，但 floor.json 为真源、实际前端渲染可能直接用 floor1Beds + runtime 算法；Blender 用 floor.json position 即可，后续 Three.js 集成时按实际前端验证对齐。

床位根节点 gltfName 严格按 space-objects.json：`BED-B25-01`、`BED-B25-02` … `BED-B32-04`，根节点含 extras（objectId/objectType/roomId/businessId=null/floorId/displayName）；床网格合并为根节点的子对象（**床位保持独立根节点**，不能合并）。

## 6. 设备位置（推导）

| 业务类型 | gltfName | roomId | 房间 (x,z,w,d) | 设备中心 (room.x, room.z, 0.35) | placementSource |
|---|---|---|---|---|---|
| CT | EQUIP-CT-001 | f1-r37 | (-16,-18,6,6) | (-16,-18,0.35) | derived-for-visualization |
| MRI | EQUIP-MRI-001 | f1-r38 | (-8,-18,6,6) | (-8,-18,0.35) | derived-for-visualization |
| DR | EQUIP-DR-001 | f1-r36 | (-24,-18,6,6) | (-24,-18,0.35) | derived-for-visualization |
| 检验 | EQUIP-LIS-001 | f1-r42 | (-26,-6,4,4) | (-26,-6,0.35) | derived-for-visualization |

## 7. 墙体生成

策略：先为每个房间四面墙各建一段（corridor 类型也建——它作为空间占位器，墙体与走廊相邻的房间自动把那面墙放在外面，走廊本身成为通行区域）；相邻墙壁会有轻微重叠（272 段墙），但可接受。**不做布尔差**、**不做共墙检测**——脚本化建模 + 性能优先。门侧墙由两段（wall_left + wall_right）组成，中间留 0.9m × 0.0m 豁口（门洞）。

**重要**：走廊 room 自身也是 space-objects.json 里的 room（type=corridor），会建自己的墙。走廊墙会和相邻房间墙重叠，但视觉上"共墙不消失"是合理的简化（俯视效果一样）。

## 8. 场景层级

```
ClinicalFloor1F (Empty, objectType="floor", floorId="b-outpatient-f1")
├─ Floor            (Mesh: 1 整片地板，房间地板按 ROOM_FLOOR_COLORS 拼)
├─ Walls            (Mesh: 所有墙段合并，Material 统一)
├─ Doors            (Collection: 68 门，非 merge，保持可独立选中)
├─ Furniture        (Collection: 诊室桌椅/护士站/输液椅/设备台——按房间类型差异化)
├─ Rooms            (Collection Empty: 每个 room 一个 empty 根，BLENDER 中不是 glTF 必需，但建模逻辑分分组清晰)
├─ Beds             (68 Empty 根，每个 1 个 → 对应 space-objects.json gltfName BED-*)
├─ Equipment        (4 Empty 根，对应 EQUIP-CT/MRI/DR/LIS-001)
├─ Ceiling          (不建——剖切展示)
└─ Labels           (不进 GLB，Blender 预览可选)
```

**核心命名**（严格按 space-objects.json，脚本断言唯一性）：
- 房间根：`ROOM-F1-R01`…`ROOM-F1-R68`
- 床位根：`BED-B25-01`…`BED-B32-04`
- 设备根：`EQUIP-CT-001`、`EQUIP-MRI-001`、`EQUIP-DR-001`、`EQUIP-LIS-001`
- 走廊房间同是 ROOM-F1-R55…R59（type=corridor，独立对象）

**extras**（全部写到根 Empty + 子网格，GLTFLoader → userData）：
- 房间：objectId, objectType, displayName, roomId, floorId, doorSide, placementSource
- 床位：objectId, objectType, businessId, displayName, roomId, floorId, buildingId（有值时）
- 设备：objectId, objectType, businessId, displayName, roomId, floorId, placementSource

## 9. 模型预算

| 指标 | 预算 | 目标 |
|---|---|---|
| GLB 文件 | ≤ 15 MB | < 5 MB（无贴图） |
| 三角面 | ≤ 150,000 | < 60,000 |
| 核心业务节点 | 96（68+24+4） | ✅ 全部保留独立根 |
| 总节点 | < 250 | 房间+墙段+家具+床位+设备+根分组 |

## 10. 写回 space-objects.json 精确位置

床位：floor.json 已有 → 直接填入 space-objects.json 对应 object 的 position 字段
设备：房间中心推导 → 填入 + meta.placementSource="derived-for-visualization"
**写回前先跑 build-space-map.mjs 验证 EXIT=0，确保不破坏生成脚本的下一轮**。

## 11. 渲染预览

| 文件名 | 类型 |
|---|---|
| floor-overview.png | 1F 完整俯视图 |
| floor-isometric.png | 斜视剖切（斜向，墙高 2.4 能看清内部） |
| floor-corridor.png | 主走廊 + 诊室入口细节 |
| floor-bedroom-detail.png | 抢救室或留观室床位细节 |

## 12. 交付

- `clinical-floor-1f.blend`（Blender 可重开）
- `clinical-floor-1f.glb`
- `build_clinical_floor_1f.py`（全自动：建模→渲染→导出→回导验证）
- `floor-model-plan.md`（本文档）
- `floor-model-validation.md`（自动生成）
- `verify-clinical-floor-glb.js`（文件级独立校验脚本）
- `previews/` 4 张真实渲染
- space-objects.json 床位/设备 position 字段（写回）
