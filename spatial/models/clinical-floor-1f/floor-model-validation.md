# 1F 综合医疗演示楼层 GLB 验证报告（阶段 4.1）

> 由 `build_clinical_floor_1f.py` 自动生成。验证方式：导出 GLB 后在 **全新空场景重新导入**，并对 GLB JSON 原始块做结构校验（不依赖 Blender 自定义属性的契约）。

## 1. 文件
- GLB：`spatial\models\clinical-floor-1f\clinical-floor-1f.glb`，大小 **2.497 MB**（预算 ≤ 15 MB）

## 2. 规模统计（重新导入实测）
| 指标 | 数值 | 预算 |
|---|---|---|
| 节点总数 | 1542 | — |
| Mesh 对象 | 1438 | — |
| 唯一网格 | 1438 | — |
| 三角面 | 18,784 | < 200,000 |
| 材质 | 32 | — |
| 贴图 | 0 | 0 |
| 带业务元数据的可拾取 Mesh 节点 | 1166 | — |

## 3. 核心业务根节点（空节点仅作分组，拾取依赖几何元数据）
- 期望房间根：**68** → 68 命中
- 期望床位根：**24** → 24 命中
- 期望设备根：**4** → 4 命中
- 缺失根：**0**（无）
- 节点重名：**0**（无）
- 含 `.001` 自动后缀：**0**（无）

## 4. 房间拾取元数据（墙/地面/门几何级，而非空根节点）
- 具备完整 `wall + floor + door`（走廊为 `wall + floor`）可拾取几何的房间：**68/68**
- 每条几何均带 `objectId / objectType / roomId / floorId / displayName / pickable / targetObjectId / geometryRole`

## 5. 房间位置（几何中心 vs floor.json，阈值 0.15m）
| gltfName | 几何中心 (x, -z) | 期望 (x, -z) | delta |
|---|---|---|---|
| ROOM-F1-R01 | [-15.98, 8.0, 1.18] | [-16, 8] | 0.02, 0.0 |
| ROOM-F1-R02 | [-24.0, 13.97, 1.18] | [-24, 14] | 0.0, 0.03 |
| ROOM-F1-R03 | [-20.0, 13.97, 1.18] | [-20, 14] | 0.0, 0.03 |
| ROOM-F1-R04 | [-16.0, 13.97, 1.18] | [-16, 14] | 0.0, 0.03 |
| ROOM-F1-R05 | [-12.0, 13.97, 1.18] | [-12, 14] | 0.0, 0.03 |
| ROOM-F1-R06 | [-26.0, 8.03, 1.18] | [-26, 8] | 0.0, 0.03 |
| ROOM-F1-R07 | [-26.0, 4.03, 1.18] | [-26, 4] | 0.0, 0.03 |
| ROOM-F1-R08 | [8.0, 15.97, 1.18] | [8, 16] | 0.0, 0.03 |
| … | （60 个房间省略） | | |

## 6. 床位净距（实测包围盒，按墙体内表面计；门扇开启区 0.9×0.9）
- 24 床最小墙净距：**0.100 m** / 最大：**0.102 m**（要求 0.10–0.15m，床长保持 2.1m）
- 同房间床位最小净距：**0.462 m**（要求 ≥ 0.30m，无穿插）
- 逐床结果：
| 床位 | 房间 | 西 | 东 | 北 | 南 | 最小 |
|---|---|---|---|---|---|---|
| BED-B25-01 | f1-r25 | 0.102 | 3.170 | 2.680 | 0.100 | 0.100 |
| BED-B25-02 | f1-r25 | 3.172 | 0.100 | 2.680 | 0.100 | 0.100 |
| BED-B26-01 | f1-r26 | 0.102 | 3.170 | 2.680 | 0.100 | 0.100 |
| BED-B26-02 | f1-r26 | 3.172 | 0.100 | 2.680 | 0.100 | 0.100 |
| BED-B27-01 | f1-r27 | 0.102 | 3.170 | 2.680 | 0.100 | 0.100 |
| BED-B27-02 | f1-r27 | 3.172 | 0.100 | 2.680 | 0.100 | 0.100 |
| BED-B28-01 | f1-r28 | 0.102 | 3.170 | 2.680 | 0.100 | 0.100 |
| BED-B28-02 | f1-r28 | 3.172 | 0.100 | 2.680 | 0.100 | 0.100 |
| BED-B29-01 | f1-r29 | 0.102 | 2.170 | 3.680 | 0.100 | 0.100 |
| BED-B29-02 | f1-r29 | 2.172 | 0.100 | 3.680 | 0.100 | 0.100 |
| BED-B29-03 | f1-r29 | 0.102 | 2.170 | 0.980 | 2.800 | 0.102 |
| BED-B29-04 | f1-r29 | 2.172 | 0.100 | 0.980 | 2.800 | 0.100 |
| BED-B30-01 | f1-r30 | 0.102 | 2.170 | 3.680 | 0.100 | 0.100 |
| BED-B30-02 | f1-r30 | 2.172 | 0.100 | 3.680 | 0.100 | 0.100 |
| BED-B30-03 | f1-r30 | 0.102 | 2.170 | 0.980 | 2.800 | 0.102 |
| BED-B30-04 | f1-r30 | 2.172 | 0.100 | 0.980 | 2.800 | 0.100 |
| BED-B31-01 | f1-r31 | 0.102 | 2.170 | 3.680 | 0.100 | 0.100 |
| BED-B31-02 | f1-r31 | 2.172 | 0.100 | 3.680 | 0.100 | 0.100 |
| BED-B31-03 | f1-r31 | 0.102 | 2.170 | 0.980 | 2.800 | 0.102 |
| BED-B31-04 | f1-r31 | 2.172 | 0.100 | 0.980 | 2.800 | 0.100 |
| BED-B32-01 | f1-r32 | 0.102 | 2.170 | 3.680 | 0.100 | 0.100 |
| BED-B32-02 | f1-r32 | 2.172 | 0.100 | 3.680 | 0.100 | 0.100 |
| BED-B32-03 | f1-r32 | 0.102 | 2.170 | 0.980 | 2.800 | 0.102 |
| BED-B32-04 | f1-r32 | 2.172 | 0.100 | 0.980 | 2.800 | 0.100 |

