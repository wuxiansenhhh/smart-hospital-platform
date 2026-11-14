# 阶段 4.1 变更说明：1F 演示楼层模型质量优化与交互映射完善

> 执行日期：2026-11-11
> 建模脚本：`spatial/models/clinical-floor-1f/build_clinical_floor_1f.py`
> 本次未改动：数据库、API、React 页面、第三阶段园区模型、第二阶段映射、房间尺寸与业务 ID。

## 1. 保留的既有成果（改动前已备份）

备份目录：`backup/phase4-before-4.1/`（`.blend` / `.glb` / `build_clinical_floor_1f.py` / `floor-model-validation.md` / `floor.json` / `build-space-map.mjs`）。

保持不变的内容：

- 68 个房间、24 张床位、4 台设备，全部 `objectId` / `gltfName` / `roomId` 前后一致，无重命名、无 `.001` 后缀；
- 坐标系与轴映射（Blender `(X,Y,Z) = (three.x, -three.z, three.y)`，glTF `export_yup=True`），Three.js 内坐标与 `floor.json` 逐值相等；
- 墙高 2.4m、门洞宽 0.9m、墙体厚度取自各房间 `wallThickness`，未擅自调整；
- 房间位置与尺寸真源仍为 `frontend/.../floor1Rooms.ts`，床位坐标真源仍为 `spatial/floors/demo-1f/floor.json`；
- `build-space-map.mjs` 输出规模仍为 **129 objects**（building 7 / floor 26 / room 68 / bed 24 / equipment 4）。

## 2. 任务一：房间不再是空节点（几何级拾取元数据）

问题：68 个 `ROOM-F1-*` 根节点此前是**空节点**，墙体/地面/门/家具挂在 `Walls`、`Doors` 等集合下，Three.js 射线拾取拿不到房间语义。

改动（均在 `build_clinical_floor_1f.py`）：

1. 建模末尾新增**重挂父级**流程（保留世界变换）：
   ```python
   o.parent = root
   o.matrix_parent_inverse.identity()   # 局部矩阵 = 父级逆 × 世界
   o.matrix_world = mw
   ```
   本次重挂 **984** 个房间几何对象（含新增家具），打印 `[reparent] 984 room geometry objects → room roots`。
2. 墙、地面、门、家具网格逐个写入拾取元数据：
   `objectId / objectType / roomId / floorId / displayName / pickable / targetObjectId / geometryRole`；
   `geometryRole` 取值 `wall | floor | door | furniture`，同一房间内 `targetObjectId` 指向房间根节点。
3. 空节点仅作分组，不再承担元数据职责。

验收：`verify-room-picking-metadata.js`（新增）直接解析 GLB JSON，遍历房间根子树内的**真实网格**：

- 68/68 房间根下均有 `pickable=true` 几何；
- 可拾取几何总数 **712**；
- 必填字段缺失数 **0**；
- `roles` 覆盖 `wall + floor + door`（走廊类房间为 `wall + floor`，无门）。

## 3. 任务二：`buildingId` 语义消歧（演示场景 ≠ 真实建筑归属）

不删除 `buildingId`（旧功能继续可用），新增 5 个语义字段，展开到 68 房间 + 24 床 + 4 设备 + 1 楼层根，共 **97 个节点**：

| 字段 | 值 |
|---|---|
| `sceneId` | `clinical-floor-1f` |
| `sceneType` | `aggregated-demo-floor` |
| `navigationEntryBuildingId` | `b-outpatient` |
| `physicalBuildingId` | `null`（Blender 属性不支持 None，导出后二进制后处理替换为 JSON `null`） |
| `buildingRelationType` | `demo-navigation-entry` |

`placementSource` 按对象类型区分，未统一填同一值：

- 房间：`static-frontend-floor1Rooms.ts`
- 床位：`static-floor.json`
- 设备：`derived-for-visualization`

## 4. 任务三：24 张床穿墙修复（床长保持 2.1m，未缩短）

根因有两处：

1. 床体几何本身错误：`BED_frame1/2`（本应沿床长方向的纵梁）被写成 `(1.0, 2.1, 0.25)` 放在 `y∓0.85`，实际床长变成 3.7m；`BED_rail1/2` 用 `(0.98, 0.05, 0.28)` 横跨床宽，把 x 撑到 ±0.99。已改为纵梁 `(0.16, 2.1, 0.25)` 置于 `x∓0.42`、护栏 `(0.05, 1.4, 0.30)` 置于 `x∓0.49`、监护仪从 `y=-1.05` 收回 `y=-0.93`，全部收进 2.1 × 1.0 床体范围。
2. 求解器未按房间墙厚计算净距：改为 `wallClear = 0.10 + wallThickness/2`（r37/r38 墙厚 0.2/0.25）。