## 7. 设备布置（包围盒靠背门墙，实测 vs derived-placement 偏差 ≤ 0.1m）
| 设备 | 房间 | 最小墙净距 | 与推导偏差 | 实测矩形 (x0,x1,z0,z1) |
|---|---|---|---|---|
| EQUIP-CT-001 | f1-r37 | 0.100 | 0.000 | [-17.0, -15.0, -20.8, -19.275] |
| EQUIP-MRI-001 | f1-r38 | 0.100 | 0.000 | [-9.1, -6.9, -20.775, -18.975] |
| EQUIP-DR-001 | f1-r36 | 0.100 | 0.000 | [-24.6, -22.95, -20.8, -18.6] |
| EQUIP-LIS-001 | f1-r42 | 0.100 | 0.000 | [-27.6, -24.4, -5.16, -4.16] |

## 8. 演示场景语义（直接解析 GLB JSON chunk）
- 带 `sceneId=clinical-floor-1f` 的节点：**97**（预期 97 = 68 房间 + 24 床 + 4 设备 + 楼层根）
- `physicalBuildingId = null`：**97**；非 null：**0**
- `sceneType`：['aggregated-demo-floor']
- `navigationEntryBuildingId`：['b-outpatient']
- 分类型 `placementSource`：['derived-for-visualization', 'static-floor.json', 'static-frontend-floor1Rooms.ts']
- `buildingId=b-outpatient` 保留用于旧功能兼容，但不再被解释为真实建筑归属。

## 9. extras 抽样（→ Three.js userData）
- **BED-B25-01**：`{'objectId': 'obj-bed-b25-01', 'objectType': 'bed', 'buildingId': 'b-outpatient', 'roomId': 'f1-r25', 'floorId': 'b-outpatient-f1', 'businessId': 'b25-01', 'displayName': 'b25-01', 'placementSource': 'static-floor.json', 'sceneId': 'clinical-floor-1f', 'sceneType': 'aggregated-demo-floor', 'navigationEntryBuildingId': 'b-outpatient', 'physicalBuildingId': None, 'buildingRelationType': 'demo-navigation-entry', '_geometry': {'objectId': 'obj-bed-b25-01', 'objectType': 'bed', 'roomId': 'f1-r25', 'geometryRole': 'bed_component', 'pickable': True, 'targetObjectId': 'obj-bed-b25-01'}}`
- **EQUIP-CT-001**：`{'objectId': 'obj-equip-ct', 'objectType': 'equipment', 'buildingId': 'b-outpatient', 'roomId': 'f1-r37', 'floorId': 'b-outpatient-f1', 'businessId': 'CT', 'displayName': 'CT', 'placementSource': 'derived-for-visualization', 'doorSide': 'south', 'sceneId': 'clinical-floor-1f', 'sceneType': 'aggregated-demo-floor', 'navigationEntryBuildingId': 'b-outpatient', 'physicalBuildingId': None, 'buildingRelationType': 'demo-navigation-entry', '_geometry': {'objectId': 'obj-equip-ct', 'objectType': 'equipment', 'roomId': 'f1-r37', 'geometryRole': 'equipment_component', 'pickable': True, 'targetObjectId': 'obj-equip-ct'}}`
- **ROOM-F1-R25**：`{'objectId': 'obj-room-f1-r25', 'objectType': 'room', 'buildingId': 'b-outpatient', 'roomId': 'f1-r25', 'floorId': 'b-outpatient-f1', 'displayName': '抢救室 1', 'placementSource': 'static-frontend-floor1Rooms.ts', 'doorSide': 'north', 'sceneId': 'clinical-floor-1f', 'sceneType': 'aggregated-demo-floor', 'navigationEntryBuildingId': 'b-outpatient', 'physicalBuildingId': None, 'buildingRelationType': 'demo-navigation-entry', '_geometry': {'objectId': 'obj-room-f1-r25', 'objectType': 'room', 'roomId': 'f1-r25', 'geometryRole': 'door', 'pickable': True, 'targetObjectId': 'obj-room-f1-r25'}}`

## 10. 问题与结论
- 总问题：**0**（无）
- 96 个核心业务根节点全部命中且命名唯一；拾取元数据落在可拾取几何上，空节点仅作分组；
- 床位长 2.1m 未缩短，位置由 floor.json 真源求解（床头贴背门墙、床墙 0.10m、同房净距 ≥ 0.30m）；
- 设备位置为推导值（derived-for-visualization），已靠背门墙并避开 0.9m 门扇开启区；
- `space-objects.json` 由 `build-space-map.mjs` 从 floor.json + derived-placement.json 生成，不再由 Blender 写回。