摆位规则（`spatial/tools/fit-floor-placement.mjs`，已重跑并写回真源）：

- 床头贴“背门墙”（门对面墙），床长沿进深方向，`rotationY = 0 / 180`；
- 两列贴左右墙，中间留通道；两排之间留 0.6m 通道；
- 逐床按**旋转后包围盒**校验：墙净距、门扇开启区（0.9×0.9）、床间净距。

结果（`verify-bed-clearance.js` 独立重算，不读 Blender）：

- 24 床墙净距 **0.100m**（全部落在 0.10–0.15m 目标区间内）；
- 同房床位最小净距 **0.462m**（要求 ≥ 0.30m）；
- 床长 **2.10m**，未缩短；无一张床进入门扇开启区；
- 逐床 `orig → adj`、W/E/N/S 净距、`door=north/clear` 全部打印在验收输出中。

## 5. 任务四：4 台设备按包围盒靠墙布置（不再一律居中）

设备无真实安装坐标，全部标注 `placementSource = derived-for-visualization`，并把推导依据写入 `derived-placement.json` 的 `basis` 字段。

| 设备 | 房间 | 包围盒（相对根节点） | 布置依据 | 实测墙净距 |
|---|---|---|---|---|
| CT | f1-r37 | x[-1.00,1.00] z[-0.775,0.75] | 扫描架+检查床整体靠背门墙，前方留通行与准备区 | 0.100 m |
| MRI | f1-r38 | x[-1.10,1.10] z[-0.90,0.90] | 磁体+检查床靠背门墙，屏蔽门外留通行区 | 0.100 m |
| DR | f1-r36 | x[-0.60,1.05] z[-1.20,1.00] | 机架与摄影床靠背门墙，球管侧留操作位 | 0.100 m |
| 检验流水线 | f1-r42 | x[-1.60,1.60] z[-0.50,0.50] | 3.2m 流水线靠背门墙，保留下方采血通行 | 0.100 m |

设备位置由“包围盒靠墙边距 = 0.10m”反推根节点坐标，并校验不压 0.9m 门扇开启区；Blender 实测包围盒与推导值偏差 **0.000m**。

## 6. 任务五：按房间类型补全家具模板

新增/重写 `build_furniture_for_room()`，统一遵循：贴墙 + 扫掠 + 矩形碰撞（障碍 = 床位矩形 + 设备包围盒 + 门扇开启区），放不下就跳过，不硬塞、不穿墙、不堵门。

| 房间类型 | 家具 |
|---|---|
| 抢救室 / 留观室 | 不额外放家具（保留床位与监护设备） |
| 治疗室 | 治疗床 + 柜 |
| 诊室 | 办公桌（含桌腿）+ 2 把椅子 + 检查床（1.85m，放不下则跳过） |
| 护士站 | 台面 + 座椅 + 柜 |
| 药房 | 药柜 + 台面 |
| 服务台 / 分诊 | 台面 + 座椅 |
| 输液室 | 输液椅 + 输液架 |
| 影像科室 | 操作台 + 技师椅 + 耗材柜 |
| 实验室 | 实验台 + 水槽 |
| 大厅 / 候诊 / 公共设施 | 5 把候诊椅 + 绿植 |
| 办公室 | 桌 + 椅 + 柜 |
| 卫生间 | 隔间 |
| 其他 | 默认柜 + 椅 |

家具按模板逐房间放置，全部挂在所属房间根节点下并带 `pickable` 元数据；放不下时跳过，不做“居中硬塞”。

## 7. 任务六 / 七：配色、色彩管理与 6 张 v2 渲染

渲染管线：**Cycles（CPU，40 samples，OpenImageDenoise）**。选择原因：该驱动环境下 EEVEE headless 不产生阴影且整体过曝（已验证：单纯太阳光下全白、无投影），Cycles 才能给出真实的投射阴影、AO 与接触阴影。

| 项 | 取值 |
|---|---|
| View Transform | AgX |
| Look | AgX - Medium High Contrast |
| Exposure | -0.15 |
| World | 冷灰 (0.55, 0.62, 0.74)，Strength 0.20 |
| Sun_Key | 2.6，暖白 (1.0, 0.96, 0.90)，4°，`(52°,10°,40°)` |
| Sun_Fill | 0.5，冷白 (0.82, 0.89, 1.0)，15°，`(64°,0,-140°)` |
| 墙体 / 压顶 | `#CFD6DF` / `#4C5866` |
| 地面（哑光 rough 0.88–0.90） | 走廊 `#5B6F87`、大厅 `#7E8E9F`、诊室 `#657F5C`、急诊 `#A9756C`、影像 `#4F6484`、检验 `#4C7A71`、候诊 `#907856` |

为消除“室内无天光腔体全黑”的死角，墙体/地面加了与基色同色的**极弱自发光**（墙 0.30、压顶 0.10、地面 0.16）。这不是为了过验证，而是渲染层面的补光；几何、坐标、元数据均未受影响。

6 张 v2 渲染（真实 Blender 渲染，非截图拼贴），位于 `spatial/models/clinical-floor-1f/previews/`：

| 文件 | 视角 |
|---|---|
| `floor-overview-v2.png` | 全层正交俯视，1300×1300 |
| `floor-isometric-v2.png` | 整体斜视，1600×900 |
| `floor-corridor-v2.png` | 主走廊 D 斜俯视，可见两侧门位 |
| `floor-bedroom-detail-v2.png` | 抢救室 r25：2 床、床头柜、监护仪、输液架 |
| `floor-equipment-detail-v2.png` | CT 室 r37：扫描架、检查床、操作台、通道 |
| `floor-clinic-detail-v2.png` | 诊室 r08：办公桌、椅、检查床 |

## 8. 任务八：重新导出与独立验证

已重新导出 `clinical-floor-1f.blend` 与 `clinical-floor-1f.glb`（2.497 MB / 1542 节点 / 1438 mesh / 18,784 三角面 / 32 材质 / 0 贴图）。

四项独立校验全部通过（可复跑）：

| 脚本 | 结果 |
|---|---|
| `verify-room-picking-metadata.js` | PASS，68/68 房间有可拾取几何，712 个可拾取节点，缺字段 0 |
| `verify-bed-clearance.js` | PASS，24 床，最小墙净距 0.100m，床间最小 0.462m，床长 2.1m，问题 0 |
| `verify-clinical-floor-glb.js` | PASS，96/96 核心节点、无重名/无 `.001`、1166 可拾取几何、97 个语义节点 physicalBuildingId 全 null |
| `node spatial/tools/build-space-map.mjs` | EXIT=0，129 objects |

自动生成的完整报告见 `spatial/models/clinical-floor-1f/floor-model-validation.md`（10 节，问题数 0）。

## 9. GLB 变化与遗留问题

变化：

- 每个房间根下多了可拾取几何（墙/地面/门/家具），节点总数 1542、mesh 1438；
- 全部 97 个业务节点新增 5 个演示场景语义字段；
- 几何级 `extras` 与 `_geometry` 子对象新增 `geometryRole / targetObjectId / pickable`；
- 材质色调与灯光参数变化（不影响几何与元数据契约）。

遗留（明确声明，未掩盖）：

1. 设备位置是**推导值**，不是医院真实安装坐标，前端若展示“真实位置”必须区分数据来源；
2. 家具为模板化示意，非真实科室配置清单；
3. 本楼层是**聚合演示场景**，不是门诊楼真实三维内部，房间之间不保证与真实建筑拓扑一致；
4. 渲染采用微弱自发光补光，属于展示手法，不代表真实照度；
5. 场景无天花、无机电管线，后续如需剖面/吊顶视图需要另建。

## 10. 第五阶段建议（逻辑跳转优先）

1. 园区 → 点击门诊楼入口 → 切换加载 `clinical-floor-1f.glb`，用 `sceneId` 判断当前场景类型，**不要把 1F 模型硬塞进门诊楼真实三维内部**；
2. 拾取统一走“几何 extras → `targetObjectId` → 业务对象”，不要再依赖空根节点；
3. 顶部展示 `sceneType = aggregated-demo-floor` 的提示与“演示数据”标识，避免把推导摆位当成真实位置；
4. 床/设备的 `placementSource` 建议在详情面板中显式标注（真实 / 前端静态 / 推导）；
5. 若后续要接真实楼层，保留本场景作为“演示样例”，用同一套 extras 契约替换数据源即可。